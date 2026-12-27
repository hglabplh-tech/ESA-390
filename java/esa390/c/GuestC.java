// See C-DEVICES.md. No host compiler, filesystem access or reflection in guest calls.
package esa390.c;

import java.util.*;
import java.util.regex.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Parse a bounded integer C dialect into closures over a private guest address space. */
public final class GuestC {
  /** A tag has one identity even while parsing a pointer to its incomplete layout. */
  private static final class Type {
    int size;
    int alignment;
    final Type base;
    final Map<String, Field> fields;
    private Type pointer;

    /** Scalar and pointer layouts are complete immediately. */
    Type(int size, Type base, Map<String, Field> fields) {
      this.size = size;
      this.alignment = size > 1 ? 4 : 1;
      this.base = base;
      this.fields = fields;
    }

    /**
     * Form a 31-bit address stored in a fullword.
     *
     * @return pointer type
     */
    synchronized Type pointer() {
      if (pointer == null) pointer = new Type(4, this, null);
      return pointer;
    }
  }

  /**
   * Structure component.
   *
   * @param type member type
   * @param count fixed array length, or zero for a scalar
   * @param offset displacement
   */
  private record Field(Type type, int offset, int count) {}

  /** Integer and character types. */
  private static final Type VOID = new Type(1, null, null);
  private static final Type INT = new Type(4, null, null), CHAR = new Type(1, null, null);

  /**
   * Evaluated scalar or addressable storage.
   *
   * @param t expression type
   * @param v immediate value
   * @param p address for an lvalue
   * @param length original object size for sizeof
   */
  private record Value(Type t, int v, int p, int length) {
    /**
     * Create an immediate word.
     *
     * @param t word type
     * @param v value
     */
    Value(Type t, int v) {
      this(t, v, 0, t.size);
    }
  }

  /** Expression evaluated only at run time. */
  private interface Expr {
    /**
     * Evaluate in the current call frame.
     *
     * @return value or lvalue
     */
    Value eval();
  }

  /** A statement returns a flow indicator or null for fall-through. */
  private interface Stmt {
    /**
     * Execute one statement.
     *
     * @return control flow
     */
    Value run();
  }

  /** Loop control sentinels. */
  private static final Value BREAK = new Value(INT, 0), CONTINUE = new Value(INT, 0);

  /**
   * Function arguments and parsed body.
   *
   * @param result return type
   * @param params parameter layout
   * @param body statements
   */
  private record Function(Type result, Map<String, Type> params, Stmt body) {}

  /** Variables in a lexical block, with separate storage lifetime. */
  private static final class Scope {
    /** Create an empty block. */
    Scope() {}

    /** Names defined in this block. */
    final Map<String, Value> vars = new HashMap<>();

    /** Storage reclaimed on block exit. */
    final List<Integer> storage = Collections.synchronizedList(new ArrayList<>());
  }

  /** C tokens, including strings and block comments. */
  private static final Pattern TOKEN =
      Pattern.compile(
          "(?s)\\s+|/\\*.*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])'|0[xX][a-fA-F0-9]+[uUlL]*|[0-9]+[uUlL]*|[A-Za-z_]\\w*|\\+\\+|--|->|==|!=|<=|>=|&&|\\|\\||<<|>>|[-+*/%]=|[{}()\\[\\];,.?:~!+*/%<>=&|^-]");

  /** Operators ordered from lowest to highest binding power. */
  private static final List<String> OPS =
      List.of(
          "",
          " = += -= *= /= %= ",
          " ? ",
          " || ",
          " && ",
          " | ",
          " ^ ",
          " & ",
          " == != ",
          " < > <= >= ",
          " << >> ",
          " + - ",
          " * / % ");

  /** Available integer library entry points. */
  private static final Set<String> LIB =
      Set.of(
          ("malloc memalloc malloc24 malloc31 calloc realloc free getmain freemain memset memcpy"
               + " memmove memcmp strlen strcpy strncpy strcat strcmp strncmp atoi abs exit fopen"
               + " fclose fflush ferror feof clearerr ftell rewind fseek fread fwrite getc fgetc"
               + " getchar fgets putchar putc fputc puts fputs printf fprintf sprintf scanf fscanf"
               + " sscanf perror cics_call panel lstopen lstput lstget rxregister rxenv rxword rxset rexx rexx_stem guest_command system return_count pthread_create"
               + " pthread_join mvs_attach mvs_wait mvs_spawn mvs_waitpid pli_call asm_call pthread_self pthread_mutex_init pthread_mutex_destroy"
               + " pthread_mutex_lock pthread_mutex_trylock pthread_mutex_unlock mvs_lock mvs_unlock"
               + " mvs_poll mvs_getpid mvs_taskid mvs_sleep mvs_yield mvs_kill mvs_suspend mvs_resume mvs_status"
               + " sem_init sem_destroy sem_wait sem_trywait sem_post sem_getvalue"
               + " pthread_cond_init pthread_cond_destroy pthread_cond_wait pthread_cond_signal pthread_cond_broadcast"
               + " mvs_shm_create mvs_shm_attach mvs_shm_detach mvs_shm_destroy mvs_shm_cas"
               + " mvs_pipe_create mvs_pipe_read mvs_pipe_write mvs_pipe_close"
               + " mvs_mq_create mvs_mq_send mvs_mq_receive mvs_mq_destroy"
               + " mvs_shm_named_create mvs_shm_named_open mvs_shm_unlink"
               + " mvs_pipe_named_create mvs_pipe_named_open mvs_pipe_unlink"
               + " mvs_mq_named_create mvs_mq_named_open mvs_mq_unlink mvs_named_close")
              .split(" "));

  /** Parsed identifiers and preprocessor constants. */
  private final Map<String, Integer> constants =
      new HashMap<>(
          Map.of(
              "NULL",
              0,
              "EOF",
              -1,
              "SEEK_SET",
              0,
              "SEEK_CUR",
              1,
              "SEEK_END",
              2,
              "stdin",
              1,
              "stdout",
              2,
              "stderr",
              3,
              "EXIT_SUCCESS",
              0,
              "EXIT_FAILURE",
              1));

  /** Token sequence. */
  private final List<String> code = new ArrayList<>();

  /** Function bodies indexed by guest name. */
  private final Map<String, Function> functions = new HashMap<>();

  /** Cross-check forward calls after parsing. */
  private final Set<String> calls = new HashSet<>();

  /** Known structure tags. */
  private final Map<String, Type> structs = new HashMap<>();
  /** Tags share one namespace, so a struct cannot reuse a union tag. */
  private final Set<String> defining = new HashSet<>();
  private final Set<String> unionTags = new HashSet<>();
  /** Simple typedef names recognized in declarations and casts. */
  private final Map<String, Type> aliases = new HashMap<>();

  /** Global initialization statements. */
  private final List<Stmt> globals = new ArrayList<>();

  /** Global variables and literal storage. */
  private Scope global = new Scope();

  /** Lexical scopes of the current function only. */
  private Deque<Scope> frames = new ArrayDeque<>();

  /** Token position, remaining execution budget, call depth and parser depth. */
  private int at, budget = 500000, depth, nesting;

  /** Wall-clock guard for repeated large host-side transfers within a bounded loop. */
  private long deadline;

