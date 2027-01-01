// PLI.md documents the supported language and runtime contract.
package esa390.pli;

import static esa390.pli.Arithmetic.*;

import esa390.CodePage;
import esa390.c.Streams;
import esa390.c.TcpConnection;
import esa390.dasd.Vsam;
import java.io.*;
import java.math.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.*;

/**
 * Recursive descent PL/I front end. Expressions and statements compile into closures. Each
 * activation gets its own locals and shares the enclosing main.
 */
public final class Pli {
  /** Expression evaluated against a procedure activation. */
  private interface Expr {
    /**
     * Evaluate once.
     *
     * @param f current activation
     * @return computed value
     */
    Object eval(Frame f);
  }

  /** Compiled statement. */
  private interface Op {
    /**
     * Execute in the caller frame.
     *
     * @param f current activation
     */
    void run(Frame f);
  }

  /**
   * Procedure parameter names, local categories and executable body.
   *
   * @param args formal parameter names
   * @param types local type categories
   * @param body statements to execute /**
   * @param scope lexical declarations
   * @param result declared return type
   * @param options procedure flags
   */
  private record Proc(
      List<String> args,
      Map<String, String> types,
      Op body,
      Scope scope,
      Spec result,
      Set<String> options) {}

  /** Metadata shared by all entry points into one procedure. */
  private static final class Scope {
    /** Lexically enclosing scope. */
    final Scope outer;

    /** Names requiring a subscript. */
    final Set<String> arrays = new HashSet<>();

    /**
     * Look for an array declaration in enclosing scopes.
     *
     * @param name entry or variable name
     * @return true if the visible declaration is an array
     */
    boolean array(String name) {
      return arrays.contains(name)
          || !declared.containsKey(name) && outer != null && outer.array(name);
    }

    /** Scalar declarations with precision and length. */
    final Map<String, Spec> declared = new HashMap<>();

    /** Passing convention by formal parameter. */
    final Map<String, String> passing = new HashMap<>();

    /** Local function prototypes. */
    final Map<String, Prototype> entries = new HashMap<>();

    /** Explicit procedure options. */
    final Set<String> options = new HashSet<>();

    /** Storage category by local name. */
    final Map<String, String> types = new HashMap<>();

    /**
     * Create a lexical scope.
     *
     * @param parent enclosing scope
     */
    Scope(Scope parent) {
      outer = parent;
    }

    /**
     * Resolve a scalar declaration.
     *
     * @param name entry or variable name
     * @return a scalar declaration
     */
    Spec lookup(String name) {
      Spec t = declared.get(name);
      return t != null || outer == null ? t : outer.lookup(name);
    }

    /**
     * Find a visible ENTRY declaration.
     *
     * @param name entry or variable name
     * @return a visible ENTRY declaration
     */
    Prototype prototype(String name) {
      Prototype p = entries.get(name);
      return p != null || outer == null ? p : outer.prototype(name);
    }
  }

  /** Current parser scope. */
  private Scope scope;

  /**
   * A PL/I ENTRY declaration can describe a linked entry or a callback.
   *
   * @param args ordered arguments
   * @param result declared return type
   * @param language target language
   */
  private record Prototype(List<Spec> args, Spec result, String language) {}

  /**
   * Procedure value passed as an ENTRY argument.
   *
   * @param name entry or variable name
   */
  private record Target(String name) {}

  /**
   * Reference to a writable caller variable.
   *
   * @param frame caller activation
   * @param path qualified variable name
   */
  private record Alias(Frame frame, String path) {}

  /**
   * Exact type or a pattern. Omitted numeric precision and CHAR(*) accept any size.
   *
   * @param kind type family
   * @param format numeric or editing descriptor
   * @param size declared width
   * @param varying variable length flag
   * @param wildcard unspecified attribute flag
   */
  private record Spec(String kind, Object format, int size, boolean varying, boolean wildcard) {
    /**
     * Apply the receiving declaration to a value.
     *
     * @param value incoming value
     * @param f current activation
     * @return converted value
     */
    Object coerce(Object value, Frame f) {
      if (format instanceof Adjustable adj) return adj.resolve(f).store(value);
      if (format instanceof Format type)
        return type.store(value instanceof Boolean b ? (b ? 1 : 0) : value);
      if (format instanceof Picture picture) return picture.edit(value);
      if (kind.equals("C")) {
        check(!(value instanceof Cell) && value != null, "invalid character return");
        String text = str(value);
        return size > 0 && text.length() > size ? text.substring(0, size) : text;
      }
      if (kind.equals("P"))
        check(value == null || value instanceof Cell, "pointer return expected");
      if (kind.equals("E")) check(value instanceof Target, "ENTRY expected");
      return value;
    }

    /**
     * Rank a pattern against one argument.
     *
     * @param actual actual type information
     * @return specificity score or -1 for a mismatch
     */
    int match(Spec actual) {
      if (kind.equals("*")) return 0;
      if (!kind.equals(actual.kind)) return -1;
      if (format instanceof Format t) {
        if (!(actual.format instanceof Format a)) return -1;
        if (t.floating() != a.floating()
            || t.binary() != a.binary()
            || t.hex() != a.hex()
            || t.unsigned() != a.unsigned()
            || t.varying() != a.varying()) return -1;
        return wildcard ? 1 : t.equals(a) ? 3 : -1;
      }
      if (format instanceof Picture p)
        return actual.format instanceof Picture q && p.mask.equals(q.mask) ? 3 : -1;
      if (kind.equals("C")) {
        if (actual.format instanceof Picture) return -1;
        if (size == 0) return varying ? (actual.varying ? 2 : -1) : 1;
        if (actual.size != size || varying != actual.varying) return -1;
      }
      return 3;
    }
  }

  /** Preserve an lvalue through argument parsing so BYADDR aliases the actual variable. */
  private final class Variable implements Expr {
    /** Assignable variable or qualified field. */
    final String path;

    /**
     * Remember a writable expression.
     *
     * @param path qualified variable name
     */
    Variable(String path) {
      this.path = path;
    }

    public Object eval(Frame f) {
      if (procs.containsKey(path) && !f.contains(path)) return new Target(path);
      return f.get(path);
    }
  }

  /** Deferred compile-time type information for forward declarations. */
  private final Map<Expr, java.util.function.Supplier<Spec>> signatures = new IdentityHashMap<>();

  /** Deferred validation for forward references. */
  private final List<Runnable> checks = new ArrayList<>();

  /** Static dispatch decisions keyed by call site identity. */
  private final Map<List<Expr>, String> bindings = new IdentityHashMap<>();

  /** Enclosing declaration scope by entry name. */
  private final Map<String, Scope> owners = new HashMap<>();

  /**
   * Infer a fallback scalar type for a computed value.
   *
   * @param v computed value
   * @return a fallback scalar type for a computed value
   */
  private static Spec valueType(Object v) {
    if (v instanceof Scalar a) return new Spec("N", a.type, a.type.bytes(), false, false);
    if (v instanceof Number) {
      BigDecimal x = decimal(v);
      boolean integral =
          x.scale() <= 0 && x.abs().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0;
      Format t =
          integral
              ? new Format(false, true, 31, 0, false, false)
              : new Format(
                  false,
                  false,
                  Math.min(31, Math.max(x.precision(), x.scale())),
                  Math.max(-31, Math.min(31, x.scale())),
                  false,
                  false);
      return new Spec("N", t, t.bytes(), false, false);
    }
    if (v instanceof String text) return new Spec("C", null, text.length(), false, false);
    return new Spec(
        v instanceof Target ? "E" : v instanceof Map ? "R" : "P", null, 0, false, false);
  }

  /**
   * Infer the declared type when known at translation time.
   *
   * @param e expression to inspect
   * @return the declared type when known at translation time
   */
  private Spec known(Expr e) {
    var t = signatures.get(e);
    return t == null ? null : t.get();
  }

  /**
   * Recover type attributes from the parsed declaration.
   *
   * @param start first position
   * @param k storage category
   * @param pattern whether to allow wildcards
   * @return type attributes from the parsed declaration
   */
  private Spec descriptor(int start, String k, boolean pattern) {
    List<String> attrs = tokens.subList(start, pos);
    boolean var = attrs.contains("VAR") || attrs.contains("VARYING");
    return new Spec(k, lastFormat, lastSize, var, pattern && !attrs.contains("("));
  }

  /**
   * Read one scalar descriptor.
   *
   * @param pattern whether to allow wildcards
   * @return one scalar descriptor
   */
  private Spec spec(boolean pattern) {
    if (pattern && take("*")) return new Spec("*", null, 0, false, true);
    int start = pos;
    String k = type();
    return descriptor(start, k, pattern);
  }

  /**
   * Parse an ordered list of type patterns.
   *
   * @return an ordered list of type patterns
   */
  private List<Spec> signature() {
    need("(");
    List<Spec> ts = new ArrayList<>();
    if (!take(")")) {
      do {
        ts.add(spec(true));
      } while (take(","));
      need(")");
    }
    return ts;
  }

  /**
   * A more specific branch must be at least as precise at every argument.
   *
   * @param name entry or variable name
   * @param actual actual type information
   * @return selected entry name
   */
  private String choose(String name, List<Spec> actual) {
    List<Branch> hits = new ArrayList<>();
    for (Branch branch : generic.get(name)) {
      if (branch.types.size() != actual.size()) continue;
      boolean valid = true;
      for (int i = 0; i < actual.size(); i++)
        if (branch.types.get(i).match(actual.get(i)) < 0) valid = false;
      if (valid) hits.add(branch);
    }
    List<Branch> best = new ArrayList<>();
    outer:
    for (Branch b : hits) {
      for (Branch other : hits) {
        boolean better = false, worse = false;
        for (int i = 0; i < actual.size(); i++) {
          int d = other.types.get(i).match(actual.get(i)) - b.types.get(i).match(actual.get(i));
          better |= d > 0;
          worse |= d < 0;
        }
        if (better && !worse) continue outer;
      }
      best.add(b);
    }
    check(!best.isEmpty(), "no matching GENERIC " + name + " " + actual);
    check(best.size() == 1, "ambiguous GENERIC " + name + " " + actual);
    return best.get(0).target;
  }

  /**
   * One GENERIC dispatch candidate.
   *
   * @param target selected procedure name
   * @param types expected parameter categories
   */
  private record Branch(String target, List<Spec> types) {}

  /** Internal signal for returning from a procedure. */
  private static class Done extends RuntimeException {
    /** Result carried back to the caller. */
    final Object value;

    /**
     * Unwind this procedure without constructing a stack trace.
     *
     * @param v initial or assigned value
     */
    Done(Object v) {
      super(null, null, false, false);
      value = v;
    }
  }

  /** Procedures indexed by normalized name. */
  private final Map<String, Proc> procs = new HashMap<>();

  /** Overload alternatives grouped by generic name. */
  private final Map<String, List<Branch>> generic = new HashMap<>();

