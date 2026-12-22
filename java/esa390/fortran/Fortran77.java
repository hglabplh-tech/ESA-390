package esa390.fortran;

import static java.lang.Math.*;

import java.util.*;
import java.util.regex.*;

/** CMS guest compiler and bounded interpreter. No host paths or native programs are exposed. */
public final class Fortran77 {
  /** Guest services supplied by the owning CMS session. */
  public interface Devices {
    /** Read a terminal record or return null at EOF. */
    String input();

    /** Read a text member through CMS. */
    String read(String member);

    /** Replace a text member subject to CMS disk access checks. */
    void write(String member, String data);

    /** Publish one line on the console. */
    void print(String record);
  }

  /** Identifies normalized guest source decks to the CMS loader. */
  public static final String MAGIC = "ESA390 F77 1\n";

  private static final Pattern TOK =
      Pattern.compile(
          "'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|\\.[A-Z]+\\.|(?:\\d+(?:\\.(?![A-Z]+\\.)\\d*)?|\\.\\d+)(?:[ED][+-]?\\d+)?|[A-Z][A-Z0-9_]*|\\*\\*|//|<=|>=|==|/=|[-+*/(),:=<>]",
          Pattern.CASE_INSENSITIVE);

  /** Reject invalid guest operations with a diagnostic. */
  static void check(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  /** Recognize a literal string. */
  static boolean quoted(String s) {
    return s.startsWith("'") || s.startsWith("\"");
  }

  /** Decode doubled delimiters inside a character constant. */
  static String literal(String s) {
    String q = s.substring(0, 1);
    return s.substring(1, s.length() - 1).replace(q + q, q);
  }

  /** Tokenize a logical record, preserving literal case. */
  static List<String> scan(String line) {
    Matcher m = TOK.matcher(line);
    List<String> ts = new ArrayList<>();
    for (int i = 0; i < line.length(); ) {
      if (Character.isWhitespace(line.charAt(i))) {
        i++;
        continue;
      }
      if (line.charAt(i) == '!') break;
      check(m.region(i, line.length()).lookingAt(), "Invalid token at " + i);
      String t = m.group();
      ts.add(quoted(t) ? t : t.toUpperCase(Locale.ROOT));
      i = m.end();
      check(ts.size() <= 1024, "Statement too long");
    }
    return ts;
  }

  /** One source statement with a local branch label. */
  record Stmt(int line, String label, List<String> t) {}

  /** Program unit with pre-indexed local labels. */
  static final class Unit {
    String name = "", type = "";
    List<String> args = new ArrayList<>();
    List<Stmt> code = new ArrayList<>();
    Map<String, Integer> labels = new HashMap<>();
  }

  private static final Set<String> OPS =
      Set.of(
          "COMPLEX",
          "ASSIGN",
          "EQUIVALENCE",
          "PAUSE",
          "BLOCK",
          "INTEGER",
          "REAL",
          "DOUBLE",
          "LOGICAL",
          "CHARACTER",
          "DIMENSION",
          "PARAMETER",
          "IMPLICIT",
          "DATA",
          "COMMON",
          "SAVE",
          "EXTERNAL",
          "INTRINSIC",
          "IF",
          "ELSE",
          "ELSEIF",
          "ENDIF",
          "DO",
          "ENDDO",
          "GO",
          "GOTO",
          "CONTINUE",
          "RETURN",
          "STOP",
          "CALL",
          "READ",
          "WRITE",
          "PRINT",
          "FORMAT",
          "INQUIRE",
          "OPEN",
          "CLOSE",
          "REWIND",
          "BACKSPACE",
          "ENDFILE",
          "END",
          "PROGRAM",
          "SUBROUTINE",
          "FUNCTION");
  private final Set<String> initialized = new HashSet<>();
  private final Map<String, Unit> units = new LinkedHashMap<>();
  private final Devices io;
  private long budget = 2000000;
  private long bytesWritten;
  private int depth, storage;
  private String main;
  private final Map<String, List<Cell>> common = new HashMap<>();
  private final Map<String, Map<String, Var>> saved = new HashMap<>();
  private final Map<Integer, FileUnit> files = new HashMap<>();

  /** Charge the session's operation budget, including loops and array expansion. */
  void tick() {
    check(--budget >= 0 && !Thread.currentThread().isInterrupted(), "FORTRAN execution limit");
  }

  /** Compile fixed-format cards to a checked, reloadable local deck. */
  public static String compile(String source) {
    check(source.length() <= 524288, "FORTRAN source too large");
    StringBuilder deck = new StringBuilder(MAGIC);
    int n = 0;
    for (String line : source.split("\\R")) {
      n++;
      if (line.isBlank() || "Cc*!".indexOf(line.charAt(0)) >= 0) continue;
      if (line.startsWith("\t")) line = "      " + line.substring(1);
      boolean fixed = line.length() >= 6 && line.substring(0, 5).matches("[ 0-9]{5}");
      String label = fixed ? line.substring(0, 5).trim() : "";
      String text =
          fixed ? line.substring(6, min(72, line.length())).stripTrailing() : line.strip();
      if (text.isBlank() || text.stripLeading().startsWith("!")) continue;
      if (fixed && " 0".indexOf(line.charAt(5)) < 0) {
        check(deck.length() > MAGIC.length() && label.isEmpty(), "Invalid continuation at " + n);
        deck.append(text);
      } else deck.append('\n').append(n).append(':').append(label).append(':').append(text);
    }
    String out = deck.toString();
    new Fortran77(out, null);
    return out;
  }

  /** Validate all decks again at load time, including manually edited TEXT files. */
  private Fortran77(String deck, Devices io) {
    this.io = io;
    check(deck.startsWith(MAGIC) && deck.length() < 1048576, "Invalid F77 TEXT");
    Unit u = null;
    for (String row : deck.substring(MAGIC.length()).split("\n")) {
      if (row.isBlank()) continue;
      String[] parts = row.split(":", 3);
      check(parts.length == 3, "Bad F77 record");
      int n = Integer.parseInt(parts[0]);
      try {
        List<String> t = scan(parts[2]);
        if (t.isEmpty()) continue;
        String op = t.get(0);
        if (u == null) {
          u = new Unit();
          int k = t.indexOf("FUNCTION");
          boolean sub = op.equals("SUBROUTINE"), fn = k >= 0 && k <= 2 && !t.contains("=");
          int i = fn ? k + 1 : 1;
          u.name = sub || fn || op.equals("PROGRAM") ? t.get(i) : "MAIN";
          if (fn) u.type = k == 0 ? implicit(u.name) : op;
          if (op.equals("BLOCK")) u.name = "@BLOCK" + units.size();
          else if (!sub && !fn) {
            check(main == null, "Multiple main programs");
            main = u.name;
          }
          check(units.putIfAbsent(u.name, u) == null, "Duplicate program unit");
          if (op.equals("BLOCK")) continue;
          if (sub || fn || op.equals("PROGRAM")) {
            for (int j = i + 2; j < t.size() - 1; j++)
              if (!t.get(j).equals(",")) u.args.add(t.get(j));
            continue;
          }
        }
        check(OPS.contains(op) || t.contains("="), "Unsupported statement " + op);
        int nesting = 0;
        for (String token : t) {
          if (token.equals("(")) check(++nesting <= 64, "Expression nesting limit");
          else if (token.equals(")")) check(--nesting >= 0, "Unexpected closing parenthesis");
        }
        check(nesting == 0 && !t.get(t.size() - 1).equals("="), "Incomplete statement");
        String label = parts[1];
        if (!label.isEmpty()) {
          label = Integer.valueOf(label).toString();
          check(u.labels.putIfAbsent(label, u.code.size()) == null, "Duplicate label " + label);
        }
        u.code.add(new Stmt(n, label, t));
        if (op.equals("END")
            && (t.size() == 1 || Set.of("PROGRAM", "FUNCTION", "SUBROUTINE").contains(t.get(1))))
          u = null;
      } catch (RuntimeException ex) {
        throw new IllegalArgumentException("FORTRAN line " + n + " " + ex.getMessage(), ex);
      }
    }
    check(u == null && !units.isEmpty(), "Missing END or empty FORTRAN deck");
  }

  /** Combine independent guest program units, validating the resulting program before LOAD. */
  public static String link(List<String> decks) {
    StringBuilder joined = new StringBuilder(MAGIC);
    for (String deck : decks) {
      check(deck.startsWith(MAGIC), "Cannot mix FORTRAN and assembler TEXT");
      check(joined.length() + deck.length() < 1048576, "Combined F77 deck too large");
      joined.append('\n').append(deck.substring(MAGIC.length()));
    }
    String out = joined.toString();
    check(new Fortran77(out, null).main != null, "Missing FORTRAN main program");
    return out;
  }

  /** Execute a fresh instance with independent storage and sequential units. */
  public static int run(String deck, Devices io) {
    Fortran77 vm = new Fortran77(deck, io);
    check(vm.main != null, "Missing FORTRAN main program");
    try {
      for (Unit u : vm.units.values())
        if (u.name.startsWith("@BLOCK")) vm.new Frame(u, List.of()).execute();
      vm.new Frame(vm.units.get(vm.main), List.of()).execute();
      return 0;
    } catch (Stop halt) {
      return halt.rc;
    } finally {
      for (FileUnit f : vm.files.values()) f.flush();
    }
  }

  /** End all active calls on STOP. */
  static final class Stop extends RuntimeException {
    final int rc;

    Stop(int rc) {
      this.rc = rc;
    }
  }

  /** Apply I through N integer typing. */
  static String implicit(String n) {
    return "IJKLMN".contains(n.substring(0, 1)) ? "INTEGER" : "REAL";
  }

  /** Convert a numeric expression to an integer. */
  static int integer(Object a) {
    return ((Number) a).intValue();
  }

  /** Widen a numeric expression for mathematical operations. */
  static double num(Object a) {
    return ((Number) a).doubleValue();
  }

  /** Convert a value for list-directed output. */
  static String show(Object a) {
    return a instanceof Boolean b ? (b ? "T" : "F") : String.valueOf(a);
  }

  /** A shared scalar storage location. */
  static final class Cell {
    Object value;

    Cell(Object value) {
      this.value = value;
    }
  }

  /** Column-major array or scalar, optionally backed by a caller's storage. */
  final class Var {
    String type;
    int len = 1;
    Cell[] data;
    int[] lo = {}, sizes = {};

    Var(String type) {
      this.type = type;
    }

    /** Convert a value at assignment time. */
    Object cast(Object v) {
      return switch (type) {
        case "COMPLEX" -> Z.of(v);
        case "INTEGER" -> v instanceof Z z ? (int) z.re : integer(v);
        case "LOGICAL" -> (Boolean) v;
        case "CHARACTER" -> (show(v) + " ".repeat(len)).substring(0, len);
        case "DOUBLE" -> num(v);
        default -> v instanceof Z z ? (float) z.re : ((Number) v).floatValue();
      };
    }

    /** Reserve scalar storage or a bounded array. */
    void allocate(int count) {
      check(count > 0 && count <= 262144 - storage, "Guest storage limit");
      if (type.equals("CHARACTER")) check((long) count * len <= 4194304, "Character storage limit");
      storage += count;
      data = new Cell[count];
      Object zero =
          cast(type.equals("CHARACTER") ? "" : type.equals("LOGICAL") ? Boolean.FALSE : 0);
      for (int i = 0; i < count; i++) data[i] = new Cell(zero);
    }

    /** Calculate an offset with bounds checking in every dimension. */
    int index(List<Object> args) {
      check(args.size() == lo.length, "Wrong rank");
      int offset = 0;
      for (int j = lo.length - 1; j >= 0; j--) {
        int i = integer(args.get(j)) - lo[j];
        check(i >= 0 && i < sizes[j], "Subscript out of bounds");
        offset = offset * sizes[j] + i;
      }
      return offset;
    }
  }

  /** Sequential formatted file on an accessed CMS disk. */
  final class FileUnit {
    String name;
    List<String> lines = new ArrayList<>();
    int at;
    boolean dirty;

    FileUnit(String name, String status) {
      this.name = name;
      String old = io.read(name);
      check(old != null || !status.equals("OLD"), "File missing " + name);
      check(old == null || !status.equals("NEW"), "File exists " + name);
      if (old != null && !old.isEmpty()) lines.addAll(Arrays.asList(old.split("\n", -1)));
      dirty = old == null;
    }

    /** Publish pending records through CMS. */
    void flush() {
      if (dirty) {
        io.write(name, String.join("\n", lines));
        dirty = false;
      }
    }

    /** Replace the remainder of a sequential file. */
    void write(String line) {
      lines.subList(at, lines.size()).clear();
      lines.add(line);
      at++;
      dirty = true;
    }
  }

  /** Precedence levels, lowest to highest. */
  static final List<Set<String>> PREC =
      List.of(
          Set.of(".EQV.", ".NEQV."),
          Set.of(".OR."),
          Set.of(".AND."),
          Set.of(".EQ.", ".NE.", ".LT.", ".LE.", ".GT.", ".GE.", "==", "/=", "<", "<=", ">", ">="),
          Set.of("//"),
          Set.of("+", "-"),
          Set.of("*", "/"),
          Set.of("**"));

  /** Complex single-precision value and the arithmetic used by F77 intrinsics. */
  record Z(double re, double im) {
    /** Promote a real value to the complex plane. */
    static Z of(Object v) {
      return v instanceof Z z ? z : new Z(num(v), 0);
    }

    /** Compute a complex product. */
    Z times(Z b) {
      return new Z(re * b.re - im * b.im, im * b.re + re * b.im);
    }

    /** Compute the principal logarithm. */
    Z logZ() {
      return new Z(log(hypot(re, im)), atan2(im, re));
    }

    /** Compute the complex exponential. */
    Z expZ() {
      return new Z(exp(re) * cos(im), exp(re) * sin(im));
    }

    /** Compute a binary operation or comparison. */
    Object op(String op, Z b) {
      return switch (op) {
        case "+" -> new Z(re + b.re, im + b.im);
        case "-" -> new Z(re - b.re, im - b.im);
        case "*" -> times(b);
        case "/" -> {
          double d = b.re * b.re + b.im * b.im;
          yield new Z((re * b.re + im * b.im) / d, (im * b.re - re * b.im) / d);
        }
        case "**" ->
            b.re == 0 && b.im == 0
                ? new Z(1, 0)
                : re == 0 && im == 0 && b.re > 0 ? new Z(0, 0) : logZ().times(b).expZ();
        case ".EQ.", "==" -> re == b.re && im == b.im;
        case ".NE.", "/=" -> re != b.re || im != b.im;
        default -> throw new IllegalArgumentException("Invalid complex operation " + op);
      };
    }

    /** Produce a list-directed complex constant. */
    public String toString() {
      return "(" + (float) re + "," + (float) im + ")";
    }
  }

  /** Evaluate one binary operator using integer division for integer operands. */
  static Object binary(String op, Object a, Object b) {
    if (a instanceof Z || b instanceof Z) return Z.of(a).op(op, Z.of(b));
    if (op.equals("//")) {
      check(show(a).length() + show(b).length() <= 65535, "String too long");
      return show(a) + show(b);
    }
    if (a instanceof Boolean x)
      return switch (op) {
        case ".AND." -> x && (Boolean) b;
        case ".OR." -> x || (Boolean) b;
        case ".EQV.", ".EQ.", "==" -> x.equals(b);
        default -> !x.equals(b);
      };
    boolean text = a instanceof String;
    double x = text ? 0 : num(a), y = text ? 0 : num(b);
    int cmp =
        text ? show(a).stripTrailing().compareTo(show(b).stripTrailing()) : Double.compare(x, y);
    boolean ints = a instanceof Integer && b instanceof Integer;
    switch (op) {
      case ".EQ.":
      case "==":
        return cmp == 0;
      case ".NE.":
      case "/=":
        return cmp != 0;
      case ".GT.":
      case ">":
        return cmp > 0;
      case ".GE.":
      case ">=":
        return cmp >= 0;
      case ".LT.":
      case "<":
        return cmp < 0;
      case ".LE.":
      case "<=":
        return cmp <= 0;
    }
    if (ints && op.equals("/")) return integer(a) / integer(b);
    double r =
        switch (op) {
          case "+" -> x + y;
          case "-" -> x - y;
          case "*" -> x * y;
          case "/" -> x / y;
          case "**" -> pow(x, y);
          default -> throw new IllegalArgumentException(op);
        };
    if (ints) return (int) r;
    if (a instanceof Float || b instanceof Float) {
      if (!(a instanceof Double || b instanceof Double)) return (float) r;
    }
    return r;
  }

  /** A counted DO context with its terminal statement and loop variable. */
  record Loop(int first, int last, Var var, Object end, Object step) {}

  /** One guest program unit activation. */
  final class Frame {
    final Unit unit;
    Map<String, Var> vars = new HashMap<>();
    final Map<String, String> types = new HashMap<>();
    final Set<String> arguments = new HashSet<>();
    final Deque<Loop> loops = new ArrayDeque<>();
    final Deque<Boolean> branches = new ArrayDeque<>();
    List<String> ts;
    int pos, pc, here;
    boolean strict;
    Var internal;
    final Map<String, List<String>> statementFunctions = new HashMap<>();

    /** Evaluate an inline statement function with local dummy arguments. */
    Object inline(String id, List<Object> values) {
      check(depth++ < 48, "Call depth exceeded");
      List<String> outer = ts;
      int cursor = pos;
      Map<String, Var> scope = vars;
      try {
        ts = statementFunctions.get(id);
        pos = 0;
        vars = new HashMap<>(scope);
        int i = 0;
        do {
          String arg = take();
          Var local = new Var(implicit(arg));
          local.data = new Cell[] {new Cell(values.get(i++))};
          vars.put(arg, local);
        } while (eat(","));
        need(")");
        need("=");
        return expr(0);
      } finally {
        depth--;
        ts = outer;
        pos = cursor;
        vars = scope;
      }
    }

    Frame(Unit unit, List<Var> args) {
      check(unit != null, "Missing subprogram");
      this.unit = unit;
      check(unit.args.size() == args.size(), "Argument count " + unit.name);
      for (int i = 0; i < args.size(); i++) {
        String name = unit.args.get(i);
        vars.put(name, args.get(i));
        arguments.add(name);
      }
      if (!unit.type.isEmpty()) var(unit.name, unit.type);
    }

    /** Current token or empty end marker. */
    String peek() {
      return pos < ts.size() ? ts.get(pos) : "";
    }

    /** Consume a token. */
    String take() {
      check(pos < ts.size(), "Missing operand");
      return ts.get(pos++);
    }

    /** Consume an optional keyword. */
    boolean eat(String t) {
      if (!peek().equals(t)) return false;
      pos++;
      return true;
    }

    /** Match a required token. */
    void need(String s) {
      check(eat(s), "Expected " + s + " near " + peek());
    }

    /** Find or declare a scalar. */
    Var var(String name, String type) {
      if (!vars.containsKey(name)) {
        check(!strict || type != null, "Undeclared " + name);
        Var v =
            new Var(type == null ? types.getOrDefault(name.substring(0, 1), implicit(name)) : type);
        v.allocate(1);
        vars.put(name, v);
      }
      return vars.get(name);
    }

    /** Read argument expressions through the closing parenthesis. */
    List<Object> list() {
      List<Object> out = new ArrayList<>();
      if (!eat(")")) {
        do {
          out.add(expr(0));
        } while (eat(","));
        need(")");
      }
      return out;
    }

    /** Parse one expression with right-associative powers. */
    Object expr(int level) {
      tick();
      String t = take();
      Object v;
      if (t.equals("(")) {
        v = expr(0);
        if (eat(",")) v = new Z(num(v), num(expr(0)));
        need(")");
      } else if (t.equals("-")) v = binary("-", 0, expr(7));
      else if (t.equals("+")) v = expr(7);
      else if (t.equals(".NOT.")) v = !(Boolean) expr(3);
      else if (t.equals(".TRUE.") || t.equals(".FALSE.")) v = t.equals(".TRUE.");
      else if (quoted(t)) v = literal(t);
      else if (t.matches("[0-9]+")) v = Integer.valueOf(t);
      else if (Character.isDigit(t.charAt(0)) || t.startsWith(".")) {
        if (t.contains("D")) v = Double.valueOf(t.replace('D', 'E'));
        else v = Float.valueOf(t);
      } else if (eat("(")) {
        Var a = vars.get(t);
        if (a != null && a.lo.length > 0) v = a.data[a.index(list())].value;
        else if (a != null && a.type.equals("CHARACTER")) {
          int start = peek().equals(":") ? 1 : integer(expr(0));
          need(":");
          int end = peek().equals(")") ? a.len : integer(expr(0));
          need(")");
          v = show(a.data[0].value).substring(start - 1, end);
        } else if (statementFunctions.containsKey(t)) v = inline(t, list());
        else if (units.containsKey(t)) v = call(t, actuals());
        else v = intrinsic(t, list());
      } else v = var(t, null).data[0].value;
      while (!peek().isEmpty()) {
        String op = peek();
        int k = 0;
        while (k < PREC.size() && !PREC.get(k).contains(op)) k++;
        if (k == PREC.size() || k < level) break;
        take();
        v = binary(op, v, expr(k + (op.equals("**") ? 0 : 1)));
      }
      return v;
    }

    /** Evaluate numeric, character and conversion intrinsics. */
    Object intrinsic(String name, List<Object> a) {
      Object first = a.get(0);
      double x = first instanceof Number ? num(first) : 0,
          y = a.size() > 1 && a.get(1) instanceof Number ? num(a.get(1)) : 0;
      if (name.equals("CMPLX")) return first instanceof Z ? first : new Z(x, y);
      if (first instanceof Z z)
        return switch (name) {
          case "REAL" -> (float) z.re;
          case "INT" -> (int) z.re;
          case "AIMAG" -> (float) z.im;
          case "ABS", "CABS" -> (float) hypot(z.re, z.im);
          case "CONJG" -> new Z(z.re, -z.im);
          case "CSQRT", "SQRT" -> z.op("**", new Z(0.5, 0));
          case "CEXP", "EXP" -> z.expZ();
          case "CLOG", "LOG" -> z.logZ();
          case "CSIN", "SIN" -> new Z(sin(z.re) * cosh(z.im), cos(z.re) * sinh(z.im));
          case "CCOS", "COS" -> new Z(cos(z.re) * cosh(z.im), -sin(z.re) * sinh(z.im));
          default -> throw new IllegalArgumentException("Unknown complex function " + name);
        };
      switch (name) {
        case "LEN":
          return show(first).length();
        case "INDEX":
          return show(first).indexOf(show(a.get(1))) + 1;
        case "CHAR":
          return new String(new byte[] {(byte) x}, java.nio.charset.Charset.forName("Cp037"));
        case "ICHAR":
          return show(first).getBytes(java.nio.charset.Charset.forName("Cp037"))[0] & 255;
        case "INT":
        case "IFIX":
        case "IDINT":
          return (int) x;
        case "NINT":
        case "IDNINT":
          return (int) copySign(floor(abs(x) + 0.5), x);
        case "DBLE":
          return x;
        case "FLOAT":
        case "REAL":
        case "SNGL":
          return (float) x;
      }
      double r =
          switch (name) {
            case "ABS", "DABS", "IABS" -> abs(x);
            case "SQRT", "DSQRT" -> sqrt(x);
            case "LOG", "DLOG", "ALOG" -> log(x);
            case "LOG10", "ALOG10", "DLOG10" -> log10(x);
            case "EXP", "DEXP" -> exp(x);
            case "SIN", "DSIN" -> sin(x);
            case "COS", "DCOS" -> cos(x);
            case "TAN", "DTAN" -> tan(x);
            case "ASIN", "DASIN" -> asin(x);
            case "ACOS", "DACOS" -> acos(x);
            case "ATAN", "DATAN" -> atan(x);
            case "ATAN2", "DATAN2" -> atan2(x, y);
            case "SINH", "DSINH" -> sinh(x);
            case "COSH", "DCOSH" -> cosh(x);
            case "TANH", "DTANH" -> tanh(x);
            case "MOD", "AMOD", "DMOD" -> x % y;
            case "SIGN", "ISIGN", "DSIGN" -> copySign(x, y);
            case "DIM", "IDIM", "DDIM" -> max(0, x - y);
            case "AINT", "DINT" -> x < 0 ? ceil(x) : floor(x);
            case "ANINT", "DNINT" -> copySign(floor(abs(x) + 0.5), x);
            case "MAX", "MAX0", "MAX1", "AMAX0", "AMAX1", "DMAX1" ->
                a.stream().mapToDouble(Fortran77::num).max().orElseThrow();
            case "MIN", "MIN0", "MIN1", "AMIN0", "AMIN1", "DMIN1" ->
                a.stream().mapToDouble(Fortran77::num).min().orElseThrow();
            default -> throw new IllegalArgumentException("Unknown function " + name);
          };
      if (first instanceof Integer
          && Set.of(
                  "MOD", "ABS", "IABS", "DIM", "IDIM", "SIGN", "ISIGN", "MIN", "MAX", "MIN0",
                  "MAX0")
              .contains(name)) return (int) r;
      if (first instanceof Float) return (float) r;
      return r;
    }

    /** Bind writable actual variables by reference and expressions by value. */
    List<Var> actuals() {
      List<Var> out = new ArrayList<>();
      if (!eat(")")) {
        do {
          String id = peek();
          if (vars.containsKey(id)
              && vars.get(id).lo.length > 0
              && pos + 1 < ts.size()
              && ts.get(pos + 1).equals("(")) {
            int start = pos;
            take();
            need("(");
            Var array = vars.get(id);
            int index = array.index(list());
            if (peek().equals(",") || peek().equals(")")) {
              Var alias = new Var(array.type);
              alias.len = array.len;
              alias.data = new Cell[] {array.data[index]};
              out.add(alias);
              continue;
            }
            pos = start;
          }
          if (id.matches("[A-Z][A-Z0-9_]*")
              && pos + 1 < ts.size()
              && Set.of(",", ")").contains(ts.get(pos + 1))) out.add(var(take(), null));
          else {
            Object v = expr(0);
            Var tmp =
                new Var(
                    v instanceof Integer
                        ? "INTEGER"
                        : v instanceof String
                            ? "CHARACTER"
                            : v instanceof Boolean
                                ? "LOGICAL"
                                : v instanceof Float ? "REAL" : "DOUBLE");
            tmp.data = new Cell[] {new Cell(v)};
            if (v instanceof String) tmp.len = show(v).length();
            out.add(tmp);
          }
        } while (eat(","));
        need(")");
      }
      return out;
    }

    /** Invoke a guest routine. */
    Object call(String id, List<Var> args) {
      check(depth++ < 48, "Call depth exceeded");
      int before = storage;
      try {
        return new Frame(units.get(id), args).execute();
      } finally {
        depth--;
        storage = before;
      }
    }

    /** Declare scalars and arrays with explicit lower bounds. */
    void declare(String kind) {
      if (kind.equals("DOUBLE")) need("PRECISION");
      int len = 1;
      if (eat("*")) {
        int size = Integer.parseInt(take());
        if (kind.equals("CHARACTER")) len = size;
        else if (kind.equals("REAL") && size == 8) kind = "DOUBLE";
      }
      check(len > 0 && len <= 65535, "Bad character length");
      do {
        String id = take();
        boolean arg = arguments.contains(id);
        Var v = var(id, kind.equals("DIMENSION") ? null : kind);
        if (!arg && !kind.equals("DIMENSION")) {
          v.type = kind;
          v.len = len;
        }
        if (eat("*")) {
          v.len = Integer.parseInt(take());
          check(v.len > 0 && v.len <= 65535, "Bad length");
        }
        if (eat("(")) {
          List<Integer> low = new ArrayList<>(), dims = new ArrayList<>();
          int size = 1;
          do {
            int l = 1, h;
            if (arg && eat("*")) h = v.data.length / size;
            else {
              h = integer(expr(0));
              if (eat(":")) {
                l = h;
                h = integer(expr(0));
              }
            }
            int d = Math.addExact(Math.subtractExact(h, l), 1);
            check(d > 0, "Invalid array bounds");
            low.add(l);
            dims.add(d);
            size = Math.multiplyExact(size, d);
          } while (eat(","));
          need(")");
          if (arg) {
            check(v.data.length >= size, "Short array argument");
            Var alias = new Var(v.type);
            alias.data = v.data;
            alias.len = v.len;
            v = alias;
            vars.put(id, v);
          } else v.allocate(size);
          v.lo = low.stream().mapToInt(i -> i).toArray();
          v.sizes = dims.stream().mapToInt(i -> i).toArray();
        } else if (!arg && v.lo.length == 0) v.allocate(1);
      } while (eat(","));
    }

    /** Resolve a branch target within this unit only. */
    int label(String id) {
      Integer i = unit.labels.get(Integer.valueOf(id).toString());
      check(i != null, "Undefined label " + id);
      return i;
    }

    /** Locate an ELSE or END IF at the matching nesting level. */
    int matchBlock(boolean loop, boolean allowElse) {
      int nested = 0;
      for (int j = pc; j < unit.code.size(); j++) {
        tick();
        List<String> t = unit.code.get(j).t;
        String op = t.get(0);
        if (loop ? op.equals("DO") : op.equals("IF") && t.contains("THEN")) nested++;
        else if (loop
            ? op.equals("ENDDO") || op.equals("END") && t.contains("DO")
            : op.equals("ENDIF") || op.equals("END") && t.contains("IF")) {
          if (nested-- == 0) return j;
        } else if (!loop && allowElse && nested == 0 && op.startsWith("ELSE")) return j;
      }
      throw new IllegalArgumentException("Unclosed block");
    }

    /** Initialize DATA fields, including repetition factors and complete arrays. */
    void data() {
      do {
        List<Var> targets = new ArrayList<>();
        List<Integer> indexes = new ArrayList<>();
        do {
          Var v = var(take(), null);
          if (eat("(")) {
            targets.add(v);
            indexes.add(v.index(list()));
          } else
            for (int i = 0; i < v.data.length; i++) {
              tick();
              targets.add(v);
              indexes.add(i);
            }
        } while (eat(","));
        need("/");
        int index = 0;
        do {
          int n = 1;
          if (pos + 1 < ts.size() && ts.get(pos + 1).equals("*")) {
            n = Integer.parseInt(take());
            take();
          }
          boolean negative = eat("-");
          eat("+");
          Object value = expr(8);
          if (negative) value = binary("-", 0, value);
          for (int i = 0; i < n; i++) {
            tick();
            Var v = targets.get(index);
            v.data[indexes.get(index++)].value = v.cast(value);
          }
        } while (eat(","));
        need("/");
        check(index == targets.size(), "DATA value count");
      } while (eat(","));
    }

    /** Parse one parenthesized I/O control list. */
    Map<String, String> controls() {
      Map<String, String> c = new HashMap<>();
      need("(");
      int i = 0;
      do {
        String key = i++ == 0 ? "UNIT" : "FMT";
        if (pos + 1 < ts.size() && ts.get(pos + 1).equals("=")) {
          key = take();
          take();
        }
        String val = take();
        if (quoted(val)) val = literal(val);
        else if (key.equals("UNIT")
            && vars.containsKey(val)
            && vars.get(val).type.equals("CHARACTER")) val = "@" + val;
        else if (vars.containsKey(val)
            && Set.of("UNIT", "FMT", "FILE", "STATUS", "FORM", "ACCESS").contains(key))
          val = show(vars.get(val).data[0].value).trim();
        c.put(key, val);
      } while (eat(","));
      need(")");
      return c;
    }

    /** Expand lists of scalar or array values, including implied DO lists. */
    void items(List<Object> out, boolean read) {
      do {
        tick();
        if (peek().equals("(")) {
          int start = pos + 1, nest = 0, eq = -1;
          for (int i = pos; i < ts.size(); i++) {
            String s = ts.get(i);
            if (s.equals("(")) nest++;
            if (s.equals(")") && --nest == 0) break;
            if (s.equals("=") && nest == 1) {
              eq = i;
              break;
            }
          }
          if (eq > start + 1) {
            Var index = var(ts.get(eq - 1), null);
            pos = eq + 1;
            int lo = integer(expr(0));
            need(",");
            int hi = integer(expr(0)), step = eat(",") ? integer(expr(0)) : 1;
            need(")");
            check(step != 0, "Zero step");
            int end = pos;
            List<String> all = ts;
            ts = all.subList(start, eq - 2);
            for (int j = lo; step > 0 ? j <= hi : j >= hi; j += step) {
              tick();
              index.data[0].value = j;
              pos = 0;
              items(out, read);
            }
            ts = all;
            pos = end;
            continue;
          }
        }
        Var v = vars.get(peek());
        if (v != null && v.lo.length > 0 && (pos + 1 == ts.size() || ts.get(pos + 1).equals(","))) {
          take();
          for (Cell c : v.data) {
            tick();
            out.add(read ? new Target(v, c) : c.value);
          }
        } else if (read) {
          v = var(take(), null);
          int i = eat("(") ? v.index(list()) : 0;
          out.add(new Target(v, v.data[i]));
        } else out.add(expr(0));
        check(out.size() <= 65536, "I/O list too long");
      } while (eat(","));
    }

    /** One writable READ operand. */
    record Target(Var var, Cell cell) {}

    /** Expand repeated edit descriptors and groups. */
    List<String> descriptors(Deque<String> fmt) {
      List<String> result = new ArrayList<>();
      while (!fmt.isEmpty()) {
        String code = fmt.remove();
        if (code.equals(")")) break;
        if (code.equals(",")) continue;
        int n = 1;
        if (code.matches("[0-9]+")) {
          n = Integer.parseInt(code);
          code = fmt.remove();
        }
        List<String> group = code.equals("(") ? descriptors(fmt) : List.of(code);
        check(n <= 4096 && result.size() + (long) n * group.size() <= 8192, "Format too large");
        for (int i = 0; i < n; i++) result.addAll(group);
      }
      return result;
    }

    /** Resolve a numeric FORMAT label or literal format. */
    List<String> format(String spec) {
      if (spec.equals("*")) return List.of();
      List<String> f = spec.startsWith("(") ? scan(spec) : unit.code.get(label(spec)).t;
      List<String> flat = new ArrayList<>();
      for (String x : f) {
        if (x.startsWith(".") && !flat.isEmpty())
          flat.set(flat.size() - 1, flat.get(flat.size() - 1) + x);
        else flat.add(x);
      }
      check(flat.contains("("), "FORMAT expected");
      return descriptors(new ArrayDeque<>(flat.subList(flat.indexOf("(") + 1, flat.size())));
    }

    /** Format a scalar with bounded field width. */
    String render(String code, Object value) {
      Matcher m = Pattern.compile("([AIFEDGL])(\\d*)(?:\\.(\\d+))?").matcher(code);
      check(m.matches(), "Unknown format " + code);
      String kind = m.group(1);
      int w = m.group(2).isEmpty() ? 0 : Integer.parseInt(m.group(2)),
          d = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
      check(w <= 4096 && d <= 128, "Format size");
      String s =
          switch (kind) {
            case "I" -> String.format(Locale.ROOT, d > 0 ? "%0" + d + "d" : "%d", integer(value));
            case "A", "L" -> show(value);
            default ->
                String.format(
                        Locale.ROOT,
                        "%." + d + (kind.equals("F") ? "f" : kind.equals("G") ? "G" : "E"),
                        num(value))
                    .replace('E', kind.equals("D") ? 'D' : 'E');
          };
      if (w == 0) return s;
      if (s.length() > w) return kind.equals("A") ? s.substring(0, w) : "*".repeat(w);
      return " ".repeat(w - s.length()) + s;
    }

    /** Write a bounded record to a connected unit. */
    void emit(int unit, String line) {
      check(line.length() <= 65535, "Record too long");
      check((bytesWritten += line.length() + 1) <= 4194304, "Output quota");
      if (internal != null) {
        check(line.length() <= internal.len, "Internal record too short");
        internal.data[0].value = internal.cast(line);
      } else if (unit == 6) io.print(line);
      else {
        FileUnit file = files.get(unit);
        check(file != null, "Unit not open");
        check(file.at < 10000, "File record limit");
        file.write(line);
      }
    }

    /** Process list-directed and formatted sequential transfers. */
    void transfer(String op) {
      boolean read = op.equals("READ");
      Map<String, String> ctl;
      if (op.equals("PRINT") || read && !peek().equals("(")) {
        String f = take();
        ctl = Map.of("UNIT", "*", "FMT", quoted(f) ? literal(f) : f);
        eat(",");
      } else ctl = controls();
      String device = ctl.get("UNIT");
      internal = device.startsWith("@") ? vars.get(device.substring(1)) : null;
      int no =
          internal != null ? -1 : device.equals("*") ? (read ? 5 : 6) : Integer.parseInt(device);
      List<String> fmt = format(ctl.getOrDefault("FMT", "*"));
      List<Object> values = new ArrayList<>();
      if (!peek().isEmpty()) items(values, read);
      Var status = ctl.containsKey("IOSTAT") ? var(ctl.get("IOSTAT"), null) : null;
      if (status != null) status.data[0].value = 0;
      if (read) {
        FileUnit f = files.get(no);
        check(internal != null || no == 5 || f != null, "Unit not open");
        int idx = 0;
        do {
          tick();
          String line =
              internal != null
                  ? (idx == 0 ? show(internal.data[0].value) : null)
                  : no == 5 ? io.input() : f.at < f.lines.size() ? f.lines.get(f.at++) : null;
          if (line == null) {
            if (status != null) status.data[0].value = -1;
            if (ctl.containsKey("END")) pc = label(ctl.get("END"));
            else check(status != null, "End of file");
            return;
          }
          List<String> words = new ArrayList<>();
          if (fmt.isEmpty()) {
            Matcher m = Pattern.compile("'(?:''|[^'])*'|\"[^\"]*\"|[^,\\s]+").matcher(line);
            while (m.find()) words.add(m.group());
          } else {
            int col = 0;
            for (String code : fmt) {
              if (code.equals("X")) {
                col++;
                continue;
              }
              String width = code.substring(1).split("\\.")[0];
              int n = width.isEmpty() ? line.length() : Integer.parseInt(width);
              words.add(line.substring(min(col, line.length()), min(line.length(), col + n)));
              col += n;
            }
          }
          check(!words.isEmpty() || internal == null, "Empty internal record");
          for (String raw : words) {
            if (idx >= values.size()) break;
            Target target = (Target) values.get(idx++);
            String s = raw.trim();
            Object value =
                switch (target.var.type) {
                  case "CHARACTER" -> quoted(s) ? literal(s) : raw;
                  case "LOGICAL" -> s.toUpperCase(Locale.ROOT).replace(".", "").startsWith("T");
                  case "INTEGER" -> Integer.valueOf(s);
                  default -> Double.valueOf(s.toUpperCase(Locale.ROOT).replace('D', 'E'));
                };
            target.cell.value = target.var.cast(value);
          }
        } while (idx < values.size());
        return;
      }
      StringBuilder line = new StringBuilder();
      int i = 0;
      if (fmt.isEmpty()) {
        for (Object value : values) {
          if (i++ > 0) line.append(' ');
          line.append(show(value));
          check(line.length() <= 65535, "Record too long");
        }
      } else
        do {
          int before = i;
          for (String code : fmt) {
            tick();
            if (quoted(code)) line.append(literal(code));
            else if (code.equals("/")) {
              emit(no, line.toString());
              line.setLength(0);
            } else if (code.equals("X")) line.append(' ');
            else if (code.equals(":")) {
              if (i >= values.size()) break;
            } else if (i >= values.size()) break;
            else line.append(render(code, values.get(i++)));
            check(line.length() <= 65535, "Record too long");
          }
          if (i < values.size()) {
            check(i > before, "Missing data descriptor");
            emit(no, line.toString());
            line.setLength(0);
          }
        } while (i < values.size());
      emit(no, line.toString());
    }

    /** Execute a single executable or declaration statement. */
    void statement() {
      String op = take();
      if (eat("=")) {
        Var v = var(op, null);
        v.data[0].value = v.cast(expr(0));
        return;
      }
      if (peek().equals("(")
          && !OPS.contains(op)
          && (!vars.containsKey(op) || vars.get(op).lo.length == 0)
          && ts.contains("=")
          && !ts.contains(":")) {
        statementFunctions.put(op, List.copyOf(ts.subList(pos + 1, ts.size())));
        return;
      }
      switch (op) {
        case "CONTINUE", "FORMAT", "EXTERNAL", "INTRINSIC":
          return;
        case "IMPLICIT":
          {
            if (eat("NONE")) {
              strict = true;
              return;
            }
            do {
              String type = take();
              if (type.equals("DOUBLE")) need("PRECISION");
              need("(");
              do {
                char first = take().charAt(0), last = eat("-") ? take().charAt(0) : first;
                for (int i = first; i <= last; i++) types.put(Character.toString(i), type);
              } while (eat(","));
              need(")");
            } while (eat(","));
            return;
          }
        case "PARAMETER":
          need("(");
          do {
            String name = take();
            need("=");
            Var v = var(name, null);
            v.data[0].value = v.cast(expr(0));
          } while (eat(","));
          need(")");
          return;
        case "COMPLEX", "INTEGER", "REAL", "DOUBLE", "DIMENSION", "CHARACTER", "LOGICAL":
          declare(op);
          return;
        case "COMMON":
          {
            String name = "";
            if (eat("/")) {
              name = take();
              need("/");
            } else eat("//");
            List<Cell> store = common.computeIfAbsent(name, k -> new ArrayList<>());
            int at = 0;
            do {
              Var v = var(take(), null);
              if (eat("(")) {
                int size = integer(expr(0));
                need(")");
                v.allocate(size);
                v.lo = new int[] {1};
                v.sizes = new int[] {size};
              }
              for (int i = 0; i < v.data.length; i++) {
                if (at == store.size()) store.add(v.data[i]);
                else v.data[i] = store.get(at);
                at++;
              }
            } while (eat(","));
            return;
          }
        case "DATA":
          if (initialized.add(unit.name + "#" + here)) data();
          else {
            Map<String, Var> previous = saved.get(unit.name);
            if (previous != null) vars.putAll(previous);
          }
          return;
        case "SAVE":
          {
            Map<String, Var> map = saved.computeIfAbsent(unit.name, k -> new HashMap<>());
            List<String> names =
                peek().isEmpty() ? new ArrayList<>(vars.keySet()) : ts.subList(pos, ts.size());
            for (String name : names)
              if (!name.equals(",") && !arguments.contains(name)) {
                Var current = var(name, null);
                map.putIfAbsent(name, current);
                vars.put(name, map.get(name));
              }
            return;
          }
        case "INQUIRE":
          {
            Map<String, String> opts = controls();
            int no = opts.containsKey("UNIT") ? Integer.parseInt(opts.get("UNIT")) : -1;
            String file = opts.get("FILE");
            if (file != null) {
              file = file.trim().replace('.', ' ').toUpperCase(Locale.ROOT);
              if (file.split(" ").length == 2) file += " A";
              check(file.matches("[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]"), "Invalid file ID");
              for (var item : files.entrySet())
                if (item.getValue().name.equals(file)) no = item.getKey();
            }
            boolean opened = files.containsKey(no) || no == 5 || no == 6;
            if (files.containsKey(no)) file = files.get(no).name;
            for (var kv : opts.entrySet()) {
              String key = kv.getKey();
              if (key.equals("UNIT") || key.equals("FILE")) continue;
              Object value =
                  switch (key) {
                    case "EXIST" -> file == null ? no >= 0 : opened || io.read(file) != null;
                    case "OPENED" -> opened;
                    case "NUMBER" -> opened ? no : -1;
                    case "NAMED" -> file != null;
                    case "NAME" -> file == null ? "" : file;
                    case "ACCESS" -> "SEQUENTIAL";
                    case "FORM" -> "FORMATTED";
                    case "IOSTAT" -> 0;
                    default ->
                        throw new IllegalArgumentException("Unknown INQUIRE property " + key);
                  };
              Var dest = var(kv.getValue(), null);
              dest.data[0].value = dest.cast(value);
            }
            return;
          }
        case "OPEN":
          {
            Map<String, String> c = controls();
            int no = Integer.parseInt(c.get("UNIT"));
            check(
                files.size() < 32 && no != 5 && no != 6 && !files.containsKey(no),
                "Invalid or connected unit");
            check(
                c.getOrDefault("FORM", "FORMATTED").equalsIgnoreCase("FORMATTED")
                    && c.getOrDefault("ACCESS", "SEQUENTIAL").equalsIgnoreCase("SEQUENTIAL"),
                "Formatted sequential files only");
            String member =
                c.getOrDefault("FILE", "FT" + no + " DATA A")
                    .trim()
                    .toUpperCase(Locale.ROOT)
                    .replace('.', ' ')
                    .replaceAll("\\s+", " ");
            if (member.split(" ").length == 2) member += " A";
            check(
                member.matches("[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]"),
                "Expected CMS file name, type and mode");
            files.put(
                no,
                new FileUnit(member, c.getOrDefault("STATUS", "UNKNOWN").toUpperCase(Locale.ROOT)));
            return;
          }
        case "CLOSE", "REWIND", "BACKSPACE", "ENDFILE":
          {
            int no =
                peek().equals("(") ? Integer.parseInt(controls().get("UNIT")) : integer(expr(0));
            FileUnit f = files.get(no);
            check(f != null, "Unit not open");
            switch (op) {
              case "CLOSE" -> {
                f.flush();
                files.remove(no);
              }
              case "REWIND" -> f.at = 0;
              case "BACKSPACE" -> f.at = max(0, f.at - 1);
              default -> {
                f.lines.subList(f.at, f.lines.size()).clear();
                f.dirty = true;
              }
            }
            return;
          }
        case "PRINT", "READ", "WRITE":
          try {
            transfer(op);
          } finally {
            internal = null;
          }
          return;
        case "CALL":
          {
            String name = take();
            call(name, eat("(") ? actuals() : List.of());
            return;
          }
        case "RETURN":
          pc = unit.code.size();
          return;
        case "STOP":
          {
            if (quoted(peek())) io.print(literal(take()));
            throw new Stop(peek().isEmpty() ? 0 : integer(expr(0)));
          }
        case "PAUSE":
          if (!peek().isEmpty()) io.print(quoted(peek()) ? literal(take()) : take());
          io.input();
          return;
        case "ASSIGN":
          {
            String target = take();
            label(target);
            need("TO");
            var(take(), null).data[0].value = Integer.valueOf(target);
            return;
          }
        case "EQUIVALENCE":
          {
            do {
              need("(");
              Cell first = null;
              do {
                Var v = var(take(), null);
                int off = eat("(") ? v.index(list()) : 0;
                if (first == null) first = v.data[off];
                else v.data[off] = first;
              } while (eat(","));
              need(")");
            } while (eat(","));
            return;
          }
        case "GO", "GOTO":
          {
            if (op.equals("GO")) need("TO");
            if (eat("(")) {
              List<Object> targets = list();
              eat(",");
              int i = integer(expr(0));
              if (i >= 1 && i <= targets.size()) pc = label(show(targets.get(i - 1)));
            } else {
              String dest = take();
              pc = label(vars.containsKey(dest) ? show(vars.get(dest).data[0].value) : dest);
            }
            while (!loops.isEmpty() && (pc < loops.peek().first || pc > loops.peek().last))
              loops.pop();
            return;
          }
        case "IF", "ELSEIF", "ELSE":
          {
            boolean prior = !op.equals("IF");
            if (prior) {
              if (branches.peek()) {
                pc = matchBlock(false, false);
                return;
              }
              branches.pop();
              if (op.equals("ELSE") && !eat("IF")) {
                branches.push(true);
                return;
              }
            }
            need("(");
            Object condition = expr(0);
            need(")");
            if (eat("THEN")) {
              branches.push((Boolean) condition);
              if (!(Boolean) condition) pc = matchBlock(false, true);
            } else if (condition instanceof Number) {
              String neg = take();
              need(",");
              String zero = take();
              need(",");
              String pos = take();
              pc = label(num(condition) < 0 ? neg : num(condition) > 0 ? pos : zero);
            } else if ((Boolean) condition) statement();
            return;
          }
        case "ENDIF":
          branches.pop();
          return;
        case "END":
          if (eat("IF")) branches.pop();
          else if (!eat("DO")) pc = unit.code.size();
          return;
        case "ENDDO":
          return;
        case "DO":
          {
            int last = peek().matches("[0-9]+") ? label(take()) : matchBlock(true, false);
            eat(",");
            Var v = var(take(), null);
            need("=");
            Object start = expr(0);
            need(",");
            Object end = expr(0), step = eat(",") ? expr(0) : 1;
            check(num(step) != 0 && last >= pc, "Bad DO range");
            v.data[0].value = v.cast(start);
            if ((num(end) - num(start)) * num(step) < 0) pc = last + 1;
            else loops.push(new Loop(pc, last, v, end, step));
            return;
          }
        default:
          {
            Var v = var(op, null);
            need("(");
            if (v.type.equals("CHARACTER") && v.lo.length == 0) {
              int lo = peek().equals(":") ? 1 : integer(expr(0));
              need(":");
              int hi = peek().equals(")") ? v.len : integer(expr(0));
              need(")");
              need("=");
              String old = show(v.data[0].value), value = show(expr(0));
              v.data[0].value =
                  old.substring(0, lo - 1)
                      + (value + " ".repeat(v.len)).substring(0, hi - lo + 1)
                      + old.substring(hi);
            } else {
              int i = v.index(list());
              need("=");
              v.data[i].value = v.cast(expr(0));
            }
          }
      }
    }

    /** Dispatch statements and advance shared DO termination labels. */
    Object execute() {
      while (pc < unit.code.size()) {
        tick();
        here = pc;
        Stmt st = unit.code.get(pc++);
        ts = st.t;
        pos = 0;
        try {
          statement();
          while (!loops.isEmpty() && loops.peek().last == here && pc == here + 1) {
            Loop l = loops.peek();
            Cell cell = l.var.data[0];
            cell.value = l.var.cast(binary("+", cell.value, l.step));
            if ((num(l.end) - num(cell.value)) * num(l.step) >= 0) {
              pc = l.first;
              break;
            }
            loops.pop();
          }
        } catch (Stop halt) {
          throw halt;
        } catch (RuntimeException e) {
          throw new IllegalArgumentException(
              "FORTRAN " + unit.name + " line " + st.line + " " + e.getMessage(), e);
        }
      }
      return unit.type.isEmpty() ? 0 : vars.get(unit.name).data[0].value;
    }
  }
}