  /** Long-lived service storage. Device adapters and arguments expire at each reply. */
  private Scope serviceFrame;
  /** Temporary argument vector and strings belonging to the current event. */
  private Scope arguments;
  /** True after the initial event returns. */
  private boolean resumed;
  /** Global initializers have run successfully. */
  private boolean ready;

  /** Deliver an event to this loaded program. Only the owning registry may serialize calls.
   * @param driver current caller
   * @param cancel cancellation probe
   * @param words service and command
   * @return guest status
   */
  public int event(Streams.Device driver, BooleanSupplier cancel, String[] words) {
    if (serviceFrame == null) serviceFrame = new Scope();
    arguments = new Scope();
    try {
      int status = runCommand(heap == null ? new Heap(4096,1048576) : heap, driver, cancel, words);
      resumed = true;
      return status;
    } finally {
      if (heap != null) arguments.storage.forEach(heap::discard);
      arguments = null;
      streams = null;
      tasks = null;
      device = null;
    }
  }

  /** Heap and static placement policy. */
  private boolean high, any;

  /** Guest memory supplied by the supervisor. */
  private Heap heap;

  /** Open streams for the running program. */
  private Streams streams;

  /** Session-local guest callbacks. */
  private Streams.Device device;

  /** Number of strings stored by the last service. */
  private int returned;

  /** Original source for an isolated child. */
  private final String source;

  /** Stable function handles within this invocation. */
  private final List<String> entries = new ArrayList<>();

  /** All active workers belong to the owning invocation. */
  private GuestTasks tasks;

  /** Private interpreter identity and the containing guest process. */
  private int taskId;
  /** Root process zero or the handle assigned by mvs_spawn. */
  private int processId;

  /** Shared process safe-point controller (null in the root address space). */
  private GuestTasks.ProcessControl control;

  /** Threads share this namespace; a spawned guest process gets a fresh one. */
  private GuestTasks.Mutexes mutexes = new GuestTasks.Mutexes();

  /** True when MVS task facilities are available. */
  private boolean mvs;

  /**
   * Parse virtual headers, numeric constants and ESA placement directives.
   *
   * @param line directive text
   */
  private void directive(String line) {
    String s = line.replaceAll("\\s+", "");
    if (s.startsWith("#pragma")) s = s.toLowerCase(Locale.ROOT);
    if (s.matches("#include<(stdio|stdlib|string|stddef|esa390|pthread|semaphore|mvsipc)\\.h>")) return;
    if (s.equals("#pragmaamode(31)")) return;
    if (s.matches("#pragmarmode\\((any|24)\\)")) {
      any = s.contains("any");
      return;
    }
    if (s.matches("#pragmaheap\\((above|below)\\)")) {
      high = s.contains("above");
      return;
    }
    Matcher m =
        Pattern.compile("#\\s*define\\s+(\\w+)\\s+(-?(?:0[xX]\\p{XDigit}+|[0-9]+))").matcher(line);
    if (m.matches()) {
      constants.put(m.group(1), Integer.decode(m.group(2)));
      return;
    }
    throw new IllegalArgumentException("Unsupported C directive " + line);
  }

  /**
   * Validate source and construct the guest program without executing initializers.
   *
   * @param source C source with optional virtual headers
   */
  public GuestC(String source) {
    this.source = source;
    constants.put("ABOVE", 31);
    constants.put("BELOW", 24);
    constants.put("PTHREAD_MUTEX_INITIALIZER", 0);
    constants.put("PTHREAD_COND_INITIALIZER", 0);
    String[] states = {"RUNNING", "SUSPEND_PENDING", "SUSPENDED", "EXITED", "KILLED", "FAILED", "KILL_PENDING"};
    for (int i = 0; i < states.length; i++) constants.put("MVS_" + states[i], i + 1);
    constants.put("MVS_KILL_STATUS", 137);
    constants.put("MVS_IPC_NOWAIT", GuestIpc.NOWAIT);
    constants.put("MVS_PIPE_READ", GuestIpc.READ);
    constants.put("MVS_PIPE_WRITE", GuestIpc.WRITE);
    constants.put("MVS_PIPE_BOTH", GuestIpc.READ | GuestIpc.WRITE);
    if (source.length() > 65536) throw new IllegalArgumentException("C source limit");
    Matcher m = TOKEN.matcher(source);
    for (int p = 0; p < source.length(); ) {
      if (source.charAt(p) == '#') {
        int e = source.indexOf('\n', p);
        if (e < 0) e = source.length();
        directive(source.substring(p, e).trim());
        p = e;
        continue;
      }
      if (!m.region(p, source.length()).lookingAt())
        throw new IllegalArgumentException("Bad C token at " + p);
      String tok = m.group();
      p = m.end();
      if (!tok.isBlank() && !tok.startsWith("/*")) code.add(tok);
    }
    try {
      while (at < code.size()) {
        if (eat("typedef")) {
          Type base = type();
          do {
            Type alias = stars(base);
            if (aliases.putIfAbsent(name(), alias) != null) throw bad("Duplicate typedef");
          } while (eat(","));
          need(";");
          continue;
        }
        Type t = type();
        if (eat(";")) continue;
        Type result = stars(t);
        String id = name();
        if (!eat("(")) {
          globals.add(declaration(t, result, id));
          continue;
        }
        Map<String, Type> params = new LinkedHashMap<>();
        if (peek().equals("void") && code.get(at + 1).equals(")")) at++;
        if (!eat(")")) {
          do {
            Type arg = stars(type());
            String n = name();
            if (eat("[")) {
              need("]");
              arg = arg.pointer();
            }
            params.put(n, arg);
          } while (eat(","));
          need(")");
        }
        if (eat(";")) continue;
        if (!peek().equals("{")) throw bad("Expected function body");
        if (functions.put(id, new Function(result, params, statement())) != null)
          throw bad("Duplicate function");
      }
    } catch (StackOverflowError e) {
      throw bad("C nesting limit");
    }
    if (!functions.containsKey("main")) throw bad("Missing main");
    entries.addAll(new TreeSet<>(functions.keySet()));
    calls.removeAll(LIB);
    calls.removeAll(functions.keySet());
    if (!calls.isEmpty()) throw bad("Unknown functions " + calls);
  }

  /**
   * Describe the current parse location.
   *
   * @param reason failure
   * @return diagnostic
   */
  private IllegalArgumentException bad(String reason) {
    return new IllegalArgumentException(reason + " near " + peek() + " (token " + at + ")");
  }

  /**
   * Inspect the next token.
   *
   * @return token or end marker
   */
  private String peek() {
    return at >= code.size() ? "<end>" : code.get(at);
  }

  /**
   * Consume one token.
   *
   * @return token
   */
  private String pop() {
    if (at >= code.size()) throw bad("Unexpected end");
    return code.get(at++);
  }

  /**
   * Match an optional token.
   *
   * @param s expected token
   * @return whether consumed
   */
  private boolean eat(String s) {
    if (!s.equals(peek())) return false;
    at++;
    return true;
  }

  /**
   * Require punctuation.
   *
   * @param s expected token
   */
  private void need(String s) {
    if (!eat(s)) throw bad("Expected " + s);
  }

  /**
   * Read a C identifier.
   *
   * @return identifier
   */
  private String name() {
    if (!peek().matches("[a-zA-Z_]\\w*")) throw bad("Expected identifier");
    return pop();
  }