  /** Input tokens with quoted literals preserved. */
  private final List<String> tokens = new ArrayList<>();

  /** Index of the next unread token. */
  private int pos;

  /** Arity information for calls including forward references. */
  private final Set<String> imported = new HashSet<>();

  // Validate after parsing so that forward calls to internal procedures work.
  /**
   * Check each call against all known declarations.
   *
   * @param name normalized identifier
   * @param n argument count
   */
  private void validateCall(String name, int n) {
    if (procs.containsKey(name)) {
      check(procs.get(name).args.size() == n, "argument count for " + name);
      return;
    }
    if (generic.containsKey(name)) {
      check(
          generic.get(name).stream().anyMatch(b -> b.types.size() == n), "GENERIC argument count");
      return;
    }
    boolean valid =
        switch (name) {
          case "RXREGISTER" -> n == 4 || n == 5;
          case "CICSSYNC", "VSMRUN", "VSMGET", "SQLRUN", "SQLGET", "WEBREQ", "LSTOPEN", "LSTGET", "RXSET", "RXENV", "PANEL",
                  "PANELVALUE",
                  "PANELNAME",
                  "PANELGET",
                  "PACKEDHEX",
                  "STORAGE",
                  "PRECISION",
                  "SCALE",
                  "PLACES",
                  "FLOAT",
                  "FIXED",
                  "TRUNCATE" ->
              n == 1;
          case "VSMBIND", "SQLBIND", "LSTPUT", "PICTURE", "PIC", "UNPACKED", "ROUND", "PACKED" -> n == 2;
          case "DECIMAL", "DEC", "BIN", "BINARY" -> n >= 1 && n <= 3;
          case "RXWORD", "RXCMD", "RXNAME", "PANELCOUNT", "PANELAID", "PANELRC", "HEAPUSED", "HEAPFREE", "NULL", "PI" -> n == 0;
          case "SUBSTR", "INDEX" -> n == 2 || n == 3;
          case "TRANSLATE" -> n == 1 || n == 3;
          case "TCPOPEN",
                  "TCPCONNECT",
                  "TCPSEND",
                  "TCPRECV",
                  "MOD",
                  "SEARCH",
                  "VERIFY",
                  "REPEAT",
                  "ATAN2" ->
              n == 2;
          case "MIN", "MAX" -> n > 0;
          case "LENGTH",
                  "TRIM",
                  "LTRIM",
                  "RTRIM",
                  "UPPERCASE",
                  "UPPER",
                  "LOWERCASE",
                  "LOWER",
                  "REVERSE",
                  "CHAR",
                  "ABS",
                  "SQRT",
                  "SIN",
                  "COS",
                  "TAN",
                  "ASIN",
                  "ACOS",
                  "ATAN",
                  "EXP",
                  "LOG",
                  "LOG10",
                  "LOG2",
                  "SINH",
                  "COSH",
                  "TANH",
                  "CEIL",
                  "FLOOR",
                  "TRUNC",
                  "SIGN",
                  "TCPEOF",
                  "TCPSHUTDOWN",
                  "TCPCLOSE",
                  "SIND",
                  "COSD",
                  "TAND" ->
              n == 1;
          default -> false;
        };
    check(valid, "unknown function or argument count " + name + "/" + n);
  }

  /**
   * Record a call for validation after parsing.
   *
   * @param name normalized identifier
   * @param args positional arguments
   */
  private void remember(String name, List<Expr> args) {
    Scope here = scope;
    checks.add(
        () -> {
          Prototype proto = here.prototype(name);
          if (proto != null) {
            check(
                proto.args == null || proto.args.size() == args.size(),
                "argument count for " + name);
            return;
          }
          validateCall(name, args.size());
          Scope owner = owners.get(name);
          if (owner == null && procs.containsKey(name)) owner = procs.get(name).scope.outer;
          if (owner != null) {
            Scope hereScope = here;
            while (hereScope != null && hereScope != owner) hereScope = hereScope.outer;
            check(hereScope == owner, "inaccessible INTERNAL " + name);
          }
          if (generic.containsKey(name)) {
            List<Spec> types = args.stream().map(this::known).toList();
            if (types.stream().noneMatch(Objects::isNull)) bindings.put(args, choose(name, types));
          }
        });
  }

  /** Entry procedure name. */
  private final String main;

  /** Anchored lexical alternatives used at each source offset. */
  private static final Pattern TOKEN =
      Pattern.compile(
          "(?s)\\s+|/\\*.*?\\*/|'(?:''|[^'])*'|[a-zA-Z_$#@][a-zA-Z0-9_$#@]*|(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(?:[EeDd][+-]?[0-9]+)?|\\|\\||->|<=|>=|[¬^~]=|\\*\\*|[-+*/=<>(),;:.&|^~¬]");

  /**
   * Enforce a language or runtime invariant.
   *
   * @param ok required condition
   * @param msg diagnostic on failure
   */
  private static void check(boolean ok, String msg) {
    if (!ok) throw new IllegalArgumentException("PL/I " + msg);
  }

  /**
   * Parse one compilation unit without touching any guest devices.
   *
   * @param source PL/I compilation unit
   */
  public Pli(String source) {
    this(source, false);
  }

  /**
   * Allow unresolved declared externals only in relocatable compilation units.
   *
   * @param source PL/I source text
   * @param objectOnly allow unresolved external declarations
   */
  public Pli(String source, boolean objectOnly) {
    source=esa390.sql.Embedded.translate(source,"PLI");
    check(source.length() <= 65536, "source too long");
    Matcher m = TOKEN.matcher(source);
    for (int i = 0; i < source.length(); ) {
      m.region(i, source.length());
      check(m.lookingAt(), "invalid character at " + i);
      String t = m.group();
      if (!t.isBlank() && !t.startsWith("/*"))
        tokens.add(t.startsWith("'") ? t : t.toUpperCase(Locale.ROOT));
      i = m.end();
    }
    main = id();
    need(":");
    procedure(main);
    while (pos < tokens.size()) {
      String external = id();
      need(":");
      procedure(external);
    }
    for (var pair : procs.entrySet()) {
      Proc p = pair.getValue();
      for (var entry : p.scope.entries.entrySet()) {
        String n = entry.getKey();
        Prototype proto = entry.getValue();
        if (p.args.contains(n) || proto.language != null) continue;
        Proc other = procs.get(n);
        if (objectOnly && other == null) continue;
        check(other != null && other.scope.outer == null, "unresolved EXTERNAL " + n);
        if (proto.args != null) {
          check(proto.args.size() == other.args.size(), "external arity " + n);
          for (int i = 0; i < proto.args.size(); i++) {
            Spec formal = other.scope.declared.get(other.args.get(i));
            check(
                formal != null && proto.args.get(i).match(formal) >= 0, "external parameter " + n);
          }
        }
        check(
            proto.result == null || other.result != null && proto.result.match(other.result) >= 0,
            "external return " + n);
      }
    }
    for (var branches : generic.values())
      for (var b : branches)
        check(
            (procs.containsKey(b.target) && procs.get(b.target).args.size() == b.types.size())
                || imported.contains(b.target) && (objectOnly || !procs.containsKey(b.target)),
            "bad generic entry " + b.target);
    checks.forEach(Runnable::run);
  }

  /**
   * Inspect the next token without consuming it.
   *
   * @return token or end marker
   */
  private String peek() {
    return pos < tokens.size() ? tokens.get(pos) : "<EOF>";
  }

  /**
   * Advance past the current token.
   *
   * @return consumed token
   */
  private String next() {
    check(pos < tokens.size(), "unexpected end");
    return tokens.get(pos++);
  }

  /**
   * Consume a matching token only.
   *
   * @param t expected token
   * @return whether the token matched
   */
  private boolean take(String t) {
    if (!peek().equals(t)) return false;
    pos++;
    return true;
  }

  /**
   * Require an exact token.
   *
   * @param t expected token
   */
  private void need(String t) {
    check(take(t), "expected " + t + " at token " + pos + ", found " + peek());
  }

  /**
   * Parse a contextual identifier.
   *
   * @return normalized identifier
   */
  private String id() {
    String t = next();
    check(
        Character.isLetter(t.charAt(0)) || "_@$#".contains(t.substring(0, 1)),
        "expected name, found " + t);
    return t;
  }

  /**
   * Parse one identifier enclosed in parentheses.
   *
   * @return identifier without delimiters
   */
  private String parName() {
    need("(");
    String n = id();
    need(")");
    return n;
  }

  /** Type categories for the current procedure. */
  private Map<String, String> types;

  /**
   * Compile a procedure and restore the enclosing type table.
   *
   * @param name normalized identifier
   */
  private void procedure(String name) {
    if (!take("PROC")) need("PROCEDURE");
    Scope parent = scope;
    scope = new Scope(parent);
    types = scope.types;
    List<String> args = parameters();
    Spec result = null;
    while (!take(";")) {
      if (take("OPTIONS")) {
        need("(");
        while (!take(")")) {
          option(name, id());
          take(",");
        }
      } else if (take("RETURNS")) {
        check(result == null, "duplicate RETURNS");
        need("(");
        result = spec(false);
        need(")");
      } else option(name, id());
    }
    check(
        !(scope.options.contains("BYADDR") && scope.options.contains("BYVALUE")),
        "conflicting parameter passing");
    check(
        !(scope.options.contains("INTERNAL") && scope.options.contains("EXTERNAL")),
        "conflicting linkage");
    check(parent == null || !scope.options.contains("EXTERNAL"), "nested EXTERNAL " + name);
    check(parent != null || !scope.options.contains("INTERNAL"), "top level INTERNAL " + name);

    List<Op> body = new ArrayList<>(), declarations = new ArrayList<>();
    int resume = 0;
    while (!take("END")) {
      if (peek().equals("CALL") && pos+2 < tokens.size() && tokens.get(pos+1).equals("RXREADY") && tokens.get(pos+2).equals(";")) {
        pos += 3;
        resume = body.size();
        continue;
      }
      if (pos + 2 < tokens.size()
          && tokens.get(pos + 1).equals(":")
          && tokens.get(pos + 2).equals("ENTRY")) {
        String alias = id();
        need(":");
        need("ENTRY");
        List<String> parameters = parameters();
        Spec ret = result;
        if (take("RETURNS")) {
          need("(");
          ret = spec(false);
          need(")");
        }
        need(";");
        int offset = body.size();
        List<Op> prefix = List.copyOf(declarations);
        register(
            alias,
            parameters,
            ret,
            f -> {
              for (Op op : prefix) op.run(f);
              runOps(f, body, offset);
            });
      } else {
        boolean decl = peek().equals("DCL") || peek().equals("DECLARE");
        Op op = statement();
        body.add(decl ? f -> {
          if (!(f.vm.resumed && f == f.vm.root)) op.run(f);
        } : op);
        if (decl) declarations.add(op);
      }
    }
    take(name);
    need(";");
    final int restart = resume;
    register(name, args, result, f -> runOps(f, body, f.vm.resumed && f == f.vm.root ? restart : 0));
    scope = parent;
    types = parent == null ? null : parent.types;
  }

