// FORTRAN.md — guest FORTRAN runtime and record format.
package esa390.fortran;

import static java.lang.Math.*;

import java.util.*;
import java.util.regex.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** CMS guest compiler and bounded interpreter. No host paths or native programs are exposed. */
public final class Fortran77 {
  /** Guest services supplied by the owning CMS session. */
  public interface Devices {
    /** Open an interactive CMS list or read a public result key.
     * @param action lstopen, lstput or lstget
     * @param key panel name or result selector
     * @return decimal status for open, text for get
     */
    default String fortranListCall(String action, String key) {
      return action.equals("lstget") ? "" : "8";
    }
        /** Dispatch a translated transaction using scalar guest fields.
         * @param site translated command index
         * @param get scalar field reader
         * @param put scalar field writer
         * @return computed integer or guest status
         */
        default int cics(int site, java.util.function.Function<String,String> get,
                         java.util.function.BiConsumer<String,String> put) {
            throw new UnsupportedOperationException("CICS transaction required");
        }
    /** Read a terminal record or return null at EOF.
     * @return resulting text
     */
    String input();

    /** Read a text member through CMS.
     * @param member member for read
     * @return resulting text
     */
    String read(String member);

    /** Replace a text member subject to CMS disk access checks.
     * @param member member for write
     * @param data record buffer
     */
    void write(String member, String data);

    /** Publish one line on the console.
     * @param record record for print
     */
    void print(String record);
  }

  /** Identifies normalized guest source decks to the CMS loader. */
  public static final String MAGIC = "ESA390 F77 1\n";

  /** FORTRAN lexical pattern. */
  private static final Pattern TOK =
      Pattern.compile(
          "'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|\\.[A-Z]+\\.|(?:\\d+(?:\\.(?![A-Z]+\\.)\\d*)?|\\.\\d+)(?:[ED][+-]?\\d+)?|[A-Z][A-Z0-9_]*|\\*\\*|//|<=|>=|==|/=|[-+*/(),:=<>]",
          Pattern.CASE_INSENSITIVE);

  /** Reject invalid guest operations with a diagnostic.
   * @param ok ok for check
   * @param message message for check
   */
  static void check(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  /** Recognize a literal string.
   * @param s input text
   * @return whether the condition holds
   */
  static boolean quoted(String s) {
    return s.startsWith("'") || s.startsWith("\"");
  }

  /** Decode doubled delimiters inside a character constant.
   * @param s input text
   * @return resulting text
   */
  static String literal(String s) {
    String q = s.substring(0, 1);
    return s.substring(1, s.length() - 1).replace(q + q, q);
  }

  /** Tokenize a logical record, preserving literal case.
   * @param line source or output record
   * @return result of scan
   */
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

  /** One source statement with a local branch label.
   * @param line source or output record
   * @param label label for Stmt
   * @param t source token
   */
  record Stmt(int line, String label, List<String> t) {}

  /** Program unit with pre-indexed local labels. */
  static final class Unit {
    /** Create an empty Unit instance. */
    Unit() {}

    /** Type for Unit. */
    String name = "", type = "";
    /** Formal arguments. */
    List<String> args = new ArrayList<>();
    /** Subprogram for Unit. */
    boolean subprogram;
    /** Last specification statement index. */
    int specEnd;
    /** Code for Unit. */
    List<Stmt> code = new ArrayList<>();
    /** Labels for Unit. */
    Map<String, Integer> labels = new HashMap<>();
  }

  /** A callable alternate or primary entry into a single program unit.
   * @param unit unit for Entry
   * @param name logical name
   * @param args args for Entry
   * @param start start for Entry
   */
  record Entry(Unit unit,String name,List<String> args,int start) {}
  /** Entries for Fortran77. */
  private final Map<String,Entry> entries=new HashMap<>();
  /** Specification statement names. */
  private static final Set<String> SPEC=Set.of("INTEGER","REAL","DOUBLE","LOGICAL","COMPLEX","CHARACTER",
      "DIMENSION","PARAMETER","IMPLICIT","DATA","COMMON","SAVE","EXTERNAL","INTRINSIC","EQUIVALENCE","FORMAT");

  /** Recognized executable operations. */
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
          "VSMCALL","SQLCALL", "CICSCALL",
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
          "FUNCTION",
          "ENTRY");
  /** Initialized for Fortran77. */
  private final Set<String> initialized = new HashSet<>();
  /** Units for Fortran77. */
  private final Map<String, Unit> units = new LinkedHashMap<>();
  /** Guest device adapter. */
  private final Devices io;
  /** Budget for Fortran77. */
  private long budget = 2000000;
  /** Bytes written for Fortran77. */
  private long bytesWritten;
  /** Storage for Fortran77. */
  private int depth, storage;
  /** Main for Fortran77. */
  private String main;
  /** Common for Fortran77. */
  private final Map<String, List<Cell>> common = new HashMap<>();
  /** Saved for Fortran77. */
  private final Map<String, Map<String, Var>> saved = new HashMap<>();
  /** Files for Fortran77. */
  private final Map<Integer, FileUnit> files = new HashMap<>();

  /** Charge the session's operation budget, including loops and array expansion. */
  void tick() {
    check(--budget >= 0 && !Thread.currentThread().isInterrupted(), "FORTRAN execution limit");
  }