  /**
   * Recognize declaration and cast starts.
   *
   * @return whether a type follows
   */
  private boolean typed() {
    if (aliases.containsKey(peek())) return true;
    return Set.of(
            "unsigned",
            "signed",
            "int",
            "long",
            "pthread_t",
            "pthread_mutex_t",
            "pthread_cond_t",
            "sem_t",
            "size_t",
            "char",
            "void",
            "FILE",
            "struct",
            "union",
            "const")
        .contains(peek());
  }

  /**
   * Parse scalar and named structure layouts with fullword alignment.
   *
   * @return base type
   */
  private Type type() {
    eat("const");
    if (aliases.containsKey(peek())) return aliases.get(pop());
    boolean sign = eat("unsigned") || eat("signed");
    if (eat("char")) return CHAR;
    if (eat("void")) return VOID;
    if (eat("long")) {
      eat("int");
      return INT;
    }
    if (eat("int") || eat("FILE") || eat("pthread_t") || eat("pthread_mutex_t") || eat("pthread_cond_t") || eat("sem_t") || eat("size_t") || sign) return INT;
    boolean union = eat("union");
    if (!union) need("struct");
    String tag = peek().equals("{") ? ":anonymous" + at : name();
    if (structs.containsKey(tag) && unionTags.contains(tag) != union)
      throw bad("Wrong aggregate kind " + tag);
    if (union) unionTags.add(tag);
    Type result = structs.computeIfAbsent(tag, k -> new Type(0, null, new LinkedHashMap<>()));
    if (!eat("{")) return result;
    if (result.size != 0 || !defining.add(tag)) throw bad("Duplicate aggregate " + tag);
    Map<String, Field> fields = result.fields;
    int size = 0, alignment = 1;
    while (!eat("}")) {
      Type base = type();
      do {
        Type t = stars(base);
        String id = name();
        int count = 0;
        if (eat("[")) {
          String k = pop();
          count = constants.containsKey(k) ? constants.get(k) : Integer.decode(k);
          if (count < 1) throw bad("Invalid member array length");
          need("]");
        }
        if (t.size == 0) throw bad("Incomplete member " + id);
        int align = t.alignment;
        alignment = Math.max(alignment, align);
        int offset = union ? 0 : (size + align - 1) & -align;
        if (fields.putIfAbsent(id, new Field(t, offset, count)) != null)
          throw bad("Duplicate member " + id);
        int width = Math.multiplyExact(t.size, Math.max(1, count));
        size = Math.max(size, Math.addExact(offset, width));
        if (size > 1048576) throw bad("Aggregate too large");
      } while (eat(","));
      need(";");
    }
    if (fields.isEmpty()) throw bad("Empty aggregate");
    result.size = (size + alignment - 1) & -alignment;
    result.alignment = alignment;
    defining.remove(tag);
    return result;
  }

  /**
   * Parse pointer declarators.
   *
   * @param t base type
   * @return resulting type
   */
  private Type stars(Type t) {
    while (eat("*")) t = t.pointer();
    return t;
  }

  /**
   * Check process control and execution deadline outside registry locks.
   * @return zero, interruption 4 or deadline 110
   */
  private int safePoint() {
    if (control != null) deadline += control.checkpoint(tasks);
    if (tasks.cancelled()) return 4;
    return System.nanoTime() - deadline >= 0 ? 110 : 0;
  }

  /** Stop runaway guest loops. */
  private void tick() {
    if (--budget < 0 || (control != null ? safePoint() != 0 :
        Thread.currentThread().isInterrupted() || (budget % 256 == 0 && safePoint() != 0))) throw bad("Execution limit");
  }

  /**
   * Resolve guest lvalues.
   *
   * @param a expression
   * @return scalar representation
   */
  private int val(Value a) {
    return a.p == 0 ? a.v : heap.get(a.p, a.t.size);
  }

  /**
   * Create an integer expression result.
   *
   * @param v scalar
   * @return immediate value
   */
  private Value word(int v) {
    return new Value(INT, v);
  }

  /** Copy complete objects of the same declared type, including padding. */
  private Value assign(Value dst, Value src) {
    if (dst.t.fields == null) return store(dst, val(src));
    if (dst.t != src.t || dst.p == 0 || src.p == 0) throw bad("Incompatible aggregate assignment");
    heap.write(dst.p, heap.read(src.p, dst.t.size));
    return dst;
  }

  /**
   * Assign one scalar to an addressable object.
   *
   * @param a destination
   * @param v value
   * @return assigned value
   */
  private Value store(Value a, int v) {
    if (a.p == 0 || a.t.fields != null) throw bad("Expected scalar lvalue");
    heap.put(a.p, a.t.size, v);
    return new Value(a.t, val(a));
  }

  /**
   * Reserve automatic or static guest storage.
   *
   * @param scope lifetime
   * @param n byte count
   * @return address
   */
  private int reserve(Scope scope, int n) {
    int p = scope == global && any ? heap.allocate(n, true, false) : 0;
    if (p == 0) p = heap.allocate(n, false, false);
    if (p == 0) throw bad("No room for C object");
    scope.storage.add(p);
    return p;
  }

  /**
   * Bind an array or scalar to the current scope.
   *
   * @param name identifier
   * @param t element type
   * @param count element count, zero for scalars
   * @return expression representing this binding
   */
  private Value bind(String name, Type t, int count) {
    Scope scope = frames.isEmpty() ? global : frames.peek();
    int n = Math.multiplyExact(t.size, Math.max(1, count)), p = reserve(scope, n);
    Value a = count == 0 ? new Value(t, 0, p, n) : new Value(t.pointer(), p, 0, n);
    if (scope.vars.put(name, a) != null) throw bad("Duplicate " + name);
    return a;
  }

  /**
   * Search lexical scopes before global declarations.
   *
   * @param id variable name
   * @return live binding
   */
  private Value lookup(String id) {
    for (Scope s : frames) if (s.vars.containsKey(id)) return s.vars.get(id);
    if (functions.containsKey(id)) return word(1 + entries.indexOf(id));
    if (!global.vars.containsKey(id)) throw bad("Unknown variable " + id);
    return global.vars.get(id);
  }

  /**
   * Decode quoted C strings and character constants.
   *
   * @param token quoted token
   * @return decoded content
   */
  private String unquote(String token) {
    StringBuilder s = new StringBuilder();
    for (int i = 1; i < token.length() - 1; i++) {
      char c = token.charAt(i);
      if (c == '\\') {
        c = token.charAt(++i);
        if (c == 'x' || c >= '0' && c <= '7') {
          int radix = c == 'x' ? 16 : 8, from = c == 'x' ? i + 1 : i, end = from;
          while (end < token.length() - 1
              && end - from < (radix == 8 ? 3 : 2)
              && Character.digit(token.charAt(end), radix) >= 0) end++;
          c = (char) Integer.parseInt(token.substring(from, end), radix);
          i = end - 1;
        } else
          c =
              switch (c) {
                case 'n' -> '\n';
                case 'r' -> '\r';
                case 't' -> '\t';
                case 'b' -> '\b';
                default -> c;
              };
      }
      s.append(c);
    }
    return s.toString();
  }