  /**
   * Install a compiled entry in the procedure table.
   *
   * @param name entry or variable name
   * @param args ordered arguments
   * @param result declared return type
   * @param body compiled statements
   */
  private void register(String name, List<String> args, Spec result, Op body) {
    check(
        !generic.containsKey(name)
            && procs.putIfAbsent(name, new Proc(args, types, body, scope, result, scope.options))
                == null,
        "duplicate procedure " + name);
  }

  /**
   * Validate a procedure option and detect conflicts.
   *
   * @param name entry or variable name
   * @param option option keyword
   */
  private void option(String name, String option) {
    String attr = option.equals("RENT") ? "REENTRANT" : option;
    check(
        Set.of("MAIN", "REENTRANT", "RECURSIVE", "INTERNAL", "EXTERNAL", "BYVALUE", "BYADDR")
            .contains(attr),
        "unsupported option " + option);
    check(
        !attr.equals("MAIN") || name.equals(main) && scope.outer == null,
        "nested or duplicate MAIN");
    scope.options.add(attr);
  }

  /**
   * Read the optional list of formal names.
   *
   * @return the optional list of formal names
   */
  private List<String> parameters() {
    List<String> args = new ArrayList<>();
    if (take("(") && !take(")")) {
      do {
        String a = id();
        check(!args.contains(a), "duplicate formal " + a);
        args.add(a);
        if (peek().equals("BYADDR") || peek().equals("BYVALUE")) scope.passing.put(a, next());
      } while (take(","));
      need(")");
    }
    return args;
  }

  /**
   * Run a statement sequence with condition handling.
   *
   * @param f current activation
   * @param body compiled statements
   * @param start first position
   */
  private static void runOps(Frame f, List<Op> body, int start) {
    for (int i = start; i < body.size(); i++) {
      f.vm.tick();
      try {
        body.get(i).run(f);
      } catch (ArithmeticException ex) {
        String cond = String.valueOf(ex.getMessage()).toLowerCase(Locale.ROOT);
        String kind =
            cond.contains("zero")
                ? "ZERODIVIDE"
                : cond.contains("underflow")
                    ? "UNDERFLOW"
                    : cond.contains("overflow") ? "OVERFLOW" : "ERROR";
        Op handler = f.handlers.getOrDefault(kind, f.handlers.get("ERROR"));
        if (handler == null || f.handling) throw ex;
        f.handling = true;
        try {
          handler.run(f);
        } finally {
          f.handling = false;
        }
      }
    }
  }

  /**
   * Compile statements through END and check optional end labels.
   *
   * @param label optional block label
   * @return compiled block
   */
  private Op block(String label) {
    List<Op> body = new ArrayList<>();
    while (!take("END")) body.add(statement());
    if (label != null) take(label);
    need(";");
    return f -> runOps(f, body, 0);
  }

  /**
   * Read the broad overload category. A numeric precision is not a storage size.
   *
   * @return overload category
   */
  private String type() {
    lastFormat = null;
    lastSize = 0;
    if (take("ENTRY")) return "E";
    if (take("PICTURE") || take("PIC")) {
      String quoted = next();
      check(quoted.startsWith("'"), "quoted picture required");
      Picture pic = new Picture(quoted.substring(1, quoted.length() - 1));
      lastFormat = pic;
      lastSize = pic.width;
      return pic.character ? "C" : "N";
    }
    if (take("CHAR") || take("CHARACTER")) {
      lastSize = 1;
      if (take("(")) {
        lastSize = take("*") ? 0 : Integer.parseInt(next());
        need(")");
      }
      check(lastSize <= 65536, "character length");
      if (!take("VAR")) take("VARYING");
      return "C";
    }
    if (take("PTR") || take("POINTER")) {
      lastSize = 4;
      return "P";
    }
    boolean hex = false;
    String precisionName = null, scaleName = null;
    boolean floating = false, binary = false, unsigned = false, vary = false, seen = false;
    int digits = 0, scale = 0;
    while (true) {
      if (take("FLOAT")) floating = true;
      else if (take("HEX") || take("HEXADECIMAL")) {
        floating = true;
        hex = true;
      } else if (take("BIN") || take("BINARY")) binary = true;
      else if (take("UNSIGNED")) unsigned = true;
      else if (take("VARYING") || take("VAR")) vary = true;
      else if (take("FIXED")
          || take("DEC")
          || take("DECIMAL")
          || take("REAL")
          || take("PACKED")
          || take("SIGNED")) {
      } else break;
      seen = true;
      if (take("(")) {
        if (Character.isDigit(peek().charAt(0))) {
          digits = Integer.parseInt(next());
          check(digits > 0, "zero precision");
        } else precisionName = id();
        if (take(",")) {
          if (Character.isLetter(peek().charAt(0))) scaleName = id();
          else scale = (take("-") ? -1 : 1) * Integer.parseInt(next());
        }
        need(")");
      }
    }
    check(seen, "type expected at " + peek());
    if (hex) {
      check(
          !binary && precisionName == null && scaleName == null && scale == 0 && !vary,
          "invalid HEX format");
      Format h = new Format(true, false, digits == 0 ? 14 : digits, 0, false, false, true);
      lastFormat = h;
      lastSize = h.bytes();
      return "N";
    }
    Format fmt =
        new Format(
            floating,
            binary,
            digits == 0 ? (binary ? (floating ? 53 : 31) : (floating ? 16 : 15)) : digits,
            scale,
            vary,
            unsigned);
    lastFormat =
        precisionName == null && scaleName == null
            ? fmt
            : new Adjustable(fmt, precisionName, scaleName);
    lastSize = fmt.bytes();
    return "N";
  }

  /**
   * Resolve adjustable precision on entry to the declaring activation.
   *
   * @param base constant attributes
   * @param precision variable supplying precision
   * @param scale variable supplying scale
   */
  private record Adjustable(Format base, String precision, String scale) {
    /**
     * Evaluate adjustable dimensions for this activation.
     *
     * @param f active declaration frame
     * @return checked descriptor
     */
    Format resolve(Frame f) {
      return new Format(
          base.floating(),
          base.binary(),
          precision == null ? base.digits() : decimal(f.get(precision)).intValueExact(),
          scale == null ? base.scale() : decimal(f.get(scale)).intValueExact(),
          base.varying(),
          base.unsigned());
    }
  }

  /** Descriptor captured by the immediately preceding type parse. */
  private Object lastFormat;

  /** Declared payload size in guest bytes. */
  private int lastSize;

  /**
   * Compile declarations into initialization operations.
   *
   * @return initialization operation
   */
  private Op declaration() {
    boolean record = take("1");
    String name = id();
    if (take("(")) {
      Expr first = expr(0);
      boolean range = take(":");
      Expr high = range ? expr(0) : first;
      Expr low = range ? first : f -> 1;
      need(")");
      Spec element = spec(false);
      need(";");
      check(!record && types.putIfAbsent(name, "A") == null, "duplicate array " + name);
      scope.arrays.add(name);
      scope.declared.put(name, element);
      return f -> {
        int lo = decimal(low.eval(f)).intValueExact(), hi = decimal(high.eval(f)).intValueExact();
        long count = 1L + hi - lo;
        check(
            count > 0 && count <= 65536 && count * Math.max(1, element.size) <= f.vm.limit,
            "array size " + name);
        Object zero = element.kind.equals("C") ? "" : element.kind.equals("P") ? null : 0;
        f.vars.put(name, new VectorData(lo, (int) count, element, element.coerce(zero, f)));
        f.sizes.put(name, (int) count * Math.max(1, element.size));
      };
    }
    if (take("BUILTIN")) {
      need(";");
      return f -> {};
    }
    if (take("ENTRY")) {
      List<Spec> parameters = peek().equals("(") ? signature() : null;
      Spec result = null;
      String lang = null;
      while (!take(";")) {
        if (take("RETURNS")) {
          need("(");
          result = spec(false);
          need(")");
        } else if (take("OPTIONS")) {
          need("(");
          lang = id();
          check(
              Set.of("C", "ASM", "COBOL", "FORTRAN", "PLI").contains(lang),
              "external language " + lang);
          need(")");
          if (lang.equals("PLI")) lang = null;
        } else if (!take("EXTERNAL")) need("INTERNAL");
      }
      check(
          scope.entries.putIfAbsent(name, new Prototype(parameters, result, lang)) == null,
          "duplicate ENTRY " + name);
      imported.add(name);
      scope.declared.put(name, new Spec("E", null, 0, false, false));
      return f -> {};
    }
    if (take("GENERIC")) {
      List<Branch> choices = new ArrayList<>();
      need("(");
      do {
        String entry = id();
        need("WHEN");
        List<Spec> sig = signature();
        for (Branch b : choices) check(!b.types.equals(sig), "duplicate GENERIC signature " + name);
        choices.add(new Branch(entry, sig));
      } while (take(","));
      need(")");
      need(";");
      check(
          !procs.containsKey(name) && generic.putIfAbsent(name, choices) == null,
          "duplicate GENERIC " + name);
      owners.put(name, scope);
      return f -> {};
    }
    if (take("FILE")) {
      String mode = "r";
      while (!take(";")) {
        String a = next();
        switch (a) {
          case "INPUT" -> mode = "r";
          case "OUTPUT" -> mode = "w";
          case "EXTEND" -> mode = "a";
          case "UPDATE" -> mode = "u";
          case "KEYED", "DIRECT", "VSAM" -> {}
          case "RECORD", "STREAM", "SEQUENTIAL", "PRINT", "ENVIRONMENT" -> {
            if (a.equals("ENVIRONMENT")) throw new IllegalArgumentException("Use OPEN TITLE");
          }
          default -> throw new IllegalArgumentException("PL/I file attribute " + a);
        }
      }
      String initial = mode;
      return f -> f.vm.defaults.put(name, initial);
    }
    int typeStart = pos;
    String k = record ? "R" : type();
    scope.declared.put(
        name, record ? new Spec("R", null, 0, false, false) : descriptor(typeStart, k, false));
    if (peek().equals("BYVALUE") || peek().equals("BYADDR")) scope.passing.put(name, next());
    Object fmt = record ? null : lastFormat;
    int size = record ? 0 : lastSize;
    boolean controlled = take("CONTROLLED") || take("CTL");
    boolean stat = take("STATIC");
    take("AUTOMATIC");
    take("AUTO");
    String ptr = take("BASED") ? (peek().equals("(") ? parName() : "@" + name) : null;
    Map<String, Object> formats = new HashMap<>();
    if (fmt != null) formats.put(name, fmt);
    Map<String, Object> fields = new LinkedHashMap<>();
    Map<String, Integer> widths = new LinkedHashMap<>();
    if (record)
      while (take(",")) {
        need("2");
        String key = id();
        int start = pos;
        String fieldType = type();
        scope.declared.put(name + "." + key, descriptor(start, fieldType, false));
        size = Math.addExact(size, lastSize);
        if (lastFormat != null) formats.put(name + "." + key, lastFormat);
        if (lastFormat instanceof Picture) widths.put(key, lastSize);
        check(!fields.containsKey(key), "duplicate field " + key);
        fields.put(key, fieldType.equals("C") ? "" : 0);
        if (fieldType.equals("C") && pos - start == 4 && !tokens.get(start + 2).equals("*"))
          widths.put(key, Integer.parseInt(tokens.get(start + 2)));
      }
    Expr init = (take("INIT") || take("INITIAL")) ? paren() : null;
    need(";");
    int bytes = Math.max(1, size);
    Object staticKey = new Object();
    check(types.putIfAbsent(name, k) == null, "duplicate declaration " + name);
    return f -> {
      if (record) {
        f.layouts.put(name, fields);
        if (widths.size() == fields.size()) f.widths.put(name, widths);
      }
      int actual = bytes;
      for (var entry : formats.entrySet()) {
        Object value = entry.getValue();
        if (value instanceof Adjustable a) {
          Format type = a.resolve(f);
          actual += type.bytes() - a.base.bytes();
          value = type;
        }
        f.formats.put(entry.getKey(), value);
      }
      f.sizes.put(name, actual);
      if (init != null) f.initial.put(name, init);
      if (ptr != null) {
        f.based.put(name, ptr);
        if (ptr.startsWith("@")) f.vars.put(ptr, null);
      } else if (controlled) f.control.put(name, new ArrayDeque<>());
      else if (stat) {
        Cell c =
            f.vm.statics.computeIfAbsent(
                staticKey, key -> f.vm.allocate(f.sizes.get(name), f.newValue(name)));
        f.refs.put(name, c);
        f.vars.put(name, null);
      } else if (!f.vars.containsKey(name)) f.vars.put(name, f.newValue(name));
      else if (fmt != null) f.vars.put(name, f.convert(name, f.vars.get(name)));
    };
  }