  /** Compile fixed-format cards to a checked, reloadable local deck.
   * @param source guest source text
   * @return resulting text
   */
  public static String compile(String source) {
    String out = cards(source);
    new Fortran77(out, null);
    return out;
  }

  /** Join fixed-form cards before statement translation.
   * @param source guest source text
   * @return resulting text
   */
  public static String cards(String source) {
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
    return deck.toString();
  }

  /** Validate all decks again at load time, including manually edited TEXT files.
   * @param deck compiled program text
   * @param io guest device adapter
   */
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
        Matcher fm=Pattern.compile("(?is)^\\s*FORMAT\\s*(\\(.*\\))\\s*$").matcher(parts[2]);
        List<String> t;
        if(parts[2].trim().matches("(?i)EXEC\\s+VSAM\\s+.*")){
          t=List.of("VSMCALL",parts[2].trim().replaceFirst("(?i)^EXEC\\s+VSAM\\s+",""));
        } else if(parts[2].trim().matches("(?i)EXEC\\s+SQL\\s+.*")){
          String sql=parts[2].trim().replaceFirst("(?i)^EXEC\\s+SQL\\s+","");
          t=sql.equalsIgnoreCase("INCLUDE SQLCA")?List.of("INTEGER","SQLCODE"):List.of("SQLCALL",sql);
        } else if(parts[2].trim().startsWith("SQLCALL ")) {
          t=List.of("SQLCALL",parts[2].trim().substring(8));
        } else if(fm.matches()) {
          new F77Format(fm.group(1));
          t=List.of("FORMAT",fm.group(1));
        } else t=scan(parts[2]);
        if (t.isEmpty()) continue;
        String op = t.get(0);
        if (u == null) {
          u = new Unit();
          int k = t.indexOf("FUNCTION");
          boolean sub = op.equals("SUBROUTINE"), fn = k >= 0 && k <= 2 && !t.contains("=");
          int i = fn ? k + 1 : 1;
          u.subprogram=sub||fn;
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
    for(Unit unit:units.values()) {
      check(entries.putIfAbsent(unit.name,new Entry(unit,unit.name,List.copyOf(unit.args),0))==null,"Duplicate entry");
      boolean specification=true;
      for(int i=0;i<unit.code.size();i++) {
        List<String> t=unit.code.get(i).t();
        boolean decl=SPEC.contains(t.get(0));
        if(specification && decl)unit.specEnd=i+1;
        else specification=false;
        if(t.get(0).equals("ENTRY")) {
          check(unit.subprogram && t.size()>=2,"ENTRY only in subprogram");
          String name=t.get(1); List<String> args=new ArrayList<>();
          check(name.matches("[A-Z][A-Z0-9_]*"),"Invalid ENTRY name");
          if(t.size()>2) {
            check(t.get(2).equals("(")&&t.get(t.size()-1).equals(")"),"Invalid ENTRY argument list");
            for(int j=3;j<t.size()-1;j++){
              if((j-3)%2==0){check(t.get(j).matches("[A-Z][A-Z0-9_]*")&&!args.contains(t.get(j)),"Invalid ENTRY dummy");args.add(t.get(j));}
              else check(t.get(j).equals(","),"Invalid ENTRY argument separator");
            }
            check(t.size()==4 || (t.size()-4)%2==1,"Invalid ENTRY arguments");
          }
          check(entries.putIfAbsent(name,new Entry(unit,name,List.copyOf(args),i+1))==null,"Duplicate ENTRY "+name);
        }
      }
    }
  }

  /** Combine independent guest program units, validating the resulting program before LOAD.
   * @param decks compiled program units
   * @return resulting text
   */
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

  /** Execute a fresh instance with independent storage and sequential units.
   * @param deck compiled program text
   * @param io guest device adapter
   * @return computed integer or guest status
   */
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
    /** Guest completion code. */
    final int rc;