  /**
   * Compile comma-separated variable declarations.
   *
   * @param base common type
   * @param t declared type
   * @param id first identifier
   * @return initializer
   */
  private Stmt declaration(Type base, Type t, String id) {
    if (t.size == 0) throw bad("Incomplete object " + id);
    boolean arr = eat("[");
    int n = 0;
    if (arr && !eat("]")) {
      String k = pop();
      n = constants.containsKey(k) ? constants.get(k) : Integer.decode(k);
      if (n <= 0) throw bad("Invalid array size");
      need("]");
    }
    boolean init = eat("=");
    String literal = arr && init && peek().startsWith("\"") ? unquote(pop()) : null;
    if (arr && init && literal == null) throw bad("Expected array string initializer");
    if (arr && n == 0 && literal == null) throw bad("Missing array length");
    int count = arr && n == 0 ? literal.length() + 1 : n;
    Expr e = init && literal == null ? expr(1) : null;
    Stmt rest = eat(",") ? declaration(base, stars(base), name()) : null;
    if (rest == null) need(";");
    return () -> {
      if (serviceFrame != null && frames.peek() == serviceFrame && serviceFrame.vars.containsKey(id))
        return rest == null ? null : rest.run();
      Value a = bind(id, t, count);
      if (literal != null) heap.string(a.v, literal);
      if (e != null) assign(a, e.eval());
      return rest == null ? null : rest.run();
    };
  }

  /**
   * Compile a statement including structured control flow.
   *
   * @return executable statement
   */
  private Stmt statement() {
    if (eat("{")) {
      List<Stmt> list = new ArrayList<>();
      int marker = -1;
      while (!eat("}")) {
        if (peek().equals("RXREADY") && code.get(at + 1).equals("(")) {
          at++; need("("); need(")"); need(";");
          marker = list.size();
        } else list.add(statement());
      }
      final int restart = Math.max(0, marker);
      return () -> {
        boolean root = serviceFrame != null && depth == 1 && frames.size() == 1;
        frames.push(root ? serviceFrame : new Scope());
        try {
          for (int i = root && resumed ? restart : 0; i < list.size(); i++) {
            Stmt st = list.get(i);
            tick();
            Value r = st.run();
            if (r != null) return r;
          }
          return null;
        } finally {
          Scope expired = frames.pop();
          if (!root) expired.storage.forEach(heap::discard);
        }
      };
    }
    if (eat(";")) return () -> null;
    if (eat("return")) {
      if (eat(";")) return () -> word(0);
      Expr e = expr(1);
      need(";");
      return () -> word(val(e.eval()));
    }
    if (eat("break")) {
      need(";");
      return () -> BREAK;
    }
    if (eat("continue")) {
      need(";");
      return () -> CONTINUE;
    }
    if (eat("if")) {
      need("(");
      Expr cond = expr(1);
      need(")");
      Stmt yes = statement(), no = eat("else") ? statement() : () -> null;
      return () -> (val(cond.eval()) != 0 ? yes : no).run();
    }
    if (peek().equals("while") || peek().equals("for")) {
      boolean loop = pop().equals("for");
      need("(");
      Expr init = loop && !peek().equals(";") ? expr(1) : null;
      if (loop) need(";");
      Expr test = loop && peek().equals(";") ? () -> word(1) : expr(1);
      if (loop) need(";");
      Expr step = loop && !peek().equals(")") ? expr(1) : null;
      need(")");
      Stmt body = statement();
      return () -> {
        if (init != null) init.eval();
        while (val(test.eval()) != 0) {
          tick();
          Value r = body.run();
          if (r == BREAK) break;
          if (r != null && r != CONTINUE) return r;
          if (step != null) step.eval();
        }
        return null;
      };
    }
    if (typed()) {
      Type t = type();
      if (eat(";")) return () -> null;
      return declaration(t, stars(t), name());
    }
    Expr e = expr(1);
    need(";");
    return () -> {
      e.eval();
      return null;
    };
  }

  /**
   * Evaluate integer operators, scaling pointer offsets by element width.
   *
   * @param a left operand
   * @param op operator
   * @param b right operand
   * @return expression result
   */
  private Value binary(Value a, String op, Value b) {
    int x = val(a), y = val(b);
    // Integer + pointer has the same element stride as pointer + integer.
    if (a.t.base == null && b.t.base != null && op.equals("+")) return binary(b, op, a);
    if (a.t.base == null && b.t.base != null && op.equals("-")) throw bad("Integer minus pointer");
    if (a.t.base != null && (op.equals("+") || op.equals("-"))) {
      // ESA390 extension: VOID has a byte stride for untyped storage.
      if (a.t.base.size == 0) throw bad("Arithmetic on incomplete type");
      if (b.t.base != null) {
        if (!op.equals("-") || a.t.base != b.t.base) throw bad("Incompatible pointer arithmetic");
        return word((x - y) / a.t.base.size);
      }
      return new Value(a.t, x + (op.equals("+") ? y : -y) * a.t.base.size);
    }
    return word(
        switch (op) {
          case "+" -> x + y;
          case "-" -> x - y;
          case "*" -> x * y;
          case "/" -> x / y;
          case "%" -> x % y;
          case "&" -> x & y;
          case "|" -> x | y;
          case "^" -> x ^ y;
          case "<<" -> x << y;
          case ">>" -> x >> y;
          case "<" -> x < y ? 1 : 0;
          case ">" -> x > y ? 1 : 0;
          case ">=" -> x >= y ? 1 : 0;
          case "<=" -> x <= y ? 1 : 0;
          case "==" -> x == y ? 1 : 0;
          case "!=" -> x != y ? 1 : 0;
          default -> throw bad(op);
        });
  }

  /**
   * Parse expressions using precedence climbing and delayed short-circuit evaluation.
   *
   * @param min minimum precedence
   * @return expression
   */
  private Expr expr(int min) {
    if (++nesting > 100) throw bad("Expression nesting limit");
    Expr result = unary();
    while (true) {
      int prec = 1;
      while (prec < OPS.size() && !OPS.get(prec).contains(" " + peek() + " ")) prec++;
      if (prec == OPS.size() || prec < min) break;
      String op = pop();
      Expr left = result;
      if (op.equals("?")) {
        Expr yes = expr(1);
        need(":");
        Expr no = expr(2);
        result = () -> (val(left.eval()) != 0 ? yes : no).eval();
        continue;
      }
      Expr right = expr(prec == 1 ? 1 : prec + 1);
      result =
          () -> {
            tick();
            Value a = left.eval();
            if (op.equals("&&")) return word(val(a) != 0 && val(right.eval()) != 0 ? 1 : 0);
            if (op.equals("||")) return word(val(a) != 0 || val(right.eval()) != 0 ? 1 : 0);
            Value b = right.eval();
            if (op.equals("=")) return assign(a, b);
            if (op.endsWith("=") && "+-*/%".contains(op.substring(0, 1)))
              return store(a, val(binary(a, op.substring(0, 1), b)));
            return binary(a, op, b);
          };
    }
    nesting--;
    return result;
  }

  /**
   * Dereference a non-null pointer.
   *
   * @param a pointer value
   * @return element lvalue
   */
  private Value deref(Value a) {
    if (a.t.base == null || a.t.base.size == 0 || val(a) == 0) throw bad("Invalid pointer");
    return new Value(a.t.base, 0, val(a), a.t.base.size);
  }