  /**
   * Parse optional pointer and field qualifiers.
   *
   * @param name normalized identifier
   * @return qualified path
   */
  private String path(String name) {
    if (take("->")) name += "->" + id();
    if (take(".")) name += "." + id();
    return name;
  }

  /**
   * Compile one statement. The loop body is parsed once, even for negative BY.
   *
   * @return compiled statement
   */
  private Op statement() {
    if (take(";")) return f -> {};
    if (take("LEAVE")) {
      need(";");
      return f -> {
        throw new LoopJump(true);
      };
    }
    if (take("ITERATE")) {
      need(";");
      return f -> {
        throw new LoopJump(false);
      };
    }
    if (take("SELECT")) {
      Expr selector = peek().equals("(") ? paren() : null;
      need(";");
      List<List<Expr>> cases = new ArrayList<>();
      List<Op> acts = new ArrayList<>();
      while (take("WHEN")) {
        cases.add(list());
        acts.add(statement());
      }
      Op otherwise = take("OTHERWISE") ? statement() : null;
      need("END");
      need(";");
      return f -> {
        Object test = selector == null ? null : selector.eval(f);
        for (int i = 0; i < cases.size(); i++)
          for (Expr c : cases.get(i)) {
            Object value = c.eval(f);
            if (selector == null ? truth(value) : truth(binary("=", test, value))) {
              acts.get(i).run(f);
              return;
            }
          }
        check(otherwise != null, "SELECT without matching WHEN");
        otherwise.run(f);
      };
    }
    if (take("DCL") || take("DECLARE")) return declaration();
    if (take("ON")) {
      String condition = id();
      if (Set.of("ERROR", "OVERFLOW", "FIXEDOVERFLOW", "ZERODIVIDE", "UNDERFLOW")
          .contains(condition)) {
        Op action = statement();
        return f ->
            f.handlers.put(condition.equals("FIXEDOVERFLOW") ? "OVERFLOW" : condition, action);
      }
      check(Set.of("ENDFILE", "KEY").contains(condition), "unsupported ON condition");
      String file = parName();
      Op action = statement();
      return f -> f.handlers.put(condition + ":" + file, action);
    }
    if (take("IF")) {
      Expr test = expr(0);
      need("THEN");
      Op yes = statement(), no = take("ELSE") ? statement() : f -> {};
      return f -> {
        if (truth(test.eval(f))) yes.run(f);
        else no.run(f);
      };
    }
    if (take("DO")) {
      if (take(";")) return block(null);
      if (peek().equals("WHILE") || peek().equals("UNTIL")) {
        boolean until = next().equals("UNTIL");
        Expr cond = paren();
        need(";");
        Op body = block(null);
        return f -> {
          while (until || truth(cond.eval(f))) {
            f.vm.tick();
            if (!iteration(body, f) || until && truth(cond.eval(f))) break;
          }
        };
      }
      String n = id();
      need("=");
      Expr start = expr(0);
      need("TO");
      Expr end = expr(0), by = take("BY") ? expr(0) : f -> 1;
      need(";");
      Op body = block(null);
      return f -> {
        BigDecimal a = decimal(start.eval(f)), b = decimal(end.eval(f)), d = decimal(by.eval(f));
        check(d.signum() != 0, "zero BY");
        for (; d.signum() > 0 ? a.compareTo(b) <= 0 : a.compareTo(b) >= 0; a = a.add(d)) {
          f.vm.tick();
          f.set(n, a);
          if (!iteration(body, f)) return;
        }
        f.set(n, a);
      };
    }
    if (take("RETURN") || take("STOP")) {
      Expr e = peek().equals(";") ? null : expr(0);
      need(";");
      return f -> {
        throw new Done(e == null ? VOID : e.eval(f));
      };
    }
    if (take("CALL")) {
      String name = id();
      List<Expr> args = peek().equals("(") ? list() : new ArrayList<>();
      need(";");
      remember(name, args);
      return f -> call(f, name, args);
    }
    if (take("ALLOCATE") || take("ALLOC")) {
      String n = id(), p = take("SET") ? parName() : null;
      need(";");
      return f -> {
        Frame a = f.owner(n);
        check(
            a.control.containsKey(n) || a.based.containsKey(n),
            "ALLOCATE needs BASED or CONTROLLED");
        Cell c = f.vm.allocate(a.sizes.get(n), a.newValue(n));
        if (a.control.containsKey(n)) a.control.get(n).push(c);
        else f.set(p == null ? a.based.get(n) : p, c);
      };
    }
    if (take("FREE")) {
      String n = path(id());
      need(";");
      return f -> {
        String[] parts = n.split("->");
        String key = parts[parts.length - 1];
        Frame a = f.owner(key);
        if (a.control.containsKey(key)) f.vm.release(a.control.get(key).poll());
        else {
          check(a.based.containsKey(key), "FREE needs BASED or CONTROLLED");
          f.vm.release(f.cell(parts.length == 2 ? parts[0] : a.based.get(key)));
        }
      };
    }
    if (take("PUT")) {
      take("SKIP");
      String file = take("FILE") ? parName() : null;
      take("SKIP");
      if (take("EDIT")) {
        List<Expr> values = list();
        List<Picture> pictures = new ArrayList<>();
        need("(");
        do {
          if (!take("P") && !take("PIC")) need("PICTURE");
          boolean wrapped = take("(");
          String literal = next();
          check(literal.startsWith("'"), "picture literal expected");
          pictures.add(new Picture(literal.substring(1, literal.length() - 1)));
          if (wrapped) need(")");
        } while (take(","));
        need(")");
        need(";");
        check(!values.isEmpty() && pictures.size() <= values.size(), "unmatched EDIT format");
        return f -> {
          StringBuilder text = new StringBuilder();
          for (int i = 0; i < values.size(); i++)
            text.append(pictures.get(i % pictures.size()).edit(values.get(i).eval(f)));
          f.vm.write(file, text.toString());
        };
      }
      need("LIST");
      List<Expr> args = list();
      need(";");
      return f -> {
        StringJoiner row = new StringJoiner(" ");
        for (Expr e : args) row.add(str(e.eval(f)));
        f.vm.write(file, row.toString());
      };
    }
    if (take("OPEN")) {
      need("FILE");
      String n = parName();
      String mode = null;
      Expr title = null;
      while (!take(";")) {
        switch (next()) {
          case "TITLE" -> title = paren();
          case "INPUT" -> mode = "r";
          case "OUTPUT" -> mode = "w";
          case "EXTEND" -> mode = "a";
          case "UPDATE" -> mode = "u";
          case "KEYED", "DIRECT", "VSAM" -> {}
          case "SEQUENTIAL", "STREAM", "RECORD" -> {}
          default -> throw new IllegalArgumentException("PL/I OPEN attribute");
        }
      }
      Expr t = title;
      String m = mode;
      return f -> f.vm.open(n, t == null ? "DD:" + n : str(t.eval(f)), m);
    }
    if (take("CLOSE")) {
      need("FILE");
      String n = parName();
      need(";");
      return f -> f.vm.closeFile(n);
    }
    if (Set.of("READ", "WRITE", "REWRITE", "DELETE", "POINT", "REWIND").contains(peek())) {
      String op = next();
      need("FILE");
      String n = parName();
      Expr key = null, data = null;
      String dest = null, keyTo = null;
      while (!take(";")) {
        switch (next()) {
          case "INTO" -> {
            need("(");
            dest = path(id());
            need(")");
          }
          case "KEY", "KEYFROM" -> key = paren();
          case "KEYTO" -> keyTo = parName();
          case "FROM" -> data = paren();
          default -> throw new IllegalArgumentException("PL/I " + op + " operand");
        }
      }
      check(!op.equals("READ") || dest != null, "READ requires INTO");
      check(!op.endsWith("WRITE") || data != null, "WRITE requires FROM");
      Expr k = key, d = data;
      String target = dest, returned = keyTo;
      return f -> {
        File file = f.vm.file(n);
        Object keyValue = k == null ? null : k.eval(f);
        String row = d == null ? null : f.formatRow(d.eval(f));
        if (file.cluster != null) {
          String value;
          try {
            value = file.perform(op, keyValue, row);
          } catch (UncheckedIOException failure) {
            if (failure.getCause() instanceof Vsam.Feedback fb) {
              String condition =
                  switch (fb.code) {
                    case 4 -> "ENDFILE";
                    case 8, 12 -> "KEY";
                    default -> "";
                  };
              Op handler = f.handlers.get(condition + ":" + n);
              if (handler != null) {
                f.vm.tick();
                handler.run(f);
                return;
              }
            }
            throw failure;
          }
          if (target != null) f.readRow(target, value);
          if (returned != null) f.set(returned, file.last);
        } else {
          check(k == null && returned == null, "keyed I/O needs VSAM");
          switch (op) {
            case "READ" -> {
              Op handler = f.handlers.get("ENDFILE:" + n);
              if (file.mode.equals("r") && file.at >= file.rows.length && handler != null) {
                f.vm.tick();
                handler.run(f);
              } else f.readRow(target, file.read());
            }
            case "WRITE" -> f.vm.write(n, row);
            case "REWIND" -> file.at = 0;
            default -> throw new IllegalArgumentException("PL/I operation requires VSAM");
          }
        }
      };
    }
    String n = id();
    if (take(":")) {
      procedure(n);
      return f -> {};
    }
    if (scope.array(n) && peek().equals("(")) {
      Expr subscript = paren();
      need("=");
      Expr value = expr(0);
      need(";");
      return f -> {
        VectorData vec = (VectorData) f.get(n);
        int at = vec.index(subscript.eval(f));
        vec.data[at] = vec.element.coerce(value.eval(f), f);
      };
    }
    String v = path(n);
    need("=");
    Expr e = expr(0);
    need(";");
    return f -> f.set(v, e.eval(f));
  }