    /** Initialize the Stop instance from its supplied state.
     * @param rc guest completion status
     */
    Stop(int rc) {
      this.rc = rc;
    }
  }

  /** Apply I through N integer typing.
   * @param n count or position
   * @return resulting text
   */
  static String implicit(String n) {
    return "IJKLMN".contains(n.substring(0, 1)) ? "INTEGER" : "REAL";
  }

  /** Convert a numeric expression to an integer.
   * @param a first operand
   * @return computed integer or guest status
   */
  static int integer(Object a) {
    return ((Number) a).intValue();
  }

  /** Widen a numeric expression for mathematical operations.
   * @param a first operand
   * @return result of num
   */
  static double num(Object a) {
    return ((Number) a).doubleValue();
  }

  /** Convert a value for list-directed output.
   * @param a first operand
   * @return resulting text
   */
  static String show(Object a) {
    return a instanceof Boolean b ? (b ? "T" : "F") : String.valueOf(a);
  }

  /** A shared scalar storage location. */
  static final class Cell {
    /** Value for Cell. */
    Object value;

    /** Initialize the Cell instance from its supplied state.
     * @param value value for Cell
     */
    Cell(Object value) {
      this.value = value;
    }
  }

  /** Column-major array or scalar, optionally backed by a caller's storage. */
  final class Var {
    /** Type for Var. */
    String type;
    /** Character width. */
    int len = 1;
    /** Data for Var. */
    Cell[] data;
    /** Extents by array dimension. */
    int[] lo = {}, sizes = {};

    /** Initialize the Var instance from its supplied state.
     * @param type type for Var
     */
    Var(String type) {
      this.type = type;
    }

    /** Convert a value at assignment time.
     * @param v value to convert
     * @return result of cast
     */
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

    /** Reserve scalar storage or a bounded array.
     * @param count count for allocate
     */
    void allocate(int count) {
      check(count > 0 && count <= 262144 - storage, "Guest storage limit");
      if (type.equals("CHARACTER")) check((long) count * len <= 4194304, "Character storage limit");
      storage += count;
      data = new Cell[count];
      Object zero =
          cast(type.equals("CHARACTER") ? "" : type.equals("LOGICAL") ? Boolean.FALSE : 0);
      for (int i = 0; i < count; i++) data[i] = new Cell(zero);
    }

    /** Calculate an offset with bounds checking in every dimension.
     * @param args args for index
     * @return computed integer or guest status
     */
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

  /** Connected logical record file. Binary records use portable framed Base64 within a CMS member. */
  final class FileUnit {
    /** Name for FileUnit. */
    final String name; /** Binary for FileUnit. */
    final boolean direct,binary; /** Record length. */
    final int recl;
    /** Lines for FileUnit. */
    final List<String> lines=new ArrayList<>(); /** Current record or edit index. */
    int at; /** Whether records require writeback. */
    boolean dirty;
    /** Initialize the FileUnit instance from its supplied state.
     * @param name logical name
     * @param status status for FileUnit
     * @param direct direct for FileUnit
     * @param binary binary for FileUnit
     * @param recl recl for FileUnit
     */
    FileUnit(String name,String status,boolean direct,boolean binary,int recl) {
      this.name=name;this.direct=direct;this.binary=binary;this.recl=recl;
      check(Set.of("OLD","NEW","UNKNOWN").contains(status),"Unsupported STATUS");
      String old=io.read(name);
      check(old!=null||!status.equals("OLD"),"File missing "+name);
      check(old==null||!status.equals("NEW"),"File exists "+name);
      if(old!=null&&!old.isEmpty()){
        check(old.length()<=4194304,"File size limit");
        if(binary) {
          String[] rows=old.split("\\n",-1);
          check(rows[0].equals(header()),"Unformatted file layout mismatch");
          StringBuilder data=null; int len=-1;
          for(int i=1;i<rows.length;i++){
            String row=rows[i].stripTrailing();
            if(row.isEmpty()&&i==rows.length-1)break;
            if(row.startsWith("R")){
              if(data!=null)finish(len,data);
              len=Integer.parseInt(row.substring(1));data=new StringBuilder();
            } else {
              check(row.startsWith("+")&&data!=null,"Invalid unformatted record");
              data.append(row.substring(1));check(data.length()<=90000,"Binary record limit");
            }
          }
          if(data!=null)finish(len,data);
        } else {
          check(!old.startsWith("ESA390 F77U "), "Unformatted file");
          lines.addAll(Arrays.asList(old.split("\\n",-1)));
          if(direct) for(String row:lines)check(row.length()<=recl,"Direct record too long");
        }
      }
      check(lines.size()<=10000,"File record limit");dirty=old==null;
    }
    /** Process file format metadata.
     * @return resulting text
     */
    String header(){return "ESA390 F77U 1 "+(direct?"D "+recl:"S");}
    /** Complete outstanding file operations.
     * @param len len for finish
     * @param data record buffer
     */
    void finish(int len,StringBuilder data){
      check(len>=-1&&len<=65535 && (len!=-1||direct),"Invalid record length");
      if(len==-1){check(data.length()==0,"Invalid sparse record");lines.add(null);}
      else{
        byte[] raw=Base64.getDecoder().decode(data.toString());
        check(raw.length==len&&(!direct||len==recl),"Invalid unformatted record size");
        lines.add(data.toString());
      }
    }
    /** Publish modified records through the device adapter. */
    void flush(){
      if(!dirty)return;
      String data;
      if(binary){
        StringBuilder b=new StringBuilder(header());
        for(String row:lines){
          if(row==null){b.append("\nR-1");continue;}
          b.append("\nR").append(Base64.getDecoder().decode(row).length);
          for(int i=0;i<row.length();i+=60)b.append("\n+").append(row,i,min(i+60,row.length()));
          check(b.length()<=4194304,"File size limit");
        }
        data=b.toString();
      }else data=String.join("\n",lines);
      check(data.length()<=4194304,"File size limit");
      io.write(name,data);dirty=false;
    }
    /** Fetch a record and handle end of file.
     * @param rec rec for read
     * @return resulting text
     */
    String read(Integer rec){
      if(direct){check(rec!=null&&rec>=1&&rec<=10000,"Direct access needs REC=1..10000");
        check(rec<=lines.size()&&lines.get(rec-1)!=null,"Direct record not found");at=rec;return lines.get(rec-1);}
      check(rec==null,"REC on sequential unit");
      if(at>=lines.size())throw new EndOfFile();
      return lines.get(at++);
    }
    /** Append a record subject to file limits.
     * @param line source or output record
     * @param rec rec for write
     */
    void write(String line,Integer rec){
      if(direct){
        check(rec!=null&&rec>=1&&rec<=10000,"Direct access needs REC=1..10000");
        if(!binary){check(line.length()<=recl,"Direct record too long");line=line+" ".repeat(recl-line.length());}
        check((long)rec*recl<=4194304,"Direct file size limit");
        while(lines.size()<rec)lines.add(binary?null:" ".repeat(recl));
        lines.set(rec-1,line);at=rec;
      }else{
        check(rec==null&&at<10000,"Sequential record limit or REC");
        lines.subList(at,lines.size()).clear();lines.add(line);at++;
      }
      dirty=true;
    }
  }

  /** Distinguish normal EOF from an error in I/O control handling. */
  static final class EndOfFile extends RuntimeException {
    /** Create an empty EndOfFile instance. */
    EndOfFile() {}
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

  /** Complex single-precision value and the arithmetic used by F77 intrinsics.
   * @param re re for Z
   * @param im im for Z
   */
  record Z(double re, double im) {
    /** Promote a real value to the complex plane.
     * @param v value to convert
     * @return result of of
     */
    static Z of(Object v) {
      return v instanceof Z z ? z : new Z(num(v), 0);
    }

    /** Compute a complex product.
     * @param b second operand
     * @return result of times
     */
    Z times(Z b) {
      return new Z(re * b.re - im * b.im, im * b.re + re * b.im);
    }

    /** Compute the principal logarithm.
     * @return result of log z
     */
    Z logZ() {
      return new Z(log(hypot(re, im)), atan2(im, re));
    }

    /** Compute the complex exponential.
     * @return result of exp z
     */
    Z expZ() {
      return new Z(exp(re) * cos(im), exp(re) * sin(im));
    }

    /** Compute a binary operation or comparison.
     * @param op op for op
     * @param b second operand
     * @return result of op
     */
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

    /** Produce a list-directed complex constant.
     * @return resulting text
     */
    public String toString() {
      return "(" + (float) re + "," + (float) im + ")";
    }
  }

  /** Evaluate one binary operator using integer division for integer operands.
   * @param op op for binary
   * @param a first operand
   * @param b second operand
   * @return result of binary
   */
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

  /** A counted DO context with its terminal statement and loop variable.
   * @param first first for Loop
   * @param last last for Loop
   * @param var var for Loop
   * @param end end for Loop
   * @param step step for Loop
   */
  record Loop(int first, int last, Var var, Object end, Object step) {}

  /** One guest program unit activation. */
  final class Frame {
    /** Unit for Frame. */
    final Unit unit;
    /** Entry for Frame. */
    final Entry entry;
    /** Starting for Frame. */
    boolean starting;
    /** Dummy arguments unavailable at this entry. */
    final Set<String> absent = new HashSet<>();
    /** Vars for Frame. */
    Map<String, Var> vars = new HashMap<>();
    /** Types for Frame. */
    final Map<String, String> types = new HashMap<>();
    /** Arguments for Frame. */
    final Set<String> arguments = new HashSet<>();
    /** Loops for Frame. */
    final Deque<Loop> loops = new ArrayDeque<>();
    /** Branches for Frame. */
    final Deque<Boolean> branches = new ArrayDeque<>();
    /** Tokens of the active statement. */
    List<String> ts;
    /** Current statement position. */
    int pos, pc, here;
    /** Io inquiry for Frame. */
    boolean strict,ioInquiry;
    /** Internal for Frame. */
    Var internal;
    /** Statement functions for Frame. */
    final Map<String, List<String>> statementFunctions = new HashMap<>();

    /** Evaluate an inline statement function with local dummy arguments.
     * @param id guest identifier
     * @param values values for inline
     * @return result of inline
     */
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

    /** Initialize the Frame instance from its supplied state.
     * @param unit unit for Frame
     * @param args args for Frame
     */
    Frame(Unit unit,List<Var> args){this(entries.get(unit.name),args);}

    /** Initialize the Frame instance from its supplied state.
     * @param e e for Frame
     * @param args args for Frame
     */
    Frame(Entry e,List<Var> args) {
      check(e!=null,"Missing subprogram");
      entry=e;unit=e.unit;
      check(e.args.size()==args.size(),"Argument count "+e.name);
      for(Entry other:entries.values())if(other.unit==unit)absent.addAll(other.args);
      absent.removeAll(e.args);
      for(int i=0;i<args.size();i++){
        vars.put(e.args.get(i),args.get(i));arguments.add(e.args.get(i));
      }
      if(!unit.type.isEmpty())var(e.name,e.name.equals(unit.name)?unit.type:implicit(e.name));
      starting=e.start>0;
    }

    /** Current token or empty end marker.
     * @return resulting text
     */
    String peek() {
      return pos < ts.size() ? ts.get(pos) : "";
    }

    /** Consume a token.
     * @return resulting text
     */
    String take() {
      check(pos < ts.size(), "Missing operand");
      return ts.get(pos++);
    }

    /** Consume an optional keyword.
     * @param t source token
     * @return whether the condition holds
     */
    boolean eat(String t) {
      if (!peek().equals(t)) return false;
      pos++;
      return true;
    }

    /** Match a required token.
     * @param s input text
     */
    void need(String s) {
      check(eat(s), "Expected " + s + " near " + peek());
    }

    /** Find or declare a scalar.
     * @param name logical name
     * @param type type for var
     * @return result of var
     */
    Var var(String name, String type) {
      check(!absent.contains(name)||starting||pc<=unit.specEnd,"Inactive ENTRY dummy "+name);
      if (!vars.containsKey(name)) {
        check(!strict || type != null, "Undeclared " + name);
        Var v =
            new Var(type == null ? types.getOrDefault(name.substring(0, 1), implicit(name)) : type);
        v.allocate(1);
        vars.put(name, v);
      }
      return vars.get(name);
    }

    /** Read argument expressions through the closing parenthesis.
     * @return result of list
     */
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

    /** Parse one expression with right-associative powers.
     * @param level level for expr
     * @return result of expr
     */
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
        else if (entries.containsKey(t)) v = call(t, actuals());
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

    /** Evaluate numeric, character and conversion intrinsics.
     * @param name logical name
     * @param a first operand
     * @return result of intrinsic
     */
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
          return new String(new byte[] {(byte) x}, java.nio.charset.Charset.forName(esa390.CodePage.name()));
        case "ICHAR":
          return show(first).getBytes(java.nio.charset.Charset.forName(esa390.CodePage.name()))[0] & 255;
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

    /** Bind writable actual variables by reference and expressions by value.
     * @return result of actuals
     */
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

    /** Invoke a guest routine.
     * @param id guest identifier
     * @param args args for call
     * @return result of call
     */
    Object call(String id, List<Var> args) {
      if (!entries.containsKey(id) && id.equals("LSTPUT")) {
        check(args.size() == 3 && args.get(0).type.equals("CHARACTER")
            && args.get(1).type.equals("CHARACTER") && args.get(2).type.equals("INTEGER"), "Invalid LSTPUT arguments");
        String pair = show(args.get(0).data[0].value) + (char)0 + show(args.get(1).data[0].value).stripTrailing();
        args.get(2).data[0].value = Integer.valueOf(io.fortranListCall("lstput", pair));
        return 0;
      }
      if (!entries.containsKey(id) && (id.equals("LSTOPEN") || id.equals("WEBREQ") || id.equals("LSTGET"))) {
        boolean open = id.equals("LSTOPEN");
        check(args.size() == 2 && args.get(0).type.equals("CHARACTER")
            && args.get(1).type.equals(open ? "INTEGER" : "CHARACTER"), "Invalid list arguments");
        String answer = id.equals("WEBREQ") ? esa390.c.WebRequest.call(show(args.get(0).data[0].value)) : io.fortranListCall(open ? "lstopen" : "lstget", show(args.get(0).data[0].value));
        Var dst = args.get(1);
        dst.data[0].value = dst.cast(open ? Integer.valueOf(answer) : answer);
        return 0;
      }
      check(depth++ < 48, "Call depth exceeded");
      int before = storage;
      try {
        return new Frame(entries.get(id), args).execute();
      } finally {
        depth--;
        storage = before;
      }
    }

    /** Declare scalars and arrays with explicit lower bounds.
     * @param kind kind for declare
     */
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

    /** Resolve a branch target within this unit only.
     * @param id guest identifier
     * @return computed integer or guest status
     */
    int label(String id) {
      Integer i = unit.labels.get(Integer.valueOf(id).toString());
      check(i != null, "Undefined label " + id);
      return i;
    }

    /** Locate an ELSE or END IF at the matching nesting level.
     * @param loop loop for matchBlock
     * @param allowElse allow else for matchBlock
     * @return computed integer or guest status
     */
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

    /** Parse one parenthesized I/O control list.
     * @return result of controls
     */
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
        String val;
        if(Set.of("IOSTAT","ERR","END","EXIST","OPENED","NUMBER","NAMED","NAME","NEXTREC").contains(key))val=take();
        else if((key.equals("UNIT")||key.equals("FMT"))&&eat("*"))val="*";
        else if(key.equals("UNIT")&&vars.containsKey(peek())&&vars.get(peek()).type.equals("CHARACTER"))val="@"+take();
        else if(Set.of("UNIT","FMT","FILE","STATUS","FORM","ACCESS","REC","RECL","BLANK").contains(key)){
          // INQUIRE string output variables are handled by the statement-specific parser below.
          if(ioInquiry && !key.equals("UNIT") && !key.equals("FILE"))val=take();
          else val=show(expr(0)).trim();
        }else val=take();
        check(!c.containsKey(key),"Duplicate I/O control "+key);
        c.put(key, val);
      } while (eat(","));
      need(")");
      return c;
    }

    /** Expand lists of scalar or array values, including implied DO lists.
     * @param out out for items
     * @param read read for items
     */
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

    /** One writable READ operand.
     * @param var var for Target
     * @param cell cell for Target
     */
    record Target(Var var, Cell cell) {}

    /** Resolve a FORMAT label or runtime character expression.
     * @param spec spec for format
     * @return result of format
     */
    F77Format format(String spec) {
      if(spec.equals("*"))return null;
      if(spec.startsWith("("))return new F77Format(spec);
      List<String> t=unit.code.get(label(spec)).t;
      check(t.get(0).equals("FORMAT"),"Label is not FORMAT");
      return new F77Format(t.get(1));
    }

    /** Set IOSTAT independently of END or ERR branching.
     * @param ctl ctl for ioAction
     * @param action action for ioAction
     */
    void ioAction(Map<String,String> ctl,Runnable action) {
      Var status=ctl.containsKey("IOSTAT")?var(ctl.get("IOSTAT"),null):null;
      if(status!=null)status.data[0].value=status.cast(0);
      try{action.run();}
      catch(Stop halt){throw halt;}
      catch(RuntimeException err){
        boolean eof=err instanceof EndOfFile;
        if(status!=null)status.data[0].value=status.cast(eof?-1:1);
        String branch=ctl.get(eof?"END":"ERR");
        if(branch!=null)pc=label(branch);
        else if(status==null)throw new IllegalArgumentException(eof?"End of file":err.getMessage(),err);
      }
    }

    /** Read one logical formatted record.
     * @param no no for getRecord
     * @param f field descriptor
     * @param rec rec for getRecord
     * @param index index for getRecord
     * @return resulting text
     */
    String getRecord(int no,FileUnit f,Integer rec,int index) {
      if(internal!=null){if(index!=0)throw new EndOfFile();return show(internal.data[0].value);}
      if(no==5){String line=io.input();if(line==null)throw new EndOfFile();return line;}
      return f.read(rec);
    }

    /** Store a completed record only after the formatted transfer has succeeded.
     * @param no no for putRecords
     * @param f field descriptor
     * @param rec rec for putRecords
     * @param rows rows for putRecords
     */
    void putRecords(int no,FileUnit f,Integer rec,List<String> rows) {
      check((internal==null&&(f==null||!f.direct))||rows.size()==1,"Multiple records on direct or scalar internal unit");
      for(String row:rows){
        check(row.length()<=65535&&(bytesWritten+=row.length()+1)<=4194304,"Output quota");
        if(internal!=null){check(row.length()<=internal.len,"Internal record too short");internal.data[0].value=internal.cast(row);}
        else if(no==6)io.print(row);
        else f.write(row,rec);
      }
    }
    /** Replace record columns, including positioning backwards.
     * @param line source or output record
     * @param col col for writeColumns
     * @param text input text
     */
    void writeColumns(StringBuilder line,int col,String text){
      check(col>=0&&col+text.length()<=65535,"Record too long");
      if(col>line.length())line.append(" ".repeat(col-line.length()));
      int end=col+text.length();
      if(end>line.length())line.append(" ".repeat(end-line.length()));
      line.replace(col,end,text);
    }

    /** Encode typed values to big-endian logical unformatted records.
     * @param values values for pack
     * @return encoded byte sequence
     */
    byte[] pack(List<Object> values){
      try{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(buf);
        for(Object v:values){
          if(v instanceof Integer i)d.writeInt(i);
          else if(v instanceof Float f)d.writeFloat(f);
          else if(v instanceof Double f)d.writeDouble(f);
          else if(v instanceof Boolean b)d.writeInt(b?1:0);
          else if(v instanceof Z z){d.writeFloat((float)z.re);d.writeFloat((float)z.im);}
          else if(v instanceof String t){
            byte[] data=t.getBytes(StandardCharsets.ISO_8859_1);
            check(new String(data,StandardCharsets.ISO_8859_1).equals(t),"Character outside unformatted code page");
            d.write(data);
          }else throw new IllegalArgumentException("Invalid unformatted value");
          check(buf.size()<=65535,"Unformatted record limit");
        }
        return buf.toByteArray();
      }catch(IOException e){throw new IllegalArgumentException(e);}
    }

    /** Decode according to the receiving variable declarations, without partial assignment.
     * @param raw raw for unpack
     * @param values values for unpack
     */
    void unpack(byte[] raw,List<Object> values) {
      ByteBuffer b=ByteBuffer.wrap(raw);
      List<Object> decoded=new ArrayList<>();
      for(Object o:values){
        Target t=(Target)o; Var v=t.var;
        Object x=switch(v.type){
          case "INTEGER" -> b.getInt();
          case "REAL" -> b.getFloat();
          case "DOUBLE" -> b.getDouble();
          case "LOGICAL" -> b.getInt()!=0;
          case "COMPLEX" -> new Z(b.getFloat(),b.getFloat());
          case "CHARACTER" -> {byte[] chars=new byte[v.len];b.get(chars);yield new String(chars,StandardCharsets.ISO_8859_1);}
          default -> throw new IllegalArgumentException("Invalid unformatted type");
        };
        decoded.add(v.cast(x));
      }
      for(int i=0;i<decoded.size();i++)((Target)values.get(i)).cell.value=decoded.get(i);
    }

    /** A component of a complex formatted input item.
     * @param target target for Part
     * @param component component for Part
     */
    record Part(Target target,int component) {}
    /** Expand the formatted I/O item list.
     * @param values values for formatItems
     * @param read read for formatItems
     * @return result of format items
     */
    List<Object> formatItems(List<Object> values,boolean read){
      List<Object> out=new ArrayList<>();
      for(Object x:values){
        if(!read&&x instanceof Z z){out.add(z.re);out.add(z.im);}
        else if(read&&((Target)x).var.type.equals("COMPLEX")){
          out.add(new Part((Target)x,0));out.add(new Part((Target)x,1));
        }else out.add(x);
      }
      return out;
    }

    /** Formatted and list-directed transfers, including tabs, record boundaries and reversion.
     * @param no no for formatted
     * @param f field descriptor
     * @param rec rec for formatted
     * @param spec spec for formatted
     * @param values values for formatted
     * @param read read for formatted
     * @param zeroBlank zero blank for formatted
     */
    void formatted(int no,FileUnit f,Integer rec,String spec,List<Object> values,boolean read,boolean zeroBlank){
      F77Format fmt=format(spec);
      if(fmt==null){
        check(f==null||!f.direct,"List-directed direct I/O is not allowed");
        if(!read){putRecords(no,f,rec,List.of(String.join(" ",values.stream().map(Fortran77::show).toList())));return;}
        int index=0,record=0;
        while(index<values.size()){
          tick();String line=getRecord(no,f,rec,record++);
          Matcher m=Pattern.compile("'(?:''|[^'])*'|\"[^\"]*\"|[^,\\s]+").matcher(line);
          while(m.find()&&index<values.size()){
            Target t=(Target)values.get(index++);String text=m.group();
            Object value=switch(t.var.type){
              case "CHARACTER" -> quoted(text)?literal(text):text;
              case "INTEGER" -> Integer.valueOf(text);
              case "LOGICAL" -> text.toUpperCase(Locale.ROOT).replace(".","").startsWith("T");
              default -> Double.valueOf(text.toUpperCase(Locale.ROOT).replace('D','E'));
            };
            t.cell.value=t.var.cast(value);
          }
        }
        return;
      }
      List<Object> items=formatItems(values,read);
      int i=0,ip=0,col=0,scale=0,record=0,cycle=0;
      boolean plus=false,bz=zeroBlank;
      String input=read?getRecord(no,f,rec,record++):"";
      StringBuilder line=new StringBuilder();
      List<String> rows=new ArrayList<>();
      while(true){
        tick();
        if(ip>=fmt.edits.size()){
          if(i>=items.size())break;
          check(i>cycle,"FORMAT reversion without a data descriptor");
          check(internal==null&&(f==null||!f.direct),"FORMAT reversion exceeds single record");
          if(read)input=getRecord(no,f,rec,record++);
          else{rows.add(line.toString());line.setLength(0);}
          col=0;ip=fmt.reversion;cycle=i;
        }
        F77Format.Edit e=fmt.edits.get(ip++);String k=e.kind();
        if(e.data()){
          if(i>=items.size())break;
          Object item=items.get(i++);
          if(read){
            Target t=item instanceof Part part?part.target:(Target)item;
            int w=e.width()==0?t.var.len:e.width();
            String raw=(col<input.length()?input.substring(col,min(input.length(),col+w)):"");
            raw+=" ".repeat(w-raw.length());col+=w;
            Object decoded=F77Format.input(e,raw,item instanceof Part?"REAL":t.var.type,t.var.len,scale,bz);
            if(item instanceof Part part){
              Z z=Z.of(t.cell.value);t.cell.value=new Z(part.component==0?num(decoded):z.re,part.component==1?num(decoded):z.im);
            }else t.cell.value=t.var.cast(decoded);
          }else{
            String text=F77Format.output(e,item,scale,plus);writeColumns(line,col,text);col+=text.length();
          }
        }else switch(k){
          case ":" -> {if(i>=items.size()){if(!read)putRecords(no,f,rec,appendRecord(rows,line));return;}}
          case "/" -> {
            check(internal==null&&(f==null||!f.direct),"Slash exceeds single record");
            if(read)input=getRecord(no,f,rec,record++);else{rows.add(line.toString());line.setLength(0);}
            col=0;
          }
          case "X","TR" -> col+=e.width();
          case "T" -> col=e.width()-1;
          case "TL" -> col=max(0,col-e.width());
          case "P" -> scale=e.width();
          case "SP" -> plus=true;
          case "SS","S" -> plus=false;
          case "BN" -> bz=false;
          case "BZ" -> bz=true;
          case "TEXT" -> {
            check(!read,"Literal FORMAT descriptor is output only");
            writeColumns(line,col,e.text());col+=e.text().length();
          }
          default -> throw new IllegalArgumentException("Unknown FORMAT "+k);
        }
        check(col<=65535&&rows.size()<10000,"Formatted record limit");
      }
      if(!read)putRecords(no,f,rec,appendRecord(rows,line));
    }
    /** Add a record to the current output transfer.
     * @param rows rows for appendRecord
     * @param line source or output record
     * @return result of append record
     */
    List<String> appendRecord(List<String> rows,StringBuilder line){rows.add(line.toString());return rows;}

    /** Parse I/O controls and dispatch the selected record mode.
     * @param op op for transfer
     */
    void transfer(String op) {
      boolean read=op.equals("READ");Map<String,String> ctl;
      if(op.equals("PRINT")||read&&!peek().equals("(")){
        String f=take();ctl=Map.of("UNIT","*","FMT",quoted(f)?literal(f):f);eat(",");
      }else ctl=controls();
      ioAction(ctl,()->{
        String device=ctl.get("UNIT");check(device!=null,"Missing UNIT");
        internal=device.startsWith("@")?vars.get(device.substring(1)):null;
        int no=internal!=null?-1:device.equals("*")?(read?5:6):Integer.parseInt(device);
        FileUnit file=files.get(no);
        check(internal!=null||file!=null||no==(read?5:6),"Unit not connected");
        Integer rec=ctl.containsKey("REC")?Integer.valueOf(ctl.get("REC")):null;
        boolean binary=!ctl.containsKey("FMT");
        check(file==null?!binary&&rec==null:binary==file.binary&&file.direct==(rec!=null),"I/O form or access mismatch");
        List<Object> values=new ArrayList<>();if(!peek().isEmpty())items(values,read);
        if(binary){
          if(read)unpack(Base64.getDecoder().decode(file.read(rec)),values);
          else{
            byte[] raw=pack(values);
            if(file.direct){check(raw.length<=file.recl,"Direct record too long");raw=Arrays.copyOf(raw,file.recl);}
            check((bytesWritten+=raw.length)<=4194304,"Output quota");
            file.write(Base64.getEncoder().encodeToString(raw),rec);
          }
        }else formatted(no,file,rec,ctl.get("FMT"),values,read,false);
      });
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
        case "CONTINUE", "ENTRY", "FORMAT", "EXTERNAL", "INTRINSIC":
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
            if (previous != null) for(var item:previous.entrySet())
              if(!arguments.contains(item.getKey()))vars.put(item.getKey(),item.getValue());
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
            ioInquiry=true;
            Map<String,String> opts;
            try{opts=controls();}finally{ioInquiry=false;}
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
                    case "ACCESS" -> files.containsKey(no)&&files.get(no).direct?"DIRECT":"SEQUENTIAL";
                    case "FORM" -> files.containsKey(no)&&files.get(no).binary?"UNFORMATTED":"FORMATTED";
                    case "RECL" -> files.containsKey(no)?files.get(no).recl:0;
                    case "NEXTREC" -> files.containsKey(no)&&files.get(no).direct?files.get(no).at+1:0;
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
            ioAction(c,()->{
              check(no>=0&&files.size()<32&&no!=5&&no!=6&&!files.containsKey(no),"Invalid or connected unit");
              String access=c.getOrDefault("ACCESS","SEQUENTIAL").toUpperCase(Locale.ROOT);
              boolean direct=access.equals("DIRECT");
              check(direct||access.equals("SEQUENTIAL"),"Invalid ACCESS");
              String form=c.getOrDefault("FORM",direct?"UNFORMATTED":"FORMATTED").toUpperCase(Locale.ROOT);
              boolean binary=form.equals("UNFORMATTED");
              check(binary||form.equals("FORMATTED"),"Invalid FORM");
              int recl=Integer.parseInt(c.getOrDefault("RECL","0"));
              check(direct?recl>=1&&recl<=65535:recl==0,"Direct RECL required; no sequential RECL");
              String member=c.getOrDefault("FILE","FT"+no+" DATA A").trim().toUpperCase(Locale.ROOT)
                 .replace('.',' ').replaceAll("\\s+"," ");
              if(member.split(" ").length==2)member+=" A";
              check(member.matches("[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]"),"Expected CMS file name, type and mode");
              for(FileUnit f:files.values())check(!f.name.equals(member),"File already connected");
              files.put(no,new FileUnit(member,c.getOrDefault("STATUS","UNKNOWN").toUpperCase(Locale.ROOT),direct,binary,recl));
            });
            return;
          }
        case "CLOSE", "REWIND", "BACKSPACE", "ENDFILE":
          {
            Map<String,String> c=peek().equals("(")?controls():Map.of("UNIT",show(expr(0)));
            int no=Integer.parseInt(c.get("UNIT"));
            ioAction(c,()->{
              FileUnit f=files.get(no);check(f!=null,"Unit not open");
              if(op.equals("CLOSE")){f.flush();files.remove(no);}
              else {
                check(!f.direct,"Positioning only on sequential unit");
                if(op.equals("REWIND"))f.at=0;
                else if(op.equals("BACKSPACE"))f.at=max(0,f.at-1);
                else {f.lines.subList(f.at,f.lines.size()).clear();f.dirty=true;}
              }
            });
            return;
          }
        case "PRINT", "READ", "WRITE":
          try {
            transfer(op);
          } finally {
            internal = null;
          }
          return;
        case "VSMCALL": {
          String sql=take();
          int code=esa390.dasd.Keyed.current().execute(sql,id->show(vars.get(id).data[0].value).stripTrailing(),
            (id,value)->{Var v=vars.get(id);v.data[0].value=v.cast(v.type.equals("CHARACTER")?value:Double.valueOf(value));});
          Var status=vars.get("VSAMRC");
          check(status!=null,"Declare INTEGER VSAMRC");
          status.data[0].value=Integer.valueOf(code);return;
        }
        case "SQLCALL": {
          String sql=take();
          int code=esa390.sql.Sql.current().execute(sql,id->show(vars.get(id).data[0].value).stripTrailing(),
            (id,value)->{Var v=vars.get(id);v.data[0].value=v.cast(v.type.equals("CHARACTER")?value:Double.valueOf(value));});
          Var status=vars.get("SQLCODE");
          check(status!=null,"Declare INTEGER SQLCODE");
          status.data[0].value=Integer.valueOf(code);return;
        }
        case "CICSCALL": {
          int site = Integer.parseInt(take());
          int rc = io.cics(site, id -> {
            Var v = vars.get(id);
            check(v != null && v.lo.length == 0, "Expected declared scalar " + id);
            return show(v.data[0].value);
          }, (id, value) -> {
            Var v = vars.get(id);
            v.data[0].value = v.cast(v.type.equals("CHARACTER") ? value : Integer.valueOf(value));
          });
          if (rc != 0) throw new Stop(rc);
          return;
        }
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

    /** Dispatch statements and advance shared DO termination labels.
     * @return result of execute
     */
    Object execute() {
      while (pc < unit.code.size()) {
        if(starting && pc>=unit.specEnd){pc=entry.start; starting=false;}
        if(pc>=unit.code.size())break;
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
      return unit.type.isEmpty() ? 0 : vars.get(entry.name).data[0].value;
    }
  }
}