  /**
   * Parse prefix operators, calls and postfix lvalue selectors.
   *
   * @return expression
   */
  private Expr unary() {
    Expr e;
    if (eat("sizeof")) {
      boolean paren = eat("(");
      if (paren && typed()) {
        int n = stars(type()).size;
        if (n == 0) throw bad("Incomplete sizeof operand");
        need(")");
        return () -> word(n);
      }
      Expr a = paren ? expr(1) : unary();
      if (paren) need(")");
      return () -> word(a.eval().length);
    }
    if (Set.of("*", "&", "-", "+", "!", "~", "++", "--").contains(peek())) {
      String op = pop();
      Expr arg = unary();
      return () -> {
        Value a = arg.eval();
        return switch (op) {
          case "*" -> deref(a);
          case "&" -> new Value(a.t.pointer(), a.p);
          case "-" -> word(-val(a));
          case "+" -> word(val(a));
          case "!" -> word(val(a) == 0 ? 1 : 0);
          case "~" -> word(~val(a));
          default -> store(a, val(binary(a, op.substring(0, 1), word(1))));
        };
      };
    }
    if (eat("(")) {
      if (typed()) {
        Type t = stars(type());
        need(")");
        Expr a = unary();
        return () -> new Value(t, val(a.eval()));
      }
      e = expr(1);
      need(")");
    } else if (peek().startsWith("\"")) {
      String s = unquote(pop());
      int[] cache = {0};
      e =
          () -> {
            if (cache[0] == 0) {
              cache[0] = reserve(global, s.length() + 1);
              heap.string(cache[0], s);
            }
            return new Value(CHAR.pointer(), cache[0], 0, s.length() + 1);
          };
    } else if (peek().startsWith("'")) {
      int n = unquote(pop()).charAt(0);
      e = () -> word(n);
    } else if (Character.isDigit(peek().charAt(0))) {
      int n = Long.decode(pop().replaceFirst("[uUlL]+$", "")).intValue();
      e = () -> word(n);
    } else {
      String id = name();
      if (eat("(")) {
        List<Expr> args = new ArrayList<>();
        calls.add(id);
        if (!eat(")")) {
          do {
            args.add(expr(1));
          } while (eat(","));
          need(")");
        }
        e =
            () -> {
              int[] a = new int[args.size()];
              for (int i = 0; i < a.length; i++) a[i] = val(args.get(i).eval());
              return call(id, a);
            };
      } else e = () -> constants.containsKey(id) ? word(constants.get(id)) : lookup(id);
    }
    while (true) {
      Expr prev = e;
      if (eat("[")) {
        Expr index = expr(1);
        need("]");
        e = () -> deref(binary(prev.eval(), "+", index.eval()));
      } else if (peek().equals(".") || peek().equals("->")) {
        boolean ptr = pop().equals("->");
        String member = name();
        e =
            () -> {
              Value a = ptr ? deref(prev.eval()) : prev.eval();
              if (a.t.fields == null || !a.t.fields.containsKey(member))
                throw bad("Unknown member " + member);
              Field f = a.t.fields.get(member);
              if (f.count > 0) return new Value(f.type.pointer(), a.p + f.offset, 0, f.count * f.type.size);
              return new Value(f.type, 0, a.p + f.offset, f.type.size);
            };
      } else if (peek().equals("++") || peek().equals("--")) {
        String op = pop().substring(0, 1);
        e =
            () -> {
              Value a = prev.eval(), old = new Value(a.t, val(a));
              store(a, val(binary(a, op, word(1))));
              return old;
            };
      } else return e;
    }
  }