  /**
   * Parse an expression in parentheses.
   *
   * @return compiled expression
   */
  private Expr paren() {
    need("(");
    Expr e = expr(0);
    need(")");
    return e;
  }

  /**
   * Parse zero or more arguments enclosed by parentheses.
   *
   * @return arguments in source order
   */
  private List<Expr> list() {
    need("(");
    List<Expr> args = new ArrayList<>();
    if (!take(")")) {
      do {
        args.add(expr(0));
      } while (take(","));
      need(")");
    }
    return args;
  }

  /**
   * Precedence climbing keeps exponentiation right associative.
   *
   * @param min minimum operator precedence
   * @return compiled expression
   */
  private Expr expr(int min) {
    Expr left;
    if (take("+")) left = expr(5);
    else if (take("^") || take("¬") || take("~")) {
      Expr x = expr(5);
      left = f -> truth(x.eval(f)) ? 0 : 1;
    } else if (take("-")) {
      Expr x = expr(5);
      left = f -> calc("-", 0, x.eval(f));
      signatures.put(left, () -> known(x));
    } else if (peek().equals("(")) left = paren();
    else if (peek().startsWith("'")) {
      String s = next();
      String v = s.substring(1, s.length() - 1).replace("''", "'");
      left = f -> v;
      signatures.put(left, () -> valueType(v));
    } else if (Character.isDigit(peek().charAt(0)) || peek().startsWith(".")) {
      String literal = next();
      BigDecimal n = decimal(literal.replace('D', 'E'));
      Spec number =
          literal.contains("E") || literal.contains("D")
              ? new Spec(
                  "N",
                  new Format(true, false, literal.contains("D") ? 34 : 16, 0, false, false),
                  0,
                  false,
                  false)
              : valueType(n);
      left = f -> n;
      signatures.put(left, () -> number);
    } else {
      String name = id();
      if (peek().equals("(")) {
        if (scope.array(name)) {
          Expr index = paren();
          Scope context = scope;
          left =
              f -> {
                VectorData vec = (VectorData) f.get(name);
                return vec.data[vec.index(index.eval(f))];
              };
          signatures.put(left, () -> context.lookup(name));
        } else if (Set.of("HBOUND", "LBOUND", "DIMENSION").contains(name)) {
          String arg = parName();
          left =
              f -> {
                VectorData vec = (VectorData) f.get(arg);
                return switch (name) {
                  case "HBOUND" -> vec.lower + vec.data.length - 1;
                  case "LBOUND" -> vec.lower;
                  default -> vec.data.length;
                };
              };
        } else if (Set.of("ADDR", "ALLOCATION", "ALLOCN", "SIZE", "BYTESIZE").contains(name)) {
          String v = parName();
          left =
              f -> {
                Frame a = f.owner(v);
                if (name.equals("ADDR")) return a.address(v);
                if (name.equals("SIZE") || name.equals("BYTESIZE"))
                  return a.sizes.getOrDefault(v, 0);
                if (a.control.containsKey(v)) return a.control.get(v).size();
                if (a.based.containsKey(v)) {
                  Object c = a.get(a.based.get(v));
                  return c instanceof Cell cell && cell.alive ? 1 : 0;
                }
                return 1;
              };
        } else {
          List<Expr> args = list();
          remember(name, args);
          left = f -> call(f, name, args);
          Scope owner = scope;
          signatures.put(
              left,
              () -> {
                Proc p = procs.get(bindings.getOrDefault(args, name));
                Prototype proto = owner.prototype(name);
                return p != null ? p.result : proto == null ? null : proto.result;
              });
        }
      } else {
        String v = path(name);
        left = new Variable(v);
        Scope owner = scope;
        signatures.put(
            left,
            () -> {
              Spec type = owner.lookup(v.substring(v.indexOf("->") < 0 ? 0 : v.indexOf("->") + 2));
              return type == null
                      || type.format instanceof Adjustable
                      || type.kind.equals("C") && type.size == 0
                  ? null
                  : type;
            });
      }
    }
    while (true) {
      String op = peek();
      int p =
          switch (op) {
            case "|", "&" -> 0;
            case "=", "<", ">", "<=", ">=", "^=", "¬=", "~=" -> 1;
            case "||" -> 2;
            case "+", "-" -> 3;
            case "*", "/" -> 4;
            case "**" -> 5;
            default -> -1;
          };
      if (p < min) return left;
      next();
      Expr a = left, b = expr(p + (p == 5 ? 0 : 1));
      left =
          switch (op) {
            case "&" -> f -> truth(a.eval(f)) && truth(b.eval(f)) ? 1 : 0;
            case "|" -> f -> truth(a.eval(f)) || truth(b.eval(f)) ? 1 : 0;
            default -> f -> binary(op, a.eval(f), b.eval(f));
          };
    }
  }

  /**
   * Narrow a scalar for indexing or return codes.
   *
   * @param x input scalar
   * @return integer value
   */
  private static int integer(Object x) {
    return decimal(x).setScale(0, RoundingMode.DOWN).intValueExact();
  }

  /**
   * Interpret boolean and numeric conditions.
   *
   * @param x input scalar
   * @return condition result
   */
  private static boolean truth(Object x) {
    return x instanceof Boolean b ? b : decimal(x).signum() != 0;
  }

  /**
   * Format whole numbers without a fractional suffix.
   *
   * @param x input scalar
   * @return display text
   */
  private static String str(Object x) {
    if (x instanceof Boolean flag) return flag ? "1" : "0";
    if (x instanceof Scalar || x instanceof Picture.Edited) return x.toString();
    if (x instanceof BigDecimal d) return d.stripTrailingZeros().toPlainString();
    if (x instanceof Number n && n.doubleValue() == n.longValue())
      return Long.toString(n.longValue());
    return String.valueOf(x);
  }

  /**
   * Evaluate comparison, concatenation or arithmetic.
   *
   * @param op operator token
   * @param a first operand
   * @param b second operand
   * @return operator result
   */
  private static Object binary(String op, Object a, Object b) {
    if (op.equals("||")) {
      String x = str(a), y = str(b);
      check(x.length() + y.length() <= 65536, "string limit");
      return x + y;
    }
    if (op.equals("=") || op.endsWith("=") || op.equals(">") || op.equals("<")) {
      int c =
          a instanceof String && b instanceof String
              ? str(a).compareTo(str(b))
              : a instanceof Cell || b instanceof Cell || a == null || b == null
                  ? (a == b ? 0 : 1)
                  : decimal(a).compareTo(decimal(b));
      return switch (op) {
        case "=" -> c == 0;
        case "<" -> c < 0;
        case ">" -> c > 0;
        case "<=" -> c <= 0;
        case ">=" -> c >= 0;
        default -> c != 0;
      };
    }
    return calc(op, a, b);
  }

  /** A pointer denotes a checked cell, never a JVM or machine address. */
  private static final class Cell {
    /** False after FREE, including for all aliases. */
    boolean alive = true;

    /** Charged heap bytes or zero for a borrowed address. */
    int bytes;

    /** Allocated scalar or field map. */
    Object value;

    /**
     * Initialize a new allocation.
     *
     * @param v initial or assigned value
     */
    Cell(Object v) {
      value = v;
    }
  }

  /** A bounded one-dimensional automatic array with a declared lower bound. */
  private static final class VectorData {
    /** Element storage for this activation. */
    final Object[] data;

    /** First valid guest subscript. */
    final int lower;

    /** Type applied to every store. */
    final Spec element;

    /**
     * Allocate and initialize a bounded vector.
     *
     * @param first lower bound
     * @param count element count
     * @param type declared element type
     * @param init initial element value
     */
    VectorData(int first, int count, Spec type, Object init) {
      data = new Object[count];
      lower = first;
      element = type;
      Arrays.fill(data, init);
    }

    /**
     * Translate a checked guest subscript to a Java offset.
     *
     * @param x guest subscript
     * @return zero-based array offset
     */
    int index(Object x) {
      long index = (long) decimal(x).intValueExact() - lower;
      check(index >= 0 && index < data.length, "array subscript out of range");
      return (int) index;
    }
  }

  /** Control transfer is caught at the innermost active loop. */
  private static final class LoopJump extends RuntimeException {
    /** True for LEAVE and false for ITERATE. */
    final boolean leave;

    /**
     * Signal a transfer to the innermost loop.
     *
     * @param leave whether to exit the loop
     */
    LoopJump(boolean leave) {
      super(null, null, false, false);
      this.leave = leave;
    }
  }

  /**
   * Execute one loop body and intercept loop control transfers.
   *
   * @param body compiled statements
   * @param f current activation
   * @return false on LEAVE
   */
  private static boolean iteration(Op body, Frame f) {
    try {
      body.run(f);
      return true;
    } catch (LoopJump jump) {
      return !jump.leave;
    }
  }

  /** Per-invocation local variables and record layouts. */
  private static final class Frame {
    /** Enclosing lexical activation. */
    Frame parent;

    /** Prevent a condition handler from invoking itself. */
    boolean handling;

    /** Caller variables bound by address. */
    final Map<String, Alias> aliases = new HashMap<>();

    /**
     * Check whether the name is visible here.
     *
     * @param name entry or variable name
     * @return whether the name is visible here
     */
    boolean contains(String name) {
      return vars.containsKey(name)
          || control.containsKey(name)
          || based.containsKey(name)
          || parent != null && parent.contains(name);
    }

    /** Procedure-local condition actions, keyed by file and condition. */
    final Map<String, Op> handlers = new HashMap<>();

    /** Numeric and picture attributes by qualified name. */
    final Map<String, Object> formats = new HashMap<>();

    /** Logical sizes used for storage accounting. */
    final Map<String, Integer> sizes = new HashMap<>();

    /** Initializers evaluated once per generation. */
    final Map<String, Expr> initial = new HashMap<>();

    /** Explicit generations of CONTROLLED variables. */
    final Map<String, Deque<Cell>> control = new HashMap<>();

    /** Addresses of automatic and static objects. */
    final Map<String, Cell> refs = new HashMap<>();

