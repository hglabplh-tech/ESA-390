// See C-DEVICES.md. No host compiler, filesystem access or reflection in guest calls.
package esa390.c;

import java.util.*;
import java.math.BigDecimal;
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
      this.alignment = Math.min(size,8);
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

  // ILP32 shares the storage width, but int and long are distinct C types.
  private static final Type LONG=new Type(4,null,null), ULONG=new Type(4,null,null);

  /** Test both unsigned fullword types before arithmetic or widening. */
  private static boolean unsignedWord(Type t){return t==UINT||t==ULONG;}

  private static final Type SCHAR=new Type(1,null,null), BRANCH=new Type(4,null,null), UINT=new Type(4,null,null),
      FLOAT=new Type(4,null,null), DOUBLE=new Type(8,null,null), SHORT=new Type(2,null,null),
      USHORT=new Type(2,null,null), CALLBACK=new Type(4,null,null);
  private boolean constantMode;
  private final Map<List<Type>,Type> callbackTypes=new HashMap<>();
  private final Map<Type,List<Type>> callbackSignatures=new HashMap<>();
  private final Set<String> references=new HashSet<>();
  private final Set<String> callbacks=new HashSet<>();
  /** Distinguish ellipsis declarations from fixed signatures at link time. */
  private final Set<String> variadicPrototypes=new HashSet<>();
  private final Map<String,List<Type>> prototypes=new HashMap<>();
  private final Map<String,Type> objects=new HashMap<>();
  private final Set<String> defined=new HashSet<>();
  private final Set<String> internalNames=new HashSet<>();
  /** Integer and character types. */
  private static final Type VOID = new Type(1, null, null);
  private static final Type INT = new Type(4, null, null), CHAR = new Type(1, null, null);

  /**
   * @param number floating value when immediate
   * Evaluated scalar or addressable storage.
   *
   * @param t expression type
   * @param v immediate value
   * @param p address for an lvalue
   * @param length original object size for sizeof
   */
  private record Value(Type t, int v, int p, int length, BigDecimal number) {
    Value(Type t,int v,int p,int length){this(t,v,p,length,null);}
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
          "(?s)\\s+|/\\*.*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])'|0[xX][a-fA-F0-9]+[uUlL]*|(?:[0-9]+\\.[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?[fFlL]?|[0-9]+[eE][+-]?[0-9]+[fFlL]?|[0-9]+[uUlL]*|[A-Za-z_]\\w*|\\+\\+|--|->|==|!=|<=|>=|&&|\\|\\||<<=|>>=|<<|>>|[-+*/%&|^]=|[{}()\\[\\];,.?:~!+*/%<>=&|^-]");

  /** Operators ordered from lowest to highest binding power. */
  private static final List<String> OPS =
      List.of(
          "",
          " = += -= *= /= %= &= |= ^= <<= >>= ",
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
          ("__vastart __savejmp __throwjmp abort isalpha isalnum isdigit isupper islower isspace iscntrl isgraph isprint ispunct isxdigit tolower toupper malloc memalloc malloc24 malloc31 calloc realloc free getmain freemain memset memcpy"
               + " open creat read write lseek close fsync isatty fileno memmove memcmp memchr memccpy bzero bcopy bcmp ffs isascii toascii isblank labs atol strtol strtoul strnlen strncat strdup strndup stpcpy strchr strrchr index rindex strstr strpbrk strspn strcspn strtok strtok_r strcasecmp strncasecmp strlen strcpy strncpy strcat strcmp strncmp atoi abs exit fopen"
               + " fclose fflush ferror feof clearerr ftell rewind fseek fread fwrite getc fgetc"
               + " getchar fgets putchar putc fputc puts fputs printf fprintf sprintf scanf fscanf"
               + " sscanf perror vsmrun vsmbinds vsmbindi vsmtext sqlrun sqlbinds sqlbindi sqlint sqltext cics_call panel lstopen lstput lstget webreq rxregister rxenv rxword rxset rexx rexx_stem guest_command system return_count pthread_create"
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
  private final Set<Type> unionTypes=new HashSet<>();
  private final Set<String> unionTags = new HashSet<>();
  /** Simple typedef names recognized in declarations and casts. */
  private final Map<String, Type> aliases = new HashMap<>();

  /** Global initialization statements. */
  private boolean parsingGlobal;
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
  /** strtok state belongs to this guest program, never to the host JVM. */
  private int nextToken;

  /** Compare guest bytes in the C locale without reading past a caller's limit. */
  private int compareBytes(int x, int y, int count, boolean fold) {
    for (int i=0; Integer.compareUnsigned(i,count)<0; i++) {
      int a=heap.get(x+i,1), b=heap.get(y+i,1);
      if (fold) {
        if (a>='A' && a<='Z') a+=32;
        if (b>='A' && b<='Z') b+=32;
      }
      if (a!=b || a==0) return a-b;
    }
    return 0;
  }

  /** Scan a bounded byte array, which need not contain a terminator. */
  private int boundedLength(int p,int limit) {
    int n=0;
    while (Integer.compareUnsigned(n,limit)<0 && heap.get(p+n,1)!=0) n++;
    return n;
  }

  /** Parse a 32-bit guest long, updating the optional end pointer in guest memory. */
  private Value parseLong32(int p, int end, int base, boolean unsigned) {
    String text=heap.string(p);
    int i=0;
    while(i<text.length() && " \t\n\r\f\013".indexOf(text.charAt(i))>=0) i++;
    boolean minus=text.startsWith("-",i);
    if(minus || text.startsWith("+",i)) i++;
    if ((base==0 || base==16) && text.regionMatches(true,i,"0x",0,2)
        && i+2<text.length() && Character.digit(text.charAt(i+2),16)>=0) {
      i+=2; base=16;
    }
    if(base==0) base=text.startsWith("0",i)?8:10;
    int start=i;
    long limit=unsigned?4294967295L:(minus?2147483648L:2147483647L), value=0;
    if(base>=2 && base<=36) {
      while(i<text.length()) {
        int d=Character.digit(text.charAt(i),base);
        if(d<0) break;
        value=Math.min(limit+1,value*base+d);
        i++;
      }
    }
    if(end!=0) heap.put(end,4,p+(i==start?0:i));
    long result=value>limit?(unsigned || !minus?limit:-limit):(minus?-value:value);
    return unsigned?new Value(UINT,(int)result):word((int)result);
  }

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
    if (s.matches("#include<(stdio|stdlib|string|strings|stddef|esa390|pthread|semaphore|mvsipc)\\.h>")) return;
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
  public GuestC(String source) {this(source,false);}

  /** Parse an individual object or a linked program. */
  private GuestC(String source, boolean relocatable) {
    source=esa390.sql.Embedded.translate(source,"C");
    this.source = source;
    constants.put("INT_MAX",Integer.MAX_VALUE);
    constants.put("INT_MIN",Integer.MIN_VALUE);
    constants.put("LONG_MAX",Integer.MAX_VALUE);
    constants.put("LONG_MIN",Integer.MIN_VALUE);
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
    if (source.length() > 2097152) throw new IllegalArgumentException("C source limit");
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
        if(eat("typedef")){readAliases();continue;}
        boolean local=eat("static"), external=eat("extern");
        Type t=type();
        if(eat(";"))continue;
        readDeclarators(t,local,external,false);
      }
    } catch (StackOverflowError e) {
      throw bad("C nesting limit");
    }
    globals.addAll(0,allocations);
    if(relocatable)return;
    for(String id:objects.keySet())if(!defined.contains(id)&&references.contains(id))throw bad("Unresolved object "+id);
    for(String id:prototypes.keySet())if(references.contains(id)&&!functions.containsKey(id)&&!LIB.contains(id))
      throw bad("Unresolved function "+id);
    calls.removeAll(callbacks);
    if (!functions.containsKey("main")) throw bad("Missing main");
    entries.addAll(new TreeSet<>(functions.keySet()));
    calls.removeAll(LIB);
    calls.removeAll(functions.keySet());
    if (!calls.isEmpty()) throw bad("Unknown functions " + calls);
  }

  /** Keep typedef names within the enclosing lexical scope. */
  private void readAliases(){
    Type base=type();
    do{
      Decl d=declarator(base,false);
      Type old=aliases.putIfAbsent(d.id,d.type);
      if(old!=null&&old!=d.type)throw bad("Inconsistent typedef "+d.id);
    }while(eat(","));
    need(";");
  }

  /** Parse declarators sharing a base type and record prototypes for the linker. */
  private void readDeclarators(Type t,boolean local,boolean external,boolean prototypeOnly) {
    for (;;) {
      Decl decl=declarator(t,false);
      Type result=decl.type;
      String id=decl.id;
      boolean alreadyStatic=local&&!internalNames.add(id);
      if (!eat("(")) {
        Type old=objects.putIfAbsent(id,result);
        if(prototypes.containsKey(id)||(old!=null&&old!=result))throw bad("Conflicting symbol "+id);
        if(external&&!peek().equals("=")){if(eat("[")){if(!eat("]")){constantExpression();need("]");}}if(eat(","))continue;need(";");break;}
        // A repeated file-static scalar declaration can be tentative.
        if(alreadyStatic && defined.contains(id) && decl.dimension<0 && eat(";"))break;
        if(prototypeOnly)throw bad("Expected extern prototype");
        if(!defined.add(id))throw bad("Duplicate object "+id);
        parsingGlobal=true;globals.add(declaration(t,decl));parsingGlobal=false;
        break;
      }
      boolean variadic=false;
      Map<String, Type> params = new LinkedHashMap<>();
      if (peek().equals("void") && code.get(at + 1).equals(")")) at++;
      if (!eat(")")) {
        do {
          if (eat(".")) {
            if(params.isEmpty())throw bad("Ellipsis requires a fixed parameter");
            need(".");need(".");
            variadic=true;
            break;
          }
          Decl d=declarator(type(),true);
          Type arg=d.dimension>=0?d.type.pointer():d.type;
          String n=d.id.isEmpty()?":arg"+params.size():d.id;
          if (eat("[")) {
            need("]");
            arg = arg.pointer();
          }
          if(params.put(n,arg)!=null)throw bad("Duplicate parameter "+n);
        } while (eat(","));
        need(")");
      }
      var signature=new ArrayList<Type>();
      signature.add(result);signature.addAll(params.values());
      var previous=prototypes.putIfAbsent(id,signature);
      if(objects.containsKey(id)||(previous!=null&&!previous.equals(signature)))throw bad("Conflicting function "+id);
      if(previous!=null && variadic!=variadicPrototypes.contains(id))throw bad("Conflicting ellipsis "+id);
      if(variadic)variadicPrototypes.add(id);
      if(eat(","))continue;
      if(eat(";"))break;
      if(prototypeOnly)throw bad("Nested definition");

      if (!peek().equals("{")) throw bad("Expected function body");
      if (functions.put(id, new Function(result,params,functionBody())) != null)
        throw bad("Duplicate function");
      break;
    }
  }

  /**
   * Describe the current parse location.
   *
   * @param reason failure
   * @return diagnostic
   */
  private IllegalArgumentException bad(String reason) {
    return new IllegalArgumentException(reason + " near " + peek() + " (token " + at + ")"+ (Boolean.getBoolean("esa.c.trace")?code.subList(Math.max(0,at-8),Math.min(code.size(),at+6)):""));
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
            "float","double","short","enum","volatile","register","auto",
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
    while(eat("const")||eat("volatile")||eat("auto")||eat("register")){}
    if (aliases.containsKey(peek())) return aliases.get(pop());
    if(eat("enum")){
      if(!peek().equals("{"))name();
      if(eat("{")){
        int n=0;
        while(!eat("}")){
          String k=name();
          if(eat("="))n=constantExpression();
          constants.put(k,n++);
          if(!eat(",")){need("}");break;}
        }
      }
      return INT;
    }
    if(eat("float"))return FLOAT;
    if(eat("double"))return DOUBLE;
    boolean unsigned=eat("unsigned"),sign=unsigned||eat("signed");
    if(eat("short")){if(!sign){unsigned=eat("unsigned");if(!unsigned)eat("signed");}eat("int");return unsigned?USHORT:SHORT;}
    if (eat("char")) return sign&&!unsigned?SCHAR:CHAR;
    if (eat("void")) return VOID;
    if (eat("long")) {
      if(!sign){unsigned=eat("unsigned");if(!unsigned)eat("signed");}
      if(eat("double"))throw bad("Extended precision long double unavailable");
      eat("int");
      return unsigned?ULONG:LONG;
    }
    if (eat("int") || eat("FILE") || eat("pthread_t") || eat("pthread_mutex_t") || eat("pthread_cond_t") || eat("sem_t") || eat("size_t") || sign) return unsigned?UINT:INT;
    boolean union = eat("union");
    if (!union) need("struct");
    String tag = peek().equals("{") ? ":anonymous" + at : name();
    if (structs.containsKey(tag) && unionTags.contains(tag) != union)
      throw bad("Wrong aggregate kind " + tag);
    if (union) unionTags.add(tag);
    Type result = structs.computeIfAbsent(tag, k -> new Type(0, null, new LinkedHashMap<>()));
    if(union)unionTypes.add(result);
    if (!eat("{")) return result;
    if (result.size != 0 || !defining.add(tag)) throw bad("Duplicate aggregate " + tag);
    Map<String, Field> fields = result.fields;
    int size = 0, alignment = 1;
    while (!eat("}")) {
      Type base = type();
      do {
        Decl member=declarator(base,false);
        Type t=member.type;String id=member.id;
        int count = Math.max(0,member.dimension);
        if (eat("[")) {
          count=constantExpression();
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

  /** A bound name and type, including parenthesized callback declarators. */
  private record Decl(String id,Type type,int dimension) {
    Decl(String id,Type type){this(id,type,-1);}
  }

  /** Read an ordinary pointer, array element or function pointer name. */
  private Decl declarator(Type base,boolean optional){
    Type t=stars(base);
    if(peek().equals("(")&&at+1<code.size()&&code.get(at+1).equals("*")){
      need("(");need("*");eat("const");
      String id=optional&&peek().equals(")")?"":name();
      int dimension=-1;
      if(eat("[")){
        if(eat("]"))dimension=0;
        else{dimension=constantExpression();need("]");if(dimension<1)throw bad("Callback array size");}
      }
      need(")");need("(");
      List<Type> signature=new ArrayList<>();signature.add(t);
      if(peek().equals("void")&&code.get(at+1).equals(")"))at++;
      if(!eat(")")){
        do{
          Decl arg=declarator(type(),true);
          Type param=arg.type;
          if(eat("[")){if(!eat("]")){constantExpression();need("]");}param=param.pointer();}
          signature.add(param);
        }while(eat(","));
        need(")");
      }
      t=callbackTypes.computeIfAbsent(signature,k->new Type(4,null,null));
      callbackSignatures.put(t,signature);
      callbacks.add(id);
      return new Decl(id,t,dimension);
    }
    String id=optional&&(peek().equals(",")||peek().equals(")")||peek().equals("["))?"":name();
    if(callbackSignatures.containsKey(t))callbacks.add(id);
    return new Decl(id,t);
  }

  /** Resolve entry numbers only against functions loaded in this guest program. */
  private String target(Value pointer){
    int index=val(pointer)-1;
    if(index<0||index>=entries.size())throw bad("Null or invalid function pointer");
    String id=entries.get(index);
    if(pointer.t!=CALLBACK&&!Objects.equals(callbackSignatures.get(pointer.t),prototypes.get(id)))
      throw bad("Function pointer signature mismatch: "+id);
    return id;
  }

  /** One dynamic execution of a compound block or control-flow tape. */
  private static final class Cursor {
    int pc, resume, result;
    final Set<Integer> tickets=new HashSet<>();
  }
  /** Non-local transfer never crosses a guest or JVM boundary. */
  private static final class Transfer extends RuntimeException {
    final int ticket, result;
    Transfer(int t,int n){super(null,null,false,false);ticket=t;result=n==0?1:n;}
  }
  private record Point(Cursor owner,int pc,Scope scope,Set<String> names,int allocated){}
  private final Map<Integer,Point> saved=new HashMap<>();
  private Cursor cursor;
  private int serial;
  private record Arguments(Value[] values, int first){}
  private Arguments variableArgs;
  private record Position(Arguments args,int index){}
  private final Map<Integer,Position> positions=new HashMap<>();

  /** Invalidate checkpoints when their enclosing compound statement ends. */
  private void leave(Cursor outer){
    cursor.tickets.forEach(saved::remove);
    cursor=outer;
  }

  /** Resume only the matching active invocation. Discard locals declared after the checkpoint. */
  private int resume(Transfer t){
    Point point=saved.get(t.ticket);
    if(point==null||point.owner!=cursor)throw t;
    if(!frames.contains(point.scope))throw bad("Expired jump scope");
    Scope frame=point.scope;
    frame.vars.keySet().retainAll(point.names);
    while(frame.storage.size()>point.allocated)heap.discard(frame.storage.remove(frame.storage.size()-1));
    cursor.resume=t.ticket;cursor.result=t.result;
    return point.pc;
  }

  /** Retrieve a promoted argument using a checked guest cursor. */
  private Value nextArgument(Value list,Type type){
    Position p=positions.get(val(list));
    if(p==null||p.index>=p.args.values.length)throw bad("Invalid or exhausted va_list");
    Value item=p.args.values[p.index];
    if(real(type)!=real(item.t)||type==FLOAT||type.size<4)throw bad("Incorrect promoted va_arg type");
    positions.put(val(list),new Position(p.args,p.index+1));
    return convert(type,item);
  }

  /** Evaluate arguments once and retain their real precision through calls. */
  private Expr invocation(String direct,Expr indirect){
    List<Expr> args=new ArrayList<>();
    if(!eat(")")){
      do{args.add(expr(1));}while(eat(","));
      need(")");
    }
    return ()->{
      if(constantMode)throw bad("Call in constant expression");
      String id=direct;
      if(indirect!=null)id=target(indirect.eval());
      else if(callbacks.contains(id)){
        Value local=null;
        for(Scope frame:frames)if(frame.vars.containsKey(id)){local=frame.vars.get(id);break;}
        if(local==null)local=global.vars.get(id);
        if(local!=null)id=target(local);
      }
      Value[] values=new Value[args.size()];
      int[] words=new int[args.size()];
      for(int i=0;i<args.size();i++){values[i]=snapshot(args.get(i).eval());words[i]=val(values[i]);}
      return invoke(id,words,values);
    };
  }

  /** Follow recursive layouts only once while finding exported ABI types. */
  private void expose(Type t,Set<Type> seen){
    if(!seen.add(t))return;
    if(t.base!=null)expose(t.base,seen);
    if(t.fields!=null)t.fields.values().forEach(f->expose(f.type,seen));
    if(callbackSignatures.containsKey(t))callbackSignatures.get(t).forEach(a->expose(a,seen));
  }

  /** Report relocated function indices and data widths for a validated linked program. */
  public String linkageMap(){
    StringBuilder out=new StringBuilder("ENTRY  INDEX  SYMBOL\n");
    for(int i=0;i<entries.size();i++)out.append("ENTRY  ").append(i+1).append("  ").append(entries.get(i)).append('\n');
    for(String id:new TreeSet<>(defined))out.append("DATA   ").append(objects.get(id).size).append("  ").append(id).append('\n');
    return out.toString();
  }

  /** Compile a checked, relocatable token unit. Private symbols receive a unit prefix. */
  public static String object(String name,String source){
    if(!name.matches("[A-Z0-9_@$#]{1,8}"))throw new IllegalArgumentException("Invalid object name");
    GuestC unit=new GuestC(source,true);
    StringBuilder tokens=new StringBuilder("/*ESA-C1 "+name+"*/\n");
    String prefix="__unit_"+java.util.HexFormat.of().formatHex(name.getBytes(java.nio.charset.StandardCharsets.US_ASCII))+"_";
    if(unit.any)tokens.append("#pragma rmode(any)\n");
    if(unit.high)tokens.append("#pragma heap(above)\n");
    // A private tag is scoped to its translation unit, independently of ordinary names.
    Set<Type> exported=new HashSet<>();
    unit.prototypes.forEach((id,types)->{if(!unit.internalNames.contains(id))types.forEach(t->unit.expose(t,exported));});
    unit.objects.forEach((id,t)->{if(!unit.internalNames.contains(id))unit.expose(t,exported);});
    String prev="";
    for(String token:unit.code){
      boolean tag=prev.equals("struct")||prev.equals("union");
      if(tag?unit.structs.containsKey(token)&&!exported.contains(unit.structs.get(token)):
         !prev.equals(".")&&!prev.equals("->")&&unit.internalNames.contains(token))tokens.append(prefix);
      prev=token;
      tokens.append(token).append(token.equals(";")||token.equals("}")?'\n':' ');
      if(tokens.length()>2097152)throw new IllegalArgumentException("Object limit");
    }
    return tokens.toString();
  }

  /**
   * Parse pointer declarators.
   *
   * @param t base type
   * @return resulting type
   */
  private Type stars(Type t) {
    while (eat("*")) {t=t.pointer();while(eat("const")||eat("volatile")){}}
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
    if (constantMode)return;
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
    if(real(a.t))return decimal(a).intValue();
    int n=a.p == 0 ? a.v : heap.get(a.p,a.t.size);
    return a.t==SHORT?(short)n:a.t==SCHAR?(byte)n:n;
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
    if(real(dst.t)){
      if(dst.p==0)throw bad("Expected floating lvalue");
      heap.write(dst.p,CReal.encode(decimal(src),dst.t.size));
      return snapshot(dst);
    }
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
    if(real(a.t))return assign(a,word(v));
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
    return bindIn(scope,name,t,count);
  }

  /** Static locals use permanent storage while their names remain lexical. */
  private Value bindIn(Scope scope,String name,Type t,int count){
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
    if (functions.containsKey(id)) return new Value(CALLBACK,1+entries.indexOf(id));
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

  private record Init(Type t,int offset,Expr value){}

  /** Recursively lay out explicitly braced C90 lists in declaration order. */
  private int initializer(Type t,int count,int offset,List<Init> out){
    if(!eat("{")){
      if(count>0&&t==CHAR&&peek().startsWith("\"")){
        String text=unquote(pop());
        if(text.length()>count)throw bad("String exceeds field");
        for(int i=0;i<text.length();i++){
          int c=text.charAt(i);
          out.add(new Init(t,offset+i,()->word(c)));
        }
        return count;
      }
      if(count>=0||t.fields!=null)throw bad("Expected nested braces");
      out.add(new Init(t,offset,expr(1)));return 1;
    }
    int i=0;
    List<Field> fields=t.fields==null?List.of():new ArrayList<>(t.fields.values());
    do{
      if(count>=0){
        if(count>0&&i>=count)throw bad("Excess array initializer");
        initializer(t,-1,Math.addExact(offset,Math.multiplyExact(i,t.size)),out);
      }else if(t.fields!=null){
        if(i>=fields.size()||(i>0&&unionTypes.contains(t)))throw bad("Excess member initializer");
        Field f=fields.get(i);
        initializer(f.type,f.count==0?-1:f.count,offset+f.offset,out);
      }else{
        if(i>0)throw bad("Excess scalar initializer");
        out.add(new Init(t,offset,expr(1)));
      }
      i++;
    }while(eat(",")&&!peek().equals("}"));
    need("}");
    return i;
  }

  /**
   * Compile comma-separated variable declarations.
   *
   * @param base common type
   * @param decl first declarator
   * @return initializer
   */
  private Stmt declaration(Type base,Decl decl){return declaration(base,decl,false);}

  /** Address allocation precedes evaluation of file-scope initializers. */
  private final List<Stmt> allocations=new ArrayList<>();

  /** Parse one declaration and its optional remaining declarators. */
  private Stmt declaration(Type base, Decl decl,boolean persistent) {
    String slot=":static"+at;
    Type t=decl.type;
    String id=decl.id;
    if (t.size == 0) throw bad("Incomplete object " + id);
    boolean arr=decl.dimension>=0||eat("[");
    int n=Math.max(0,decl.dimension);
    if(arr&&decl.dimension<0&&!eat("]")) {
      n=constantExpression();
      if (n <= 0) throw bad("Invalid array size");
      need("]");
    }
    boolean init = eat("=");
    String literal = arr && init && peek().startsWith("\"") ? unquote(pop()) : null;
    List<Init> elements=new ArrayList<>();
    boolean braced=init&&literal==null&&peek().equals("{");
    if(braced){
      int used=initializer(t,arr?n:-1,0,elements);
      if(arr&&n==0)n=used;
    }else if(arr&&init&&literal==null)throw bad("Array requires a list");
    if(arr&&n==0&&literal==null)throw bad("Missing array length");
    if(literal!=null&&n>0&&literal.length()>n)throw bad("String exceeds array");
    int count=arr&&n==0?literal.length()+1:n;
    Expr e=init&&!arr&&!braced?expr(1):null;
    boolean file=parsingGlobal;
    if(file){
      if(objects.putIfAbsent(id,t)!=null && objects.get(id)!=t)throw bad("Conflicting object "+id);
      defined.add(id);
    }
    if(file)allocations.add(()->{bindIn(global,id,t,count);return null;});
    Stmt rest=eat(",")?declaration(base,declarator(base,false),persistent):null;
    if (rest == null) need(";");
    return () -> {
      if (serviceFrame != null && frames.peek() == serviceFrame && serviceFrame.vars.containsKey(id))
        return rest == null ? null : rest.run();
      Value a;
      if(persistent){
        boolean exists=global.vars.containsKey(slot);
        a=exists?global.vars.get(slot):bindIn(global,slot,t,count);
        if(frames.peek().vars.putIfAbsent(id,a)!=null)throw bad("Duplicate "+id);
        if(exists)return rest==null?null:rest.run();
      }else a=file?global.vars.get(id):bind(id,t,count);
      int address=arr?a.v:a.p;
      if(braced||literal!=null)heap.write(address,new byte[a.length]);
      if(literal!=null){
        if(count==literal.length())for(int i=0;i<count;i++)heap.put(address+i,1,literal.charAt(i));
        else heap.string(address,literal);
      }
      for(Init item:elements)assign(new Value(item.t,0,address+item.offset,item.t.size),item.value.eval());
      if(e!=null)assign(a,e.eval());
      return rest == null ? null : rest.run();
    };
  }

  /**
   * Compile a statement including structured control flow.
   *
   * @return executable statement
   */
  private Stmt statement() {
    if(eat("typedef")){readAliases();return ()->null;}
    if(eat("extern")){readDeclarators(type(),false,true,true);return () -> null;}
    if (eat("{")) {
      var before=new HashMap<>(aliases);
      List<Stmt> list = new ArrayList<>();
      int marker = -1;
      while (!eat("}")) {
        if (peek().equals("RXREADY") && code.get(at + 1).equals("(")) {
          at++; need("("); need(")"); need(";");
          marker = list.size();
        } else list.add(statement());
      }
      aliases.clear();aliases.putAll(before);
      final int restart = Math.max(0, marker);
      return () -> {
        boolean root = serviceFrame != null && depth == 1 && frames.size() == 1;
        frames.push(root ? serviceFrame : new Scope());
        try {
          Cursor outer=cursor;cursor=new Cursor();
          try {
          for (int i = root && resumed ? restart : 0; i < list.size(); i++) {
            Stmt st = list.get(i);
            tick();
            cursor.pc=i;
            Value r;
            try{r=st.run();}catch(Transfer t){i=resume(t)-1;continue;}
            if (r != null) return r;
          }
          return null;
          }finally{leave(outer);}
        } finally {
          Scope expired = frames.pop();
          if (!root) expired.storage.forEach(heap::discard);
        }
      };
    }
    if (eat(";")) return () -> null;
    if (eat("return")) {
      if (eat(";")) return () -> word(0);
      Expr e = sequence();
      need(";");
      return () -> snapshot(e.eval());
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
      Expr cond = sequence();
      need(")");
      Stmt yes = statement(), no = eat("else") ? statement() : () -> null;
      return () -> (truth(cond.eval()) ? yes : no).run();
    }
    if (peek().equals("while") || peek().equals("for")) {
      boolean loop = pop().equals("for");
      need("(");
      Expr init = loop && !peek().equals(";") ? sequence() : null;
      if (loop) need(";");
      Expr test = loop && peek().equals(";") ? () -> word(1) : sequence();
      if (loop) need(";");
      Expr step = loop && !peek().equals(")") ? sequence() : null;
      need(")");
      Stmt body = statement();
      return () -> {
        if (init != null) init.eval();
        while (truth(test.eval())) {
          tick();
          Value r = body.run();
          if (r == BREAK) break;
          if (r != null && r != CONTINUE) return r;
          if (step != null) step.eval();
        }
        return null;
      };
    }
    boolean persistent=eat("static");
    if (persistent||typed()) {
      Type t = type();
      if (eat(";")) return () -> null;
      Decl d=declarator(t,false);return declaration(t,d,persistent);
    }
    Expr e = sequence();
    need(";");
    return () -> {
      e.eval();
      return null;
    };
  }

    /** Parse a comma expression in a loop header or expression statement. */
  private Expr sequence(){
      Expr result=expr(1);
      while(eat(",")){Expr a=result,b=expr(1);result=()->{a.eval();return b.eval();};}
      return result;
    }

  /** Evaluate integer constant expressions used for widths, enums and cases. */
  private int constantExpression(){
    boolean old=constantMode;
    try{constantMode=true;return val(expr(2).eval());}
    finally{constantMode=old;}
  }

  /** Convert to the requested machine type at assignment and call boundaries. */
  private Value convert(Type t,Value a){
    if(real(t))return floating(t,decimal(a));
    int n=val(a);
    if(t==SCHAR)n=(byte)n;
    if(t==CHAR)n&=255;
    if(t==SHORT)n=(short)n;
    if(t==USHORT)n&=65535;
    return new Value(t,n);
  }

  /** Capture the current value before local storage goes out of scope. */
  private Value snapshot(Value a){return convert(a.t,a);}

  /** Identify machine floating formats. */
  private static boolean real(Type t){return t==FLOAT||t==DOUBLE;}

  /** Read an immediate or stored number at full guest precision. */
  private BigDecimal decimal(Value a){
    if(!real(a.t))return BigDecimal.valueOf(unsignedWord(a.t)?Integer.toUnsignedLong(val(a)):val(a));
    return a.p==0?a.number:CReal.decode(heap.read(a.p,a.t.size));
  }

  /** Round an intermediate to the requested floating-point width. */
  private Value floating(Type t,BigDecimal number){
    return new Value(t,0,0,t.size,CReal.decode(CReal.encode(number,t.size)));
  }

  /** C conditions compare the original scalar with zero. */
  private boolean truth(Value a){return real(a.t)?decimal(a).signum()!=0:val(a)!=0;}

  /** Perform arithmetic using the common floating format of the two operands. */
  private Value arithmetic(Value a,String op,Value b){
    BigDecimal x=decimal(a),y=decimal(b);
    Type t=a.t==DOUBLE||b.t==DOUBLE?DOUBLE:FLOAT;
    int c=x.compareTo(y);
    return switch(op){
      case "+" -> floating(t,x.add(y));
      case "-" -> floating(t,x.subtract(y));
      case "*" -> floating(t,x.multiply(y));
      case "/" -> floating(t,x.divide(y,java.math.MathContext.DECIMAL128));
      case "==" -> word(c==0?1:0);
      case "!=" -> word(c!=0?1:0);
      case "<" -> word(c<0?1:0);
      case "<=" -> word(c<=0?1:0);
      case ">" -> word(c>0?1:0);
      case ">=" -> word(c>=0?1:0);
      default -> throw bad("Invalid real operator "+op);
    };
  }

  /** Each destination retains its lexical block path for scope unwinding on goto. */
  private record Step(List<Integer> path, Stmt statement) {}

  /** Control transfers are resolved once per function, then shared by recursive calls. */
  private final class Flow {
    final List<Step> tape=new ArrayList<>();
    final Map<String,int[]> labels=new HashMap<>();
    final List<Integer> path=new ArrayList<>();
    int nextScope;
    int[] stop,again;
    Map<Integer,Integer> cases;
    int[] otherwise;

    /** Emit one instruction, capturing its enclosing scopes. */
    void emit(Stmt statement){tape.add(new Step(List.copyOf(path),statement));}

    /** Encode a next-instruction address separately from C return values. */
    Value jump(int address){return new Value(BRANCH,address);}

    /** Parse a control statement and patch its forward destinations. */
    void read(){
      if(eat("{")){
        var before=new HashMap<>(aliases);
        path.add(++nextScope);
        while(!eat("}"))read();
        path.remove(path.size()-1);
        aliases.clear();aliases.putAll(before);
      }else if(eat("typedef")){readAliases();
      }else if(eat("case")){
        if(cases==null)throw bad("case outside switch");
        int value=constantExpression();
        need(":");
        if(cases.put(value,tape.size())!=null)throw bad("Duplicate case");
        read();
      }else if(eat("default")){
        if(otherwise==null||otherwise[0]>=0)throw bad("Unexpected default");
        need(":");otherwise[0]=tape.size();read();
      }else if(at+1<code.size()&&code.get(at+1).equals(":")){
        int[] label=labels.computeIfAbsent(name(),k->new int[]{-1});
        if(label[0]>=0)throw bad("Duplicate label");
        need(":");label[0]=tape.size();read();
      }else if(eat("goto")){
        int[] target=labels.computeIfAbsent(name(),k->new int[]{-1});
        need(";");emit(()->jump(target[0]));
      }else if(eat("break")||eat("continue")){
        int[] target=code.get(at-1).equals("break")?stop:again;
        if(target==null)throw bad("Missing enclosing loop or switch");
        need(";");emit(()->jump(target[0]));
      }else if(eat("if")){
        need("(");Expr condition=sequence();need(")");
        int[] no={0},end={0};
        emit(()->truth(condition.eval())?null:jump(no[0]));
        read();
        if(eat("else")){
          emit(()->jump(end[0]));no[0]=tape.size();read();end[0]=tape.size();
        }else no[0]=tape.size();
      }else if(eat("switch")){
        need("(");Expr selector=sequence();need(")");
        var outerCases=cases;int[] outerDefault=otherwise,outerStop=stop;
        Map<Integer,Integer> table=cases=new HashMap<>();
        int[] fallback=otherwise=new int[]{-1};
        stop=new int[1];
        emit(()->jump(table.getOrDefault(val(selector.eval()),fallback[0])));
        read();
        if(fallback[0]<0)fallback[0]=tape.size();
        stop[0]=tape.size();cases=outerCases;otherwise=outerDefault;stop=outerStop;
      }else if(Set.of("while","for","do").contains(peek())){
        String kind=pop();
        int[] prevStop=stop,prevAgain=again,end=stop=new int[1],step=again=new int[1];
        if(kind.equals("do")){
          int begin=tape.size();read();step[0]=tape.size();
          need("while");need("(");Expr test=sequence();need(")");need(";");
          emit(()->truth(test.eval())?jump(begin):null);
        }else{
          boolean loop=kind.equals("for");
          need("(");
          if(loop&&!eat(";")){Expr first=sequence();need(";");emit(()->{first.eval();return null;});}
          int begin=tape.size();
          Expr test=loop&&peek().equals(";")?()->word(1):sequence();
          emit(()->truth(test.eval())?null:jump(end[0]));
          if(loop)need(";");
          Expr last=loop&&!peek().equals(")")?sequence():null;
          need(")");read();step[0]=tape.size();
          emit(()->{if(last!=null)last.eval();return jump(begin);});
        }
        end[0]=tape.size();stop=prevStop;again=prevAgain;
      }else if(eat("extern")){
        readDeclarators(type(),false,true,true);
      }else if(typed()||peek().equals("static")||peek().equals("return")||peek().equals(";"))emit(statement());
      else{Expr effect=sequence();need(";");emit(()->{effect.eval();return null;});}
    }

    /** Execute with a private program counter and release every abandoned block. */
    Value execute(){
      List<Integer> active=List.of();
      int base=frames.size();
      Cursor outer=cursor;cursor=new Cursor();
      try{
        for(int pc=0;pc<tape.size();){
          tick();
          Step step=tape.get(pc++);
          int same=0;
          while(same<active.size()&&same<step.path.size()&&active.get(same).equals(step.path.get(same)))same++;
          while(frames.size()>base+same)frames.pop().storage.forEach(heap::discard);
          for(int i=same;i<step.path.size();i++)frames.push(new Scope());
          active=step.path;
          cursor.pc=pc-1;
          Value r;
          try{r=step.statement.run();}catch(Transfer t){pc=resume(t);continue;}
          if(r!=null){if(r.t!=BRANCH)return r;pc=r.v;}
        }
        return null;
      }finally{leave(outer);while(frames.size()>base)frames.pop().storage.forEach(heap::discard);}
    }
  }

  /** Select the branch tape only where nonlocal control transfers are needed. */
  private Stmt functionBody(){
    int braces=0;
    for(int i=at;i<code.size();i++){
      String token=code.get(i);
      if(token.equals("{"))braces++;
      if(token.equals("}")&&--braces==0)break;
      if(Set.of("goto","switch","do","break","continue").contains(token)||
          (i+1<code.size()&&code.get(i+1).equals(":")&&token.matches("[a-zA-Z_]\\w*"))){
        Flow flow=new Flow();flow.read();
        flow.labels.forEach((name,pos)->{if(pos[0]<0)throw bad("Unknown label "+name);});
        return flow::execute;
      }
    }
    return statement();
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
    if(real(a.t)||real(b.t))return arithmetic(a,op,b);
    int x = val(a), y = val(b);
    if(unsignedWord(a.t)||unsignedWord(b.t)){
      int cmp=Integer.compareUnsigned(x,y);
      return switch(op){
        case "/" -> new Value(UINT,Integer.divideUnsigned(x,y));
        case "%" -> new Value(UINT,Integer.remainderUnsigned(x,y));
        case ">>" -> unsignedWord(a.t)?new Value(UINT,x>>>y):word(x>>y);
        case "<" -> word(cmp<0?1:0);
        case ">" -> word(cmp>0?1:0);
        case "<=" -> word(cmp<=0?1:0);
        case ">=" -> word(cmp>=0?1:0);
        default -> {Value r=binary(unsignedWord(a.t)?word(x):a,op,unsignedWord(b.t)?word(y):b);
                    yield r.t.base==null&&!op.endsWith("=")?new Value(UINT,r.v):r;}
      };
    }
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
        Expr yes = sequence();
        need(":");
        Expr no = expr(2);
        result = () -> (truth(left.eval()) ? yes : no).eval();
        continue;
      }
      Expr right = expr(prec == 1 ? 1 : prec + 1);
      result =
          () -> {
            tick();
            Value a = left.eval();
            if (op.equals("&&")) return word(truth(a) && truth(right.eval()) ? 1 : 0);
            if (op.equals("||")) return word(truth(a) || truth(right.eval()) ? 1 : 0);
            Value b = right.eval();
            if (op.equals("=")) return assign(a, b);
            if (OPS.get(1).contains(" "+op+" ")) return assign(a,binary(a,op.substring(0,op.length()-1),b));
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
          case "*" -> a.t==CALLBACK||callbackSignatures.containsKey(a.t)?a:deref(a);
          case "&" -> a.t==CALLBACK?a:new Value(a.t.pointer(), a.p);
          case "-" -> real(a.t)?floating(a.t,decimal(a).negate()):new Value(unsignedWord(a.t)?UINT:INT,-val(a));
          case "+" -> snapshot(a);
          case "!" -> word(truth(a)?0:1);
          case "~" -> new Value(unsignedWord(a.t)?UINT:INT,~val(a));
          default -> assign(a,binary(a,op.substring(0,1),word(1)));
        };
      };
    }
    if (eat("(")) {
      if (typed()) {
        Type t = stars(type());
        need(")");
        Expr a = unary();
        return () -> convert(t,a.eval());
      }
      e = sequence();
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
    } else if (Character.isDigit(peek().charAt(0))||peek().startsWith(".")) {
      String literal=pop();
      Value fixed;
      if(!literal.matches("0[xX].*")&&literal.matches(".*[.eE].*"))
        fixed=floating(literal.matches(".*[fF]")?FLOAT:DOUBLE,new BigDecimal(literal.replaceFirst("[fFlL]$","")));
      else{
        long n=Long.decode(literal.replaceFirst("[uUlL]+$", ""));
        if(n>4294967295L)throw bad("Integer literal overflow");
        fixed=new Value(n>Integer.MAX_VALUE||literal.matches(".*[uU].*")?UINT:INT,(int)n);
      }
      e=()->fixed;
    } else {
      String id = name();
      if (eat("(")) {
        if(id.equals("__vaarg")){
          Expr list=expr(1);need(",");Type item=stars(type());need(")");
          e=()->nextArgument(list.eval(),item);
        }else{calls.add(id);e=invocation(id,null);}
      } else {
        references.add(id);
        e=()->constants.containsKey(id)?word(constants.get(id)):lookup(id);
      }
    }
    while (true) {
      Expr prev = e;
      if(eat("("))e=invocation(null,prev);
      else if (eat("[")) {
        Expr index = sequence();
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
              Value a = prev.eval(), old = snapshot(a);
              assign(a,binary(a,op,word(1)));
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
  private Value call(String id, int[] a) {return invoke(id,a,null);}

  /** Preserve real values across user and formatted I/O calls. */
  private Value invoke(String id,int[] a,Value[] values) {
    tick();
    Function fn = functions.get(id);
    if (fn != null) {
      boolean var=variadicPrototypes.contains(id);
      if(depth>=64||a.length<fn.params.size()||(!var&&a.length!=fn.params.size()))throw bad("Call depth or arity "+id);
      depth++;
      Arguments previous=variableArgs;
      variableArgs=var?new Arguments(values,fn.params.size()):null;
      var caller = frames;
      frames = new ArrayDeque<>();
      frames.push(new Scope());
      try {
        int i = 0;
        for(var arg:fn.params.entrySet()){
          assign(bind(arg.getKey(),arg.getValue(),0),values==null?word(a[i]):values[i]);i++;
        }
        Value v = fn.body.run();
        return convert(fn.result,v==null?word(0):v);
      } finally {
        frames.pop().storage.forEach(heap::discard);
        frames = caller;
        if(variableArgs!=null)positions.values().removeIf(q->q.args==variableArgs);
        variableArgs=previous;
        depth--;
      }
    }
    int x = a.length > 0 ? a[0] : 0, y = a.length > 1 ? a[1] : 0, z = a.length > 2 ? a[2] : 0;
    switch (id) {
      case "isalpha":case "isalnum":case "isdigit":case "isupper":case "islower":
      case "isspace":case "iscntrl":case "isgraph":case "isprint":case "ispunct":
      case "isxdigit":case "toupper":case "tolower":{
        boolean up=x>='A'&&x<='Z',low=x>='a'&&x<='z',digit=x>='0'&&x<='9';
        if(id.equals("toupper"))return word(low?x-32:x);
        if(id.equals("tolower"))return word(up?x+32:x);
        return word((switch(id){
          case "isalpha"->up||low;case "isdigit"->digit;case "isalnum"->up||low||digit;
          case "isupper"->up;case "islower"->low;case "isspace"->x==32||x>=9&&x<=13;
          case "iscntrl"->x>=0&&x<32||x==127;case "isgraph"->x>32&&x<127;
          case "isprint"->x>=32&&x<127;case "ispunct"->x>32&&x<127&&!up&&!low&&!digit;
          default->digit||up&&x<='F'||low&&x<='f';
        })?1:0);
      }
      case "abort": throw bad("C abort");
      case "__vastart":{
        if(variableArgs==null||a.length!=0)throw bad("va_start outside variadic function");
        positions.put(++serial,new Position(variableArgs,variableArgs.first));
        return word(serial);
      }
      case "__savejmp":{
        if(cursor==null||a.length!=1||x==0)throw bad("Invalid setjmp");
        if(cursor.resume!=0&&heap.get(x,4)==cursor.resume){
          cursor.resume=0;
          return word(cursor.result);
        }
        Scope frame=frames.peek();
        saved.put(++serial,new Point(cursor,cursor.pc,frame,Set.copyOf(frame.vars.keySet()),frame.storage.size()));
        cursor.tickets.add(serial);
        heap.put(x,4,serial);
        return word(0);
      }
      case "__throwjmp":{
        if(a.length!=2||x==0)throw bad("Invalid longjmp");
        int ticket=heap.get(x,4);
        if(!saved.containsKey(ticket))throw bad("Expired jmp_buf");
        throw new Transfer(ticket,y);
      }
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
        Integer[] pliValues = new Integer[z];
        for(int i=0;i<z;i++)pliValues[i]=heap.get(y+4*i,4);
        int result=esa390.pli.Foreign.run(device, tasks::cancelled, "PLI",
             heap.string(x).toUpperCase(java.util.Locale.ROOT), pliValues, 1048576);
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
      case "vsmrun": return word(esa390.dasd.Keyed.current().run(heap.string(x)));
      case "vsmbinds": case "vsmbindi":
        esa390.dasd.Keyed.current().bind(heap.string(x),id.equals("vsmbinds")?heap.string(y):Integer.toString(y));
        return word(0);
      case "vsmtext": {
        String v=esa390.dasd.Keyed.current().get(heap.string(x));
        if(v.length()>=z)return word(16);
        heap.string(y,v);return word(0);
      }
      case "sqlrun": return word(esa390.sql.Sql.current().run(heap.string(x)));
      case "sqlbindi": case "sqlbinds":
        esa390.sql.Sql.current().bind(heap.string(x),id.equals("sqlbinds")?heap.string(y):Integer.toString(y));
        return word(0);
      case "sqlint": return word(Integer.parseInt(esa390.sql.Sql.current().get(heap.string(x))));
      case "sqltext": {
        String v=esa390.sql.Sql.current().get(heap.string(x));
        if(v.length()>=z)return word(-302);
        heap.string(y,v);return word(0);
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
      case "webreq": case "lstget": {
        if (taskId != 0 || a.length != 3 || z <= 0) return word(16);
        String value = id.equals("webreq") ? WebRequest.call(heap.string(x)) : device.invoke("lstget", "LIST", heap.string(x))[0];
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
      case "memchr":
      case "memccpy": {
        boolean copy=id.equals("memccpy");
        int source=copy?y:x, target=(copy?z:y)&255, limit=copy?a[3]:z;
        for(int i=0;Integer.compareUnsigned(i,limit)<0;i++) {
          int v=heap.get(source+i,1);
          if(copy) heap.put(x+i,1,v);
          if(v==target) return new Value(CHAR.pointer(),x+i+(copy?1:0));
        }
        return new Value(CHAR.pointer(),0);
      }
      case "bzero":
        if(y!=0) {byte[] bytes=heap.read(x,y); Arrays.fill(bytes,(byte)0); heap.write(x,bytes);}
        return word(0);
      case "bcopy":
        if(z!=0) heap.write(y,heap.read(x,z));
        return word(0);
      case "bcmp": return word(z==0?0:Arrays.compareUnsigned(heap.read(x,z),heap.read(y,z)));
      case "ffs": return word(x==0?0:Integer.numberOfTrailingZeros(x)+1);
      case "isascii": return word(x>=0 && x<128?1:0);
      case "toascii": return word(x&127);
      case "isblank": return word(x==9 || x==32?1:0);
      case "strnlen": return word(boundedLength(x,y));
      case "strdup":
      case "strndup": {
        int n=boundedLength(x,id.equals("strdup")?-1:y);
        int p=heap.allocate(n+1,high,true);
        if(p!=0) {
          if(n>0) heap.write(p,heap.read(x,n));
          heap.put(p+n,1,0);
        }
        return new Value(CHAR.pointer(),p);
      }
      case "stpcpy":
      case "strncat": {
        boolean cat=id.equals("strncat");
        int start=cat?x+boundedLength(x,-1):x,n=boundedLength(y,cat?z:-1);
        if(n>0) heap.write(start,heap.read(y,n));
        heap.put(start+n,1,0);
        return new Value(CHAR.pointer(),cat?x:start+n);
      }
      case "strchr": case "strrchr": case "index": case "rindex": {
        String text=heap.string(x);
        int ch=y&255;
        String token=new String(new byte[]{(byte)ch},esa390.CodePage.cText());
        int i=ch==0?text.length():(id.equals("index")||id.equals("strchr")?text.indexOf(token):text.lastIndexOf(token));
        return new Value(CHAR.pointer(),i<0?0:x+i);
      }
      case "strstr": {
        int i=heap.string(x).indexOf(heap.string(y));
        return new Value(CHAR.pointer(),i<0?0:x+i);
      }
      case "strspn": case "strcspn": case "strpbrk": {
        String text=heap.string(x), set=heap.string(y);
        int i=0;
        while(i<text.length() && (set.indexOf(text.charAt(i))>=0)==id.equals("strspn")) i++;
        return id.equals("strpbrk")?new Value(CHAR.pointer(),i==text.length()?0:x+i):word(i);
      }
      case "strtok": case "strtok_r": {
        boolean reentrant=id.equals("strtok_r");
        int p=x!=0?x:(reentrant?heap.get(z,4):nextToken);
        if(p==0) return new Value(CHAR.pointer(),0);
        String text=heap.string(p), delimiters=heap.string(y);
        int i=0;
        while(i<text.length() && delimiters.indexOf(text.charAt(i))>=0) i++;
        int start=i;
        while(i<text.length() && delimiters.indexOf(text.charAt(i))<0) i++;
        int next=0;
        if(i<text.length()) {heap.put(p+i,1,0); next=p+i+1;}
        if(reentrant) heap.put(z,4,next); else nextToken=next;
        return new Value(CHAR.pointer(),start==text.length()?0:p+start);
      }
      case "strcmp": case "strncmp": case "strcasecmp": case "strncasecmp":
        return word(compareBytes(x,y,id.startsWith("strn")?z:-1,id.contains("case")));
      case "strtol": case "strtoul": return parseLong32(x,y,z,id.equals("strtoul"));
      case "atoi": case "atol": return parseLong32(x,0,10,false);
      case "labs":
      case "abs":
        return word(Math.abs(x));
      case "exit":
        throw new Exit(x);
      default:
        BigDecimal[] decimals=new BigDecimal[a.length];
        if(values!=null)for(int i=0;i<a.length;i++)if(real(values[i].t))decimals[i]=decimal(values[i]);
        return word(streams.call(id,a,taskId!=0,decimals));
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
    nextToken = 0;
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