  /**
   * Invoke a parsed guest function or one of the allowlisted library calls.
   *
   * @param id function name
   * @param a argument words
   * @return result
   */
  private Value call(String id, int[] a) {
    tick();
    Function fn = functions.get(id);
    if (fn != null) {
      if (++depth > 64 || a.length != fn.params.size()) throw bad("Call depth or arity " + id);
      var caller = frames;
      frames = new ArrayDeque<>();
      frames.push(new Scope());
      try {
        int i = 0;
        for (var arg : fn.params.entrySet()) store(bind(arg.getKey(), arg.getValue(), 0), a[i++]);
        Value v = fn.body.run();
        return new Value(fn.result, v == null ? 0 : val(v));
      } finally {
        frames.pop().storage.forEach(heap::discard);
        frames = caller;
        depth--;
      }
    }
    int x = a.length > 0 ? a[0] : 0, y = a.length > 1 ? a[1] : 0, z = a.length > 2 ? a[2] : 0;
    switch (id) {
      case "cics_call":
        {
          if (a.length != 5 || z < 0 || z > 256) throw bad("CICS call signature");
          byte[] data = z == 0 ? new byte[0] : heap.read(y, z);
          byte[] key = a[3] == 0 ? new byte[0] : heap.read(a[3], 4);
          int rc = device.cics(x, data, key);
          if (rc == 0 && a[4] != 0 && z > 0) heap.write(y, data);
          return word(rc);
        }
      case "pli_call": {
        if (a.length != 4 || z < 0 || z > 16 || a[3] == 0) return word(22);
        if(z>0)heap.read(y,4*z);
        heap.read(a[3],4);
        Integer[] values = new Integer[z];
        for(int i=0;i<z;i++)values[i]=heap.get(y+4*i,4);
        int result=esa390.pli.Foreign.run(device, tasks::cancelled, "PLI",
             heap.string(x).toUpperCase(java.util.Locale.ROOT), values, 1048576);
        heap.put(a[3], 4, result);
        return word(0);
      }
      case "asm_call":
        {
          if (a.length != 4 || z < 0 || z > 16 || a[3] == 0) return word(22);
          if (z > 0) heap.read(y, 4 * z);
          heap.read(a[3], 4);
          int[] args = new int[z];
          for (int i = 0; i < z; i++) args[i] = heap.get(y + 4 * i, 4);
          int[] result = device.assemble(heap.string(x), args);
          if (result.length != 1) return word(8);
          heap.put(a[3], 4, result[0]);
          return word(0);
        }
      case "lstput":
        if (taskId != 0 || a.length != 2 || x == 0 || y == 0) return word(16);
        return word(Integer.parseInt(device.invoke("lstput", "LIST", heap.string(x) + (char)0 + heap.string(y))[0]));
      case "lstopen": {
        if (taskId != 0 || a.length != 1) return word(16);
        long start = System.nanoTime();
        try { return word(Integer.parseInt(device.invoke("lstopen", "LIST", heap.string(x))[0])); }
        finally { deadline += System.nanoTime() - start; }
      }
      case "lstget": {
        if (taskId != 0 || a.length != 3 || z <= 0) return word(16);
        String value = device.invoke("lstget", "LIST", heap.string(x))[0];
        if (value.length() >= z) return word(34);
        heap.string(y, value);
        return word(0);
      }
      case "rxregister":
        if (taskId != 0 || (a.length != 4 && a.length != 5)) return word(16);
        String registration = "REGISTER ENVIRONMENT " + heap.string(x) + " " + heap.string(y)
            + " " + heap.string(z) + " " + heap.string(a[3]) + (a.length == 5 ? " " + a[4] : "");
        return word(Integer.parseInt(device.invoke("rxenv", "RXENV", registration)[0]));
      case "rxword":
      case "rxset":
        if (taskId != 0 || a.length != (id.equals("rxset") ? 1 : 0)) return word(16);
        return word(Integer.parseInt(device.invoke(id, "RXENV", Integer.toString(x))[0]));
      case "rxenv":
        // Never allow a background task to mutate the foreground command scope.
        if (taskId != 0 || a.length != 1 || x == 0) return word(16);
        return word(Integer.parseInt(device.invoke("rxenv", "RXENV", heap.string(x))[0]));
      case "return_count":
        return word(returned);
      case "system":
      case "guest_command":
      case "panel":
      case "rexx_stem":
      case "rexx":
        {
          returned = 0;
          if (taskId != 0) return word(8); // Interactive or nested EXEC services belong to the foreground.
          boolean command = id.equals("guest_command"), system = id.equals("system");
          boolean script = id.equals("rexx_stem") || command, discard = id.equals("rexx") || system;
          if (system && a.length == 1 && x == 0)
            return word(device.invoke("available", "", "")[0].equals("0") ? 1 : 0);
          if (a.length != (script ? 4 : discard ? 1 : 3)) return word(22);
          int dst = script ? z : y, cap = script ? a[3] : z;
          if (cap < 0 || cap > 4096) return word(22);
          if (cap > 0) heap.read(dst, 4 * cap);
          long started = System.nanoTime();
          String[] result =
              system ? device.invoke("command", "COMMAND", heap.string(x))
                  : device.invoke(command ? "command" : script ? "rexx" : id,
                                  heap.string(x), script ? heap.string(y) : "");
          if (system || (command && cap == 0)) return word(Integer.parseInt(result[0]));
          // A person filling in a form must not exhaust the interpreter time budget.
          if (id.equals("panel")) deadline += System.nanoTime() - started;
          if (result.length - 1 > cap) return word(34);
          for (int i = 1; i < result.length; i++) {
            int addr = reserve(global, result[i].length() + 1);
            heap.string(addr, result[i]);
            heap.put(dst + 4 * (i - 1), 4, addr);
          }
          returned = result.length - 1;
          return word(Integer.parseInt(result[0]));
        }
      case "pthread_create":
      case "mvs_attach":
      case "mvs_spawn":
        {
          boolean pt = id.equals("pthread_create");
          int kind = pt ? 1 : id.equals("mvs_attach") ? 2 : 3;
          if (!mvs || a.length != (pt ? 4 : 2) || (kind == 3 && processId != 0))
            return word(pt ? 22 : -1);
          int entry = pt ? z : x;
          if (entry < 1 || entry > entries.size() || (pt && (y != 0 || x == 0)))
            return word(pt ? 22 : -1);
          Function entryFn = functions.get(entries.get(entry - 1));
          if (entryFn.params.size() != 1) return word(pt ? 22 : -1);
          Type argType = entryFn.params.values().iterator().next();
          if (pt ? argType.base == null || entryFn.result.base == null
                 : !argType.equals(INT) || !entryFn.result.equals(INT))
            return word(pt ? 22 : -1);
          if (pt) heap.read(x, 4); // validate before publishing a worker
          GuestC worker = new GuestC(source);
          String member = entries.get(entry - 1);
          int argument = pt ? a[3] : y;
          worker.tasks = tasks;
          worker.device = device;
          worker.mvs = true;
          worker.control = kind == 3 ? new GuestTasks.ProcessControl() : control;
          if (kind == 3) {
            worker.heap = heap.child();
          } else {
            worker.heap = heap;
            worker.global = global;
            worker.streams = streams;
            worker.mutexes = mutexes;
            worker.processId = processId;
          }
          int handle = tasks.start(kind, taskId, kind == 3 ? worker.control : null, tid -> worker.runWorker(member, argument, tid, kind == 3));
          if (handle < 0) return word(pt ? 11 : -1);
          if (pt) heap.put(x, 4, handle);
          return word(pt ? 0 : handle);
        }
      case "pthread_join":
      case "mvs_wait":
      case "mvs_waitpid":
        {
          int kind = id.equals("pthread_join") ? 1 : id.equals("mvs_wait") ? 2 : 3;
          if (!mvs || a.length != 2) return word(22);
          if (x != 0 && x == taskId) return word(35);
          GuestTasks.Task task = tasks.find(x, taskId, kind);
          if (task == null) return word(3);
          if (y != 0) heap.read(y, 4);
          try {
            while (true) {
              int check = safePoint();
              if (check != 0) return word(check);
              long left = deadline - System.nanoTime();
              if (left <= 0) return word(110);
              try {
                int status = task.result.get(Math.min(left, 50_000_000L), TimeUnit.NANOSECONDS);
                tasks.consume(x, task);
                if (tasks.cancelled()) return word(4);
                if (y != 0) heap.put(y, 4, status);
                return word(0);
              } catch (TimeoutException ex) {
                // Check the job cancellation flag and deadline again.
              }
            }
          } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return word(4);
          } catch (ExecutionException | CancellationException ex) {
            tasks.consume(x, task);
            return word(tasks.cancelled() ? 4 : 8);
          }
        }
      case "mvs_kill":
      case "mvs_suspend":
      case "mvs_resume":
      case "mvs_status":
        {
          boolean query = id.equals("mvs_status");
          if (!mvs || a.length != (query ? 3 : 1)) return word(22);
          GuestTasks.Task task = tasks.find(x, taskId, 3);
          if (task == null) return word(3);
          if (!query) return word(task.result.isDone() ? 3 : task.control.command(id));
          if (y <= 0 || z <= 0 || y == z || (y & 3) != 0 || (z & 3) != 0) return word(22);
          heap.read(y, 4); heap.read(z, 4);
          int[] state = task.control.snapshot();
          if (task.result.isDone()) {
            try { task.result.get(); }
            catch (ExecutionException | CancellationException ex) { state = new int[] {6, 8}; }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); return word(4); }
          }
          heap.put(y, 4, state[0]); heap.put(z, 4, state[1]);
          return word(0);
        }
      case "mvs_shm_create":
      case "mvs_pipe_create":
        if (!mvs || a.length != 1) return word(-22);
        return word(id.equals("mvs_shm_create") ? tasks.ipc.shmCreate(processId, x)
                                                : tasks.ipc.pipeCreate(processId, x));
      case "mvs_shm_named_create":
      case "mvs_shm_named_open":
      case "mvs_pipe_named_create":
      case "mvs_pipe_named_open":
      case "mvs_mq_named_create":
      case "mvs_mq_named_open":
      case "mvs_shm_unlink":
      case "mvs_pipe_unlink":
      case "mvs_mq_unlink":
        {
          String kind = id.startsWith("mvs_shm") ? "SHM" : id.startsWith("mvs_pipe") ? "PIPE" : "MQ";
          boolean unlink = id.endsWith("_unlink"), create = id.endsWith("_create");
          int argc = unlink ? 1 : create ? (kind.equals("SHM") ? 2 : 3) : (kind.equals("PIPE") ? 2 : 1);
          if (!mvs || a.length != argc) return word(unlink ? 22 : -22);
          if (tasks.named == null) return word(unlink ? 38 : -38);
          String name;
          try { name = heap.string(x); }
          catch (IllegalArgumentException ex) { return word(unlink ? 14 : -14); }
          return word(unlink ? tasks.named.namedUnlink(kind, name)
              : tasks.named.namedOpen(tasks.namedBase + processId, kind, name, create, y, z));
        }
      case "mvs_named_close":
        if (!mvs || a.length != 1 || x < GuestIpc.NAMED_BASE) return word(22);
        return word(tasks.named == null ? 38 : tasks.named.namedClose(tasks.namedBase + processId, x));
      case "mvs_shm_attach":
        return new Value(CHAR.pointer(), !mvs || a.length != 1 || tasks.ipcFor(x) == null ? 0
            : tasks.ipcFor(x).shmAttach(tasks.ipcPid(x, processId), heap, x, high));
      case "mvs_shm_detach":
      case "mvs_shm_destroy":
      case "mvs_mq_destroy":
        if (!mvs || a.length != 1) return word(22);
        {
          GuestIpc registry = tasks.ipcFor(x);
          if (registry == null) return word(9);
          int pid = tasks.ipcPid(x, processId);
          return word(switch (id) {
            case "mvs_shm_detach" -> registry.shmDetach(pid, x);
            case "mvs_shm_destroy" -> registry.shmDestroy(pid, x);
            default -> registry.mqDestroy(pid, x);
          });
        }
      case "mvs_shm_cas":
        if (!mvs || a.length != 4) return word(-22);
        return word(tasks.ipcFor(x) == null ? -9 : tasks.ipcFor(x).shmCas(tasks.ipcPid(x, processId), x, y, z, a[3]));
      case "mvs_pipe_close":
        if (!mvs || a.length != 2) return word(22);
        return word(tasks.ipcFor(x) == null ? 9 : tasks.ipcFor(x).pipeClose(tasks.ipcPid(x, processId), x, y));
      case "mvs_mq_create":
        if (!mvs || a.length != 2) return word(-22);
        return word(tasks.ipc.mqCreate(processId, x, y));
      case "mvs_pipe_read":
      case "mvs_pipe_write":
        if (!mvs || a.length != 4) return word(-22);
        return word(tasks.ipcFor(x) == null ? -9 : tasks.ipcFor(x).pipeTransfer(tasks.ipcPid(x, processId), heap, x, y, z, a[3],
            id.equals("mvs_pipe_write"), this::safePoint));
      case "mvs_mq_send":
      case "mvs_mq_receive":
        if (!mvs || a.length != 4) return word(-22);
        return word(tasks.ipcFor(x) == null ? -9 : tasks.ipcFor(x).mqTransfer(tasks.ipcPid(x, processId), heap, x, y, z, a[3],
            id.equals("mvs_mq_send"), this::safePoint));
      case "mvs_poll":
        {
          if (!mvs || a.length != 2 || y == 0) return word(22);
          GuestTasks.Task task = tasks.find(x, taskId, 0);
          if (task == null) return word(3);
          heap.put(y, 4, task.result.isDone() ? 1 : 0);
          return word(0);
        }
      case "pthread_self":
      case "mvs_taskid":
      case "mvs_getpid":
        return word(!mvs || a.length != 0 ? -1 : id.equals("mvs_getpid") ? processId : taskId);
      case "mvs_yield":
      case "mvs_sleep":
        {
          boolean sleep = id.equals("mvs_sleep");
          if (!mvs || a.length != (sleep ? 1 : 0) || x < 0 || x > 1000) return word(22);
          if (tasks.cancelled()) return word(4);
          try {
            if (x == 0) Thread.yield();
            for (int remaining = x; remaining > 0; remaining -= 50) {
              int rc = safePoint();
              if (rc != 0) return word(rc);
              Thread.sleep(Math.min(50, remaining));
            }
            return word(safePoint());
          } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return word(4);
          }
        }
      case "pthread_mutex_init":
      case "pthread_mutex_destroy":
        {
          boolean init = id.equals("pthread_mutex_init");
          if (!mvs || a.length != (init ? 2 : 1) || (init && y != 0)) return word(22);
          return word(mutexes.configure(heap, x, init));
        }
      case "pthread_mutex_lock":
      case "pthread_mutex_trylock":
      case "pthread_mutex_unlock":
      case "mvs_lock":
      case "mvs_unlock":
        {
          if (!mvs || a.length != 1) return word(22);
          String operation = id.endsWith("trylock") ? "trylock" : id.endsWith("unlock") ? "unlock" : "lock";
          return word(mutexes.change(heap, x, operation, this::safePoint));
        }
      case "sem_init":
      case "sem_destroy":
      case "sem_wait":
      case "sem_trywait":
      case "sem_post":
      case "sem_getvalue":
        {
          int count = id.equals("sem_init") ? 3 : id.equals("sem_getvalue") ? 2 : 1;
          if (!mvs || a.length != count) return word(22);
          return word(mutexes.semaphore(heap, x, id, y, z, this::safePoint));
        }
      case "pthread_cond_init":
      case "pthread_cond_destroy":
      case "pthread_cond_wait":
      case "pthread_cond_signal":
      case "pthread_cond_broadcast":
        {
          int count = id.equals("pthread_cond_init") || id.equals("pthread_cond_wait") ? 2 : 1;
          if (!mvs || a.length != count) return word(22);
          return word(mutexes.condition(heap, x, id, y, this::safePoint));
        }
      case "malloc":
      case "memalloc":
      case "malloc24":
      case "malloc31":
      case "getmain":
      case "calloc":
        {
          long n = id.equals("calloc") ? (long) x * y : x;
          boolean upper =
              switch (id) {
                case "malloc24" -> false;
                case "malloc31" -> true;
                case "getmain" -> y == 31 || y == 1;
                default -> high;
              };
          return new Value(CHAR.pointer(), heap.allocate(x < 0 ? 0 : n, upper, true));
        }
      case "realloc":
        return new Value(CHAR.pointer(), heap.resize(x, y, high));
      case "free":
      case "freemain":
        heap.free(x);
        return word(0);
      case "memset":
        {
          byte[] b = heap.read(x, z);
          Arrays.fill(b, (byte) y);
          heap.write(x, b);
          break;
        }
      case "memcpy":
      case "memmove":
        heap.write(x, heap.read(y, z));
        break;
      case "memcmp":
        return word(Arrays.compareUnsigned(heap.read(x, z), heap.read(y, z)));
      case "strlen":
        return word(heap.string(x).length());
      case "strcpy":
        heap.string(x, heap.string(y));
        break;
      case "strncpy":
        {
          byte[] b = heap.read(x, z);
          Arrays.fill(b, (byte) 0);
          byte[] src = heap.string(y).getBytes(esa390.CodePage.cText());
          System.arraycopy(src, 0, b, 0, Math.min(z, src.length));
          heap.write(x, b);
          break;
        }
      case "strcat":
        heap.string(x, heap.string(x) + heap.string(y));
        break;
      case "strcmp":
        return word(heap.string(x).compareTo(heap.string(y)));
      case "strncmp":
        {
          String l = heap.string(x), r = heap.string(y);
          return word(
              l.substring(0, Math.min(z, l.length()))
                  .compareTo(r.substring(0, Math.min(z, r.length()))));
        }
      case "atoi":
        {
          Matcher m = Pattern.compile("^\\s*([+-]?\\d+)").matcher(heap.string(x));
          return word(m.find() ? Integer.parseInt(m.group(1)) : 0);
        }
      case "abs":
        return word(Math.abs(x));
      case "exit":
        throw new Exit(x);
      default:
        return word(streams.call(id, a, taskId != 0));
    }
    return new Value(CHAR.pointer(), x);
  }

  /** Non-local C exit, caught only at the guest execution boundary. */
  private static final class Exit extends RuntimeException {
    /** Serialization version. */
    private static final long serialVersionUID = 1L;

    /** Requested exit status. */
    final int rc;

    /**
     * Preserve the requested return code.
     *
     * @param rc status
     */
    Exit(int rc) {
      this.rc = rc;
    }
  }

  /**
   * Run a new interpreter on its own Java thread with a private stack and budget.
   * @param member selected function
   * @param argument copied pointer word (thread) or integer (process)
   * @param tid assigned guest handle
   * @param process true for a fresh address space
   * @return guest function result
   */
  private int runWorker(String member, int argument, int tid, boolean process) {
    taskId = tid;
    deadline = System.nanoTime() + 30_000_000_000L;
    if (process) {
      processId = tid;
      streams = new Streams(heap, device);
    }
    if (control != null) control.enter();
    int status = 8;
    RuntimeException failure = null;
    try {
      try {
        if (safePoint() != 0) throw bad("Execution limit");
        if (process) for (Stmt init : globals) init.run();
        status = val(call(member, new int[] {argument}));
      } catch (Exit exit) {
        status = exit.rc;
      }
      mutexes.abandon();
      tasks.closeChildren(taskId);
      if (process && !control.killed()) streams.finish();
    } catch (RuntimeException ex) {
      failure = ex;
    } finally {
      mutexes.abandon();
      tasks.closeChildren(taskId);
      if (process) { streams.closeNetwork(); tasks.closeProcess(processId); }
      if (control != null) control.leave();
    }
    if (failure != null) {
      if (!process) throw failure;
      int code = control.fail();
      if (code != 137) throw failure;
      return code;
    }
    return process ? control.finish(status) : status;
  }

  /**
   * Execute this instance once, flushing streams on return from main or exit.
   *
   * @param memory private address space
   * @param driver device callbacks bound to the calling guest
   * @return guest return code
   */
  public int run(Heap memory, Streams.Device driver) {
    return execute(memory, driver, new int[0], () -> false);
  }

  /**
   * Call a C main with scalar fullword arguments copied from assembler.
   * @param memory private checked address space
   * @param driver the current guest's device services
   * @param args signed fullwords, not guest addresses
   * @return signed fullword result
   */
  public int runWithArgs(Heap memory, Streams.Device driver, int[] args) {
    Function entry = functions.get("main");
    if (args.length > 16 || entry.params.size() != args.length
        || !entry.result.equals(INT) || entry.params.values().stream().anyMatch(t -> !t.equals(INT)))
      throw bad("C callable signature requires int main with fullword arguments");
    return execute(memory, driver, args.clone(), () -> false);
  }

  /**
   * Execute a normal entry with the current MVS job cancellation predicate.
   * @param memory private address space
   * @param driver guest device callbacks
   * @param cancelled cancellation predicate
   * @return program result
   */
  public int run(Heap memory, Streams.Device driver, BooleanSupplier cancelled) {
    return execute(memory, driver, new int[0], cancelled);
  }

  /**
   * Execute a callable entry with the current job cancellation predicate.
   * @param memory private address space
   * @param driver guest device callbacks
   * @param args scalar arguments
   * @param cancelled cancellation predicate
   * @return function result
   */
  public int runWithArgs(Heap memory, Streams.Device driver, int[] args, BooleanSupplier cancelled) {
    Function entry = functions.get("main");
    if (args.length > 16 || entry.params.size() != args.length
        || !entry.result.equals(INT) || entry.params.values().stream().anyMatch(t -> !t.equals(INT)))
      throw bad("C callable signature requires int main with fullword arguments");
    return execute(memory, driver, args.clone(), cancelled);
  }

  /**
   * Run the initialized entry with the selected scalar argument vector.
   * @param memory private checked address space
   * @param driver guest device services
   * @param args arguments for main
   * @param cancelled owning job cancellation predicate
   * @return main result or exit status
   */
  private int execute(Heap memory, Streams.Device driver, int[] args, BooleanSupplier cancelled) {
    return execute(memory, driver, args, cancelled, null);
  }

  /**
   * Start a foreground program. Keep command strings separate from the
   * assembler ABI, where every operand is already a guest fullword.
   * @param memory checked guest storage
   * @param driver session devices
   * @param cancelled job cancellation probe
   * @param words program name followed by parsed command operands
   * @return guest exit status
   */
  public int runCommand(Heap memory, Streams.Device driver, BooleanSupplier cancelled, String[] words) {
    Function entry = functions.get("main");
    if (entry.params.isEmpty()) return run(memory, driver, cancelled);
    if (!entry.result.equals(INT) || !new ArrayList<>(entry.params.values()).equals(
        List.of(INT, CHAR.pointer().pointer())))
      throw bad("Expected int main(int argc, char **argv)");
    return execute(memory, driver, new int[0], cancelled, words);
  }

  /** Construct writable strings and a NULL-terminated vector of guest addresses.
   * @param words program name and arguments in caller order
   * @return the two fullwords passed to main
   */
  private int[] commandArguments(String[] words) {
    Scope temp = arguments == null ? global : arguments;
    int vector = reserve(temp, 4 * (words.length + 1));
    for (int i = 0; i < words.length; i++) {
      int address = reserve(temp, words[i].length() + 1);
      heap.string(address, words[i]);
      heap.put(vector + 4 * i, 4, address);
    }
    heap.put(vector + 4 * words.length, 4, 0);
    return new int[]{words.length, vector};
  }

  /** Initialize storage and devices before creating argv or evaluating main.
   * @param memory checked guest storage
   * @param driver session devices
   * @param args scalar operands for assembler callers
   * @param cancelled cancellation probe
   * @param words foreground operands or null for a scalar call
   * @return guest exit status
   */
  private int execute(Heap memory, Streams.Device driver, int[] args, BooleanSupplier cancelled, String[] words) {
    if (heap != null && serviceFrame == null) throw bad("Program already executed");
    budget = 500000;
    deadline = System.nanoTime() + 30_000_000_000L;
    mvs = "0".equals(driver.invoke("system", "", "")[0]);
    tasks = new GuestTasks(cancelled, mvs ? driver.namedIpc() : null);
    // Different processes have different FILE tables, but serialize the shared guest device.
    device = new Streams.Device() {
      @Override public synchronized byte[] transfer(String name, String mode, byte[] output) {
        return driver.transfer(name, mode, output);
      }
      @Override public TcpConnection openTcp(String endpoint) throws java.io.IOException { return driver.openTcp(endpoint); }
      @Override public String[] invoke(String operation, String name, String stem) {
        return driver.invoke(operation, name, stem);
      }
      @Override public int[] assemble(String source, int[] args) {
        return driver.assemble(source, args);
      }
      @Override public int cics(int index, byte[] data, byte[] key) {
        return driver.cics(index, data, key);
      }
    };
    heap = memory;
    streams = new Streams(heap, device);
    int rc;
    try {
      if (!ready) { for (Stmt init : globals) init.run(); ready = true; }
      rc = val(call("main", words == null ? args : commandArguments(words)));
    } catch (Exit exit) {
      rc = exit.rc;
    } catch (StackOverflowError e) {
      throw bad("C execution nesting limit");
    } finally {
      mutexes.abandon();
      tasks.close();
      streams.closeNetwork();
    }
    streams.finish();
    return rc;
  }
}