    /**
     * Convert a value when storing into a typed lvalue.
     *
     * @param n qualified name
     * @param v supplied value
     * @return value after assignment
     */
    Object convert(String n, Object v) {
      Object fmt = formats.get(n);
      if (fmt instanceof Format t) return t.store(v instanceof Boolean b ? (b ? 1 : 0) : v);
      if (fmt instanceof Picture pic) return pic.edit(v);
      if ("P".equals(proc.types.get(n))) check(v == null || v instanceof Cell, "pointer expected");
      return v;
    }

    /**
     * Initialize a new generation from its declaration.
     *
     * @param n declaration
     * @return new scalar or independent field map
     */
    Object newValue(String n) {
      if (layouts.containsKey(n)) {
        Map<String, Object> fields = new LinkedHashMap<>();
        layouts
            .get(n)
            .forEach(
                (key, v) -> {
                  String path = n + "." + key;
                  fields.put(
                      key,
                      formats.get(path) instanceof Picture pic && pic.character
                          ? " ".repeat(pic.width)
                          : convert(path, v));
                });
        return fields;
      }
      if (!initial.containsKey(n) && formats.get(n) instanceof Picture pic && pic.character)
        return " ".repeat(pic.width);
      Object v =
          initial.containsKey(n)
              ? initial.get(n).eval(this)
              : "P".equals(proc.types.get(n)) ? null : blank(n);
      return convert(n, v);
    }

    /**
     * Resolve the address of an object without copying it.
     *
     * @param name local name
     * @return address with activation lifetime
     */
    Cell address(String name) {
      Frame a = owner(name);
      if (a.aliases.containsKey(name)) {
        Alias ref = a.aliases.get(name);
        return ref.frame.address(ref.path);
      }
      if (a.based.containsKey(name)) return a.cell(a.based.get(name));
      if (a.control.containsKey(name)) {
        Cell c = a.control.get(name).peek();
        check(c != null, "unallocated " + name);
        return c;
      }
      return a.refs.computeIfAbsent(name, k -> new Cell(a.vars.get(k)));
    }

    /** Shared services for this execution. */
    final Session vm;

    /** Procedure currently being executed. */
    final Proc proc;

    /** Parameters and automatic variables. */
    final Map<String, Object> vars = new HashMap<>();

    /** Based object names mapped to pointer names. */
    final Map<String, String> based = new HashMap<>();

    /** Default field values per structure. */
    final Map<String, Map<String, Object>> layouts = new HashMap<>();

    /** Fixed character widths in declaration order. */
    final Map<String, Map<String, Integer>> widths = new HashMap<>();

    // Only fixed character structures have an unambiguous text record layout.
    /**
     * Move a text row into a scalar or structure.
     *
     * @param path qualified variable name
     * @param row text record
     */
    void readRow(String path, String row) {
      Object value = get(path);
      if (!(value instanceof Map)) {
        set(path, row);
        return;
      }
      String[] ids = path.split("->");
      String n = ids[ids.length - 1];
      Map<String, Integer> layout = owner(n).widths.get(n);
      check(layout != null, "READ needs fixed CHAR fields");
      int offset = 0;
      for (var field : layout.entrySet()) {
        int len = field.getValue();
        check(len > 0 && len <= 65536 - offset, "record size");
        int stop = offset + len;
        String part = row.substring(Math.min(row.length(), offset), Math.min(stop, row.length()));
        set(path + "." + field.getKey(), part + " ".repeat(len - part.length()));
        offset = stop;
      }
      check(row.length() <= offset, "record too long");
    }

    /**
     * Pack character fields and reject overflow before publication.
     *
     * @param value value to store or format
     * @return formatted row
     */
    String formatRow(Object value) {
      if (!(value instanceof Map<?, ?> fields)) return str(value);
      for (String n : widths.keySet())
        if (get(n) == value) {
          StringBuilder row = new StringBuilder();
          for (var field : widths.get(n).entrySet()) {
            String text = str(fields.get(field.getKey()));
            int len = field.getValue();
            check(
                len > 0 && len <= 65536 - row.length() && text.length() <= len,
                "field overflow " + field.getKey());
            row.append(text).append(" ".repeat(len - text.length()));
          }
          return row.toString();
        }
      if (parent != null) return parent.formatRow(value);
      throw new IllegalArgumentException("PL/I WRITE needs fixed CHAR fields");
    }

    /**
     * Bind a procedure to the current session.
     *
     * @param s execution session
     * @param p compiled procedure
     */
    Frame(Session s, Proc p) {
      vm = s;
      proc = p;
    }

    /**
     * Resolve local names before outer names.
     *
     * @param n variable or file name
     * @return declaring activation
     */
    Frame owner(String n) {
      if (vars.containsKey(n) || based.containsKey(n) || control.containsKey(n)) return this;
      check(parent != null, "unknown variable " + n);
      return parent.owner(n);
    }

    /**
     * Choose an initial value for a based scalar.
     *
     * @param n variable or file name
     * @return empty string or zero
     */
    Object blank(String n) {
      return "C".equals(proc.types.get(n)) ? "" : 0;
    }

    /**
     * Reject null and freed pointers.
     *
     * @param p pointer name
     * @return live allocation
     */
    Cell cell(String p) {
      Object c = get(p);
      check(c instanceof Cell x && x.alive, "invalid pointer " + p);
      return (Cell) c;
    }

    /**
     * Resolve and read a variable or field.
     *
     * @param path qualified variable name
     * @return stored value
     */
    Object get(String path) {
      return access(path, null, false);
    }

    /**
     * Write through the declared access path.
     *
     * @param path qualified variable name
     * @param v initial or assigned value
     */
    void set(String path, Object v) {
      access(path, v, true);
    }

    /**
     * Follow pointer and structure qualifiers for reads and assignments.
     *
     * @param path qualified variable name
     * @param value value to store or format
     * @param write true for assignment
     * @return resolved value
     */
    @SuppressWarnings("unchecked")
    Object access(String path, Object value, boolean write) {
      String[] part = path.split("\\.", 2), q = part[0].split("->", 2);
      String n = q[q.length - 1];
      Frame a = owner(n);
      Alias alias = a.aliases.get(n);
      if (alias != null && q.length == 1) {
        String suffix = part.length == 2 ? "." + part[1] : "";
        return alias.frame.access(
            alias.path + suffix, write && part.length == 1 ? a.convert(n, value) : value, write);
      }
      Cell ptr =
          q.length == 2 ? cell(q[0]) : a.based.containsKey(n) ? a.cell(a.based.get(n)) : null;
      if (ptr == null) ptr = a.control.containsKey(n) ? a.address(n) : a.refs.get(n);
      Object old = ptr == null ? a.vars.get(n) : ptr.value;
      if (part.length == 2) {
        check(old instanceof Map, "expected record " + n);
        Map<String, Object> fields = (Map<String, Object>) old;
        check(fields.containsKey(part[1]), "unknown field " + path);
        if (write) fields.put(part[1], a.convert(n + "." + part[1], value));
        return fields.get(part[1]);
      }
      if (write) {
        check(!(old instanceof VectorData), "array subscript required");
        value = a.convert(n, value);
        if ("C".equals(a.proc.types.get(n))) value = str(value);
        if (value instanceof Map<?, ?> m) value = new HashMap<>(m);
        if (ptr == null) a.vars.put(n, value);
        else ptr.value = value;
      }
      return old;
    }
  }

  /** Buffered descriptor backed by a guest device. */
  private static final class File {
    /** Open cluster, absent for standard text streams. */
    Vsam cluster;

    /** Key or logical address of the last successful operation. */
    Object last;

    /**
     * Execute a record operation against the assigned cluster.
     *
     * @param op record statement
     * @param key explicit key or address
     * @param row text for insertion or replacement
     * @return decoded row for READ
     */
    String perform(String op, Object key, String row) {
      boolean keyed = cluster.spec.org() == Vsam.Org.KSDS;
      if (op.equals("REWRITE") || op.equals("DELETE")) {
        check(mode.equals("u"), "UPDATE required");
        if (key == null) key = last;
        check(key != null, "no current record");
      }
      if (op.equals("POINT")) check(key != null, "POINT needs KEY");
      long address = !keyed && key != null ? decimal(key).longValueExact() : 0;
      try {
        byte[] bytes = keyed && key != null ? encode(str(key)) : null;
        Vsam.Row result;
        switch (op) {
          case "REWIND" -> {
            cluster.rewind();
            last = null;
            return null;
          }
          case "POINT" -> {
            cluster.point(address, bytes);
            last = null;
            return null;
          }
          case "READ" -> {
            check(mode.equals("r") || mode.equals("u"), "INPUT or UPDATE required");
            last = null;
            result = key == null ? cluster.next() : cluster.get(address, bytes);
          }
          case "WRITE" -> {
            check(!mode.equals("r"), "read-only file");
            byte[] data = recordBytes(row);
            if (bytes != null) {
              int start = cluster.spec.keyOffset();
              check(
                  bytes.length == cluster.spec.keyLength()
                      && data.length >= start + bytes.length
                      && Arrays.equals(
                          bytes, Arrays.copyOfRange(data, start, start + bytes.length)),
                  "KEYFROM mismatch");
            }
            result = cluster.put(address, data);
          }
          case "REWRITE" -> {
            cluster.update(address, bytes, recordBytes(row));
            last = key;
            return null;
          }
          case "DELETE" -> {
            cluster.erase(address, bytes);
            last = null;
            return null;
          }
          default -> throw new IllegalArgumentException("PL/I VSAM operation " + op);
        }
        last = keyed ? new String(result.key(), "Cp037") : result.address();
        return new String(result.data(), "Cp037").stripTrailing();
      } catch (IOException e) {
        throw new UncheckedIOException("PL/I " + name + " " + op + " " + e.getMessage(), e);
      }
    }

    /**
     * Pad fixed records with EBCDIC blanks. Keys are never padded implicitly.
     *
     * @param row logical content
     * @return bytes suitable for this DD
     * @throws IOException on invalid characters
     */
    byte[] recordBytes(String row) throws IOException {
      byte[] data = encode(row);
      if (cluster.spec.average() != cluster.spec.max() || data.length >= cluster.spec.max())
        return data;
      byte[] padded = Arrays.copyOf(data, cluster.spec.max());
      Arrays.fill(padded, data.length, padded.length, (byte) 64);
      return padded;
    }

    /**
     * Encode keys without implicit conversion of invalid bytes.
     *
     * @param text guest text
     * @return strict EBCDIC bytes
     * @throws IOException on an unrepresentable character
     */
    byte[] encode(String text) throws IOException {
      var b =
          java.nio.charset.Charset.forName("Cp037")
              .newEncoder()
              .encode(java.nio.CharBuffer.wrap(text));
      byte[] data = new byte[b.remaining()];
      b.get(data);
      return data;
    }

    /** Device name and open mode. */
    final String name, mode;

    /** Snapshot of input records. */
    final String[] rows;

    /** Text awaiting publication. */
    final StringBuilder data = new StringBuilder();

    /** Index of next unread row. */
    int at;

    /**
     * Initialize a descriptor from its device snapshot.
     *
     * @param n guest file name
     * @param m device mode
     * @param old initial bytes
     */
    File(String n, String m, byte[] old) {
      name = n;
      mode = m;
      String text = old == null ? "" : new String(old, CodePage.cText());
      rows = text.lines().toArray(String[]::new);
      if (m.equals("a") && !text.isEmpty())
        data.append(text).append(text.endsWith("\n") ? "" : "\n");
    }

    /**
     * Consume a single record.
     *
     * @return next line
     */
    String read() {
      check(mode.equals("r") && at < rows.length, "cannot read " + name);
      return rows[at++];
    }
  }

  /** Device handles and limits belong to this execution only. */
  private static final class Session {
    /** Device adapter supplied by the supervisor. */
    Streams.Device device;
    /** Retain the root frame and skip its initialization on subsequent events. */
    boolean resident, resumed;

    /** Job cancellation callback. */
    BooleanSupplier cancel;

    /** Open descriptors by logical name. */
    final Map<String, File> files = new HashMap<>();

    /** Modes declared on FILE statements. */
    final Map<String, String> defaults = new HashMap<>();

    /** Live socket handles. */
    final Map<Integer, TcpConnection> sockets = new HashMap<>();

    /** Entry activation visible to internal procedures. */
    Frame root;

    /** Execution ticks, call depth and next socket sequence. */
    int steps, depth, handle;

    /** Live calls in this guest session. */
    final Deque<Frame> active = new ArrayDeque<>();

    /** Bound recursion independently of the host stack. */
    final int maxDepth = Math.max(1, Math.min(128, Integer.getInteger("esa390.pli.depth", 64)));

    /** Last visible input fields, private to this program invocation. */
    String[] reply = {"8"};

    /**
     * Display a 3270 panel or inspect the last input fields.
     *
     * @param op built-in name
     * @param args evaluated arguments
     * @return panel status, key, field name or value
     */
    Object panel(String op, Object[] args) {
      if (op.equals("PANEL")) reply = device.invoke("pli-panel", str(args[0]), "");
      if (op.equals("PANEL") || op.equals("PANELRC")) return Integer.parseInt(reply[0]);
      int count = reply.length / 2 - 1;
      if (op.equals("PANELCOUNT")) return Math.max(0, count);
      if (op.equals("PANELAID")) return reply.length > 1 ? reply[1] : "";
      if (args[0] instanceof String key) {
        check(!op.equals("PANELNAME"), "PANELNAME requires a one-based index");
        for (int i = 1; i <= count; i++)
          if (reply[2 * i].equalsIgnoreCase(key)) return reply[2 * i + 1];
        throw new IllegalArgumentException("PL/I unknown panel field " + key);
      }
      int i = integer(args[0]);
      check(i >= 1 && i <= count, "panel index");
      return reply[i * 2 + (op.equals("PANELNAME") ? 0 : 1)];
    }

    /** Reserved bytes in live explicit allocations. */
    int used;

    /** Per-run static storage. */
    final Map<Object, Cell> statics = new HashMap<>();

    /** Maximum heap footprint. */
    int limit = 4194304;

    /**
     * Reserve explicit guest storage after checking its quota.
     *
     * @param size allocation size
     * @param value initial contents
     * @return live owned allocation
     */
    Cell allocate(int size, Object value) {
      check(size > 0 && size <= limit - used, "heap exhausted");
      Cell c = new Cell(value);
      c.bytes = size;
      used += size;
      return c;
    }

    /**
     * Invalidate aliases and return storage to the session.
     *
     * @param c live allocation to invalidate
     */
    void release(Cell c) {
      check(c != null && c.alive && c.bytes > 0 && !statics.containsValue(c), "invalid FREE");
      used -= c.bytes;
      c.alive = false;
      c.value = null;
    }

    /**
     * Create the resource table for one invocation.
     *
     * @param d guest driver
     * @param c cancellation callback
     */
    Session(Streams.Device d, BooleanSupplier c) {
      device = d;
      cancel = c;
    }

    /** Poll cancellation and enforce the statement limit. */
    void tick() {
      check(++steps <= 1000000 && !cancel.getAsBoolean(), "execution stopped");
    }

    /**
     * Resolve a descriptor through the guest driver.
     *
     * @param id logical descriptor name
     * @param title guest file identifier
     * @param mode requested device mode
     */
    void open(String id, String title, String mode) {
      check(defaults.containsKey(id) && !files.containsKey(id) && files.size() < 64, "file " + id);
      String m = mode == null ? defaults.get(id) : mode;
      String n = title.toUpperCase(Locale.ROOT);
      Vsam cluster = device.openVsam(n, !m.equals("r"));
      check(cluster != null || !m.equals("u"), "UPDATE requires VSAM");
      if (cluster != null) {
        if (cluster.spec.org() == Vsam.Org.LDS) {
          cluster.close();
          throw new IllegalArgumentException("PL/I text access to LDS unsupported");
        }
        File file = new File(n, m, null);
        file.cluster = cluster;
        files.put(id, file);
      } else files.put(id, new File(n, m, device.transfer(n, m, null)));
    }

    /**
     * Reject a reference to a closed file.
     *
     * @param n variable or file name
     * @return open descriptor
     */
    File file(String n) {
      File f = files.get(n);
      check(f != null, "file not open " + n);
      return f;
    }

    /**
     * Deliver a console row or buffer a file record.
     *
     * @param id logical descriptor name
     * @param row text record
     */
    void write(String id, String row) {
      if (id == null) {
        device.transfer("STDOUT", "w", (row + "\n").getBytes(CodePage.cText()));
        return;
      }
      File f = file(id);
      if (f.cluster != null) {
        f.perform("WRITE", null, row);
        return;
      }
      check(!f.mode.equals("r") && f.data.length() + row.length() < 4194304, "file write " + id);
      f.data.append(row).append('\n');
    }

    /**
     * Publish output and remove the open descriptor.
     *
     * @param id logical descriptor name
     */
    void closeFile(String id) {
      File f = file(id);
      files.remove(id);
      if (f.cluster != null) {
        f.cluster.close();
        return;
      }
      if (!f.mode.equals("r") && (!f.mode.equals("a") || !f.data.isEmpty()))
        device.transfer(f.name, f.mode, f.data.toString().getBytes(CodePage.cText()));
    }

    /**
     * Execute an operator-authorized socket operation.
     *
     * @param name normalized identifier
     * @param a evaluated socket arguments
     * @return socket operation result
     * @throws IOException if the connection fails
     */
    Object tcp(String name, Object[] a) throws IOException {
      if (name.equals("TCPOPEN") || name.equals("TCPCONNECT")) {
        check(sockets.size() < 16, "socket limit");
        TcpConnection c = device.openTcp(str(a[0]) + ":" + integer(a[1]));
        sockets.put(++handle, c);
        return handle;
      }
      int h = integer(a[0]);
      TcpConnection c = sockets.get(h);
      check(c != null, "unknown socket");
      return switch (name) {
        case "TCPSEND" -> c.send(str(a[1]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        case "TCPRECV" ->
            new String(c.receive(integer(a[1])), java.nio.charset.StandardCharsets.UTF_8);
        case "TCPEOF" -> c.eof() ? 1 : 0;
        case "TCPSHUTDOWN" -> {
          c.shutdownOutput();
          yield 0;
        }
        case "TCPCLOSE" -> {
          sockets.remove(h);
          c.close();
          yield 0;
        }
        default -> throw new IllegalArgumentException("PL/I unknown socket operation");
      };
    }
  }

  /**
   * Pass values into a fresh frame, retaining access to outer MAIN variables.
   *
   * @param s execution session
   * @param name normalized identifier
   * @param args positional arguments
   * @return procedure result
   */
  private Object invoke(Session s, String name, Object[] args) {
    return enter(s, name, args, null, List.of());
  }

  /** Distinguish a bare return from a null pointer. */
  private static final Object VOID = new Object();

  /**
   * Activate a procedure and validate its result before unwinding.
   *
   * @param s guest session
   * @param name entry or variable name
   * @param values evaluated arguments
   * @param caller calling activation
   * @param actuals source expressions
   * @return checked procedure result
   */
  private Object enter(Session s, String name, Object[] values, Frame caller, List<Expr> actuals) {
    Proc p = procs.get(name);
    check(p != null && p.args.size() == values.length, "entry " + name);
    check(s.depth < s.maxDepth, "call depth " + s.maxDepth);
    Frame f = s.resident && s.depth == 0 && s.root != null ? s.root : new Frame(s, p);
    for (Frame active : s.active) {
      if (active.proc.scope == p.scope)
        check(p.options.contains("RECURSIVE"), "RECURSIVE required for " + name);
      if (f.parent == null && active.proc.scope == p.scope.outer) f.parent = active;
    }
    check(p.scope.outer == null || f.parent != null, "INTERNAL entry out of scope " + name);
    if (s.root == null) s.root = f;
    for (int i = 0; i < values.length; i++) {
      String arg = p.args.get(i);
      Object value = values[i];
      String passing =
          p.scope.passing.getOrDefault(arg, p.options.contains("BYADDR") ? "BYADDR" : "BYVALUE");
      if (passing.equals("BYADDR")) {
        check(
            caller != null && !actuals.isEmpty() && actuals.get(i) instanceof Variable,
            "BYADDR requires variable " + arg);
        Variable v = (Variable) actuals.get(i);
        Spec formal = p.scope.declared.get(arg), actual = known(v);
        check(
            formal == null || actual == null || formal.match(actual) >= 0,
            "BYADDR type mismatch " + arg);
        f.aliases.put(arg, new Alias(caller, v.path));
      }
      if (value instanceof Map<?, ?> m) value = new LinkedHashMap<>(m);
      f.vars.put(arg, value);
    }
    s.depth++;
    s.active.push(f);
    try {
      Object value = VOID;
      try {
        p.body.run(f);
      } catch (Done d) {
        value = d.value;
      }
      if (p.result != null) {
        check(value != VOID, "missing RETURN value in " + name);
        value = p.result.coerce(value, f);
      }
      if (value instanceof Cell cell)
        check(!f.refs.containsValue(cell) || cell.bytes > 0, "return of expired automatic address");
      return value == VOID ? 0 : value;
    } catch (LoopJump jump) {
      throw new IllegalArgumentException("PL/I loop control outside loop");
    } finally {
      if (!s.resident || f != s.root) for (Cell c : f.refs.values()) if (c.bytes == 0) c.alive = false;
      s.active.pop();
      s.depth--;
    }
  }

  /**
   * Resolve the target and invoke it with evaluated arguments.
   *
   * @param f current activation
   * @param name entry or variable name
   * @param args ordered arguments
   * @return result of the selected entry
   */
  private Object call(Frame f, String name, List<Expr> args) {
    Object[] a = new Object[args.size()];
    for (int i = 0; i < a.length; i++) a[i] = args.get(i).eval(f);
    Prototype proto = f.proc.scope.prototype(name);
    if (proto != null && f.vars.get(name) instanceof Target target) name = target.name;
    if (generic.containsKey(name)) {
      String resolved = bindings.get(args);
      if (resolved == null) {
        List<Spec> ts = new ArrayList<>();
        for (int i = 0; i < a.length; i++) {
          Spec t = known(args.get(i));
          ts.add(t == null ? valueType(a[i]) : t);
        }
        resolved = choose(name, ts);
      }
      name = resolved;
    }
    if (proto == null) proto = f.proc.scope.prototype(name);
    if (proto != null && proto.args != null) {
      check(a.length == proto.args.size(), "ENTRY argument count " + name);
      for (int i = 0; i < a.length; i++) a[i] = proto.args.get(i).coerce(a[i], f);
    }
    if (proto != null && proto.language != null) {
      Object v =
          Foreign.run(f.vm.device, f.vm.cancel, proto.language, name, a, f.vm.limit - f.vm.used);
      return proto.result == null ? v : proto.result.coerce(v, f);
    }
    if (procs.containsKey(name)) {
      Object v = enter(f.vm, name, a, f, args);
      return proto == null || proto.result == null ? v : proto.result.coerce(v, f);
    }
    if (name.equals("RXWORD") || name.equals("RXSET"))
      return Integer.parseInt(f.vm.device.invoke(name.equals("RXWORD") ? "rxword" : "rxset",
          "RXENV", a.length == 0 ? "" : Integer.toString(integer(a[0])))[0]);
    if (name.equals("RXREGISTER")) {
      String request = "REGISTER ENVIRONMENT " + str(a[0]) + " " + str(a[1]) + " "
          + str(a[2]) + " " + str(a[3]) + (a.length == 5 ? " " + integer(a[4]) : "");
      return Integer.parseInt(f.vm.device.invoke("rxenv", "RXENV", request)[0]);
    }
    if (name.equals("RXENV"))
      return Integer.parseInt(f.vm.device.invoke("rxenv", "RXENV", str(a[0]))[0]);
    if (name.equals("RXCMD") || name.equals("RXNAME"))
      return f.vm.device.invoke(name.equals("RXCMD") ? "rxcmd" : "rxname", "RXENV", "")[0];
    if (name.equals("CICSSYNC")) return f.vm.device.cics(integer(a[0]),new byte[0],new byte[0]);
    if (name.equals("VSMRUN")) return esa390.dasd.Keyed.current().run(str(a[0]));
    if (name.equals("VSMBIND")) {esa390.dasd.Keyed.current().bind(str(a[0]),str(a[1]).stripTrailing());return 0;}
    if (name.equals("VSMGET")) return esa390.dasd.Keyed.current().get(str(a[0]));
    if (name.equals("SQLRUN")) return esa390.sql.Sql.current().run(str(a[0]));
    if (name.equals("SQLBIND")) {esa390.sql.Sql.current().bind(str(a[0]),str(a[1]).stripTrailing());return 0;}
    if (name.equals("SQLGET")) return esa390.sql.Sql.current().get(str(a[0]));
    if (name.equals("LSTPUT"))
      return Integer.parseInt(f.vm.device.invoke("lstput", "LIST", str(a[0]) + (char)0 + str(a[1]))[0]);
    if (name.equals("LSTOPEN")) return Integer.parseInt(f.vm.device.invoke("lstopen", "LIST", str(a[0]))[0]);
    if (name.equals("WEBREQ")) return esa390.c.WebRequest.call(str(a[0]));
    if (name.equals("LSTGET")) return f.vm.device.invoke("lstget", "LIST", str(a[0]))[0];
    if (name.startsWith("PANEL")) return f.vm.panel(name, a);
    switch (name) {
      case "HEAPUSED":
        return f.vm.used;
      case "HEAPFREE":
        return f.vm.limit - f.vm.used;
      case "PICTURE":
      case "PIC":
        return new Picture(str(a[1])).edit(a[0]).toString();
      case "PACKEDHEX":
      case "PACKED":
        {
          if (a.length == 1 && a[0] instanceof Scalar v && v.packed != null)
            return HexFormat.of().withUpperCase().formatHex(v.packed);
          BigDecimal v = decimal(a[0]);
          int digits = a.length == 2 ? integer(a[1]) : v.precision();
          check(digits >= v.precision() && digits <= 31, "packed precision");
          return HexFormat.of().withUpperCase().formatHex(pack(v, digits, false));
        }
      case "UNPACKED":
        return unpack(str(a[0]), integer(a[1]));
      case "STORAGE":
        return a[0] instanceof Scalar v
            ? v.packed == null ? v.type.bytes() : v.packed.length
            : str(a[0]).length();
      case "PRECISION":
        return a[0] instanceof Scalar v ? v.type.digits() : decimal(a[0]).precision();
      case "SCALE":
      case "PLACES":
        return a[0] instanceof Scalar v ? v.type.scale() : decimal(a[0]).scale();
      case "ROUND":
        {
          int n = integer(a[1]);
          check(Math.abs((long) n) <= 128, "round limit");
          return decimal(a[0]).setScale(n, RoundingMode.HALF_UP);
        }
      case "BIN":
      case "BINARY":
      case "DEC":
      case "DECIMAL":
      case "FIXED":
      case "FLOAT":
        {
          boolean bin = name.startsWith("B");
          return new Format(
                  name.equals("FLOAT"),
                  bin,
                  a.length > 1 ? integer(a[1]) : bin ? 63 : 31,
                  a.length > 2 ? integer(a[2]) : 0,
                  false,
                  false)
              .store(a[0]);
        }
      case "ABS":
        return calc("*", a[0], decimal(a[0]).signum() < 0 ? -1 : 1);
      case "SQRT":
        BigDecimal root = decimal(a[0]).sqrt(WORK);
        Format fp = promote(a[0], null);
        return fp == null ? root : fp.store(root);
      case "CEIL":
      case "FLOOR":
      case "TRUNC":
      case "TRUNCATE":
        return decimal(a[0])
            .setScale(
                0,
                name.equals("CEIL")
                    ? RoundingMode.CEILING
                    : name.equals("FLOOR") ? RoundingMode.FLOOR : RoundingMode.DOWN);
      case "MOD":
        return calc("MOD", a[0], a[1]);
      case "MAX":
      case "MIN":
        return Arrays.stream(a)
            .map(Arithmetic::decimal)
            .reduce(name.equals("MAX") ? BigDecimal::max : BigDecimal::min)
            .orElseThrow();
    }
    if (name.equals("NULL")) return null;
    if (name.equals("PI")) return RealMath.PI;
    if (name.startsWith("TCP")) {
      try {
        return f.vm.tcp(name, a);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    check(a.length > 0, "missing argument " + name);
    String t = str(a[0]);
    switch (name) {
      case "LENGTH":
        return t.length();
      case "TRIM":
        return t.strip();
      case "LTRIM":
        return t.stripLeading();
      case "RTRIM":
        return t.stripTrailing();
      case "UPPERCASE":
      case "UPPER":
        return t.toUpperCase(Locale.ROOT);
      case "LOWERCASE":
      case "LOWER":
        return t.toLowerCase(Locale.ROOT);
      case "REVERSE":
        return new StringBuilder(t).reverse().toString();
      case "CHAR":
        return t;
      case "SUBSTR":
        {
          int i = integer(a[1]) - 1;
          return t.substring(i, a.length == 2 ? t.length() : i + integer(a[2]));
        }
      case "INDEX":
        return t.indexOf(str(a[1]), a.length > 2 ? integer(a[2]) - 1 : 0) + 1;
      case "REPEAT":
        {
          int n = integer(a[1]);
          check(n >= 0 && n < 65536 && (long) t.length() * (n + 1) <= 65536, "repeat limit");
          return t.repeat(n + 1);
        }
      case "VERIFY":
      case "SEARCH":
        {
          for (int i = 0; i < t.length(); i++)
            if ((str(a[1]).indexOf(t.charAt(i)) >= 0) == name.equals("SEARCH")) return i + 1;
          return 0;
        }
      case "TRANSLATE":
        {
          if (a.length == 1) return t.toUpperCase(Locale.ROOT);
          String to = str(a[1]), from = str(a[2]);
          StringBuilder b = new StringBuilder();
          for (char c : t.toCharArray()) {
            int i = from.indexOf(c);
            b.append(i < 0 ? c : i < to.length() ? to.charAt(i) : ' ');
          }
          return b.toString();
        }
    }
    BigDecimal result = RealMath.compute(name, a).round(WORK);
    Format type = promote(a[0], null);
    return type == null ? result : type.store(result);
  }

  /**
   * Invoke MAIN and publish open output files on normal termination.
   *
   * @param device guest device adapter
   * @param cancelled job cancellation callback
   * @return signed guest return code
   */
  public int run(Streams.Device device, BooleanSupplier cancelled) {
    return run(device, cancelled, 4194304);
  }

  /**
   * Run inside the remaining guest storage quota.
   *
   * @param device supervisor adapter
   * @param cancelled cancellation callback
   * @param available unused guest bytes
   * @return signed return code
   */
  public int run(Streams.Device device, BooleanSupplier cancelled, int available) {
    return runWords(device, cancelled, available, new int[0]);
  }

  /**
   * Invoke a guest function with signed fullword arguments.
   *
   * @param device guest I/O adapter
   * @param cancelled job cancellation probe
   * @param available available guest bytes
   * @param words signed input values
   * @return signed fullword result
   */
  public int runWords(
      Streams.Device device, BooleanSupplier cancelled, int available, int[] words) {
    return deliver(new Session(device, cancelled), available, words);
  }

  /** Per-registration PL/I arena, including controlled allocations and the main frame. */
  private Session service;

  /** Resume a serialized service with the current caller's I/O capabilities.
   * @param device caller adapter
   * @param cancel cancellation probe
   * @return guest status
   */
  public int event(Streams.Device device, BooleanSupplier cancel) {
    if (service == null) service = new Session(device, cancel);
    service.resident = true;
    service.device = device;
    service.cancel = cancel;
    service.steps = 0;
    try {
      int result = deliver(service, 1048576, new int[0]);
      service.resumed = true;
      return result;
    } finally {
      service.files.clear();
      service.sockets.clear();
      service.reply = new String[]{"8"};
      service.device = null;
      service.cancel = null;
    }
  }

  /** Execute with a request-local I/O lifetime.
   * @param s storage owner
   * @param available guest allocation budget
   * @param words fullword arguments
   * @return guest status
   */
  private int deliver(Session s, int available, int[] words) {
    s.limit = Math.max(0, Math.min(4194304, available));
    try {
      int rc = integer(invoke(s, main, Arrays.stream(words).boxed().toArray()));
      for (String n : List.copyOf(s.files.keySet())) s.closeFile(n);
      return rc;
    } finally {
      s.files
          .values()
          .forEach(
              file -> {
                if (file.cluster != null) file.cluster.close();
              });
      s.sockets.values().forEach(TcpConnection::close);
    }
  }
}
