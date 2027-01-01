// COBOL.md — first level of a checked COBOL-72 guest compiler and interpreter.
package esa390.cobol;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.function.Function;

/** A bounded, independent COBOL-72 interpreter. TEXT is a portable ESA390 deck. */
public final class Cobol72 {
    /** Create an empty Cobol72 instance. */
    public Cobol72() {}

    /** Marks a COBOL deck, not native machine code. */
    public static final String MAGIC = "ESA390 COBOL72 1\n";
    /** Per-invocation terminal adapter. Null input represents EOF. */
    public interface Devices {
    /** Open an interactive CMS list or read a public result key.
     * @param action lstopen, lstput or lstget
     * @param key panel name or result selector
     * @return decimal status for open, text for get
     */
    default String listCall(String action, String key) {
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
        /** Read the next console record.
         * @return resulting text
         */
        String input();
        /** Send a line to the guest spool.
         * @param line source or output record
         */
        void print(String line);
        /** Resolve one logical guest assignment and check output authorization.
         * @param assignment assignment for resolve
         * @param output output for resolve
         * @return resulting text
         */
        default String resolve(String assignment, boolean output) { throw new UnsupportedOperationException("No file adapter"); }
        /** Read a logical file as LF-separated records; null means missing.
         * @param id guest identifier
         * @return resulting text
         */
        default String read(String id) { throw new UnsupportedOperationException("No file adapter"); }
        /** Commit a sequential output member, subject to guest disk protection.
         * @param id guest identifier
         * @param records records for write
         */
        default void write(String id, String records) { throw new UnsupportedOperationException("No file adapter"); }
        /** Resolve an authorized, already compiled guest TEXT deck by its logical name.
         * @param name logical name
         * @return resulting text
         */
        default String program(String name) { return null; }
    }
    /** Recognized procedure verbs. */
    private static final Set<String> VERBS = Set.of("VSMCALL","SQLCALL","CICSCALL","MOVE","DISPLAY","ACCEPT","ADD","SUBTRACT",
        "MULTIPLY","DIVIDE","COMPUTE","IF","PERFORM","GO","STOP","OPEN","READ","WRITE","CLOSE","SET","CALL","GOBACK","EXIT");
    /** COBOL lexical pattern. */
    private static final Pattern TOKEN = Pattern.compile("'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|[+-]?\\d+(?:\\.\\d+)?|[A-Za-z][A-Za-z0-9-]*|>=|<=|<>|[.,()=<>+*/$-]");
    /** Instruction limit per run unit. */
    private static final int MAX_SOURCE = 262144, MAX_FIELDS = 1024, MAX_STEPS = 100000;

    /** Reject invalid guest input with a diagnostic.
     * @param ok ok for check
     * @param message message for check
     */
    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException("COBOL72: " + message);
    }
    /** Identify a delimited literal token.
     * @param x x for quoted
     * @return whether the condition holds
     */
    private static boolean quoted(String x) { return x.startsWith("'") || x.startsWith("\""); }
    /** Recognize or consume a numeric token.
     * @param x x for number
     * @return whether the condition holds
     */
    private static boolean number(String x) { return x.matches("[+-]?\\d+(?:\\.\\d+)?"); }
    /** Remove literal delimiters and unescape doubled quotes.
     * @param x x for unquote
     * @return resulting text
     */
    private static String unquote(String x) {
        String q=x.substring(0,1); return x.substring(1,x.length()-1).replace(q+q,q);
    }
    /** Remove COBOL sequence numbers, indicators and comment cards.
     * @param source guest source text
     * @return resulting text
     */
    public static String normalize(String source) {
        check(source != null && source.length() <= MAX_SOURCE, "source limit");
        StringBuilder out = new StringBuilder();
        for (String line : source.split("\\R",-1)) {
            // Fixed format: columns 1-6 numeric/blank, column 7 indicator.
            if (line.length() >= 7 && line.substring(0,6).matches("[ 0-9]{6}") &&
                " */D-".indexOf(line.charAt(6)) >= 0) {
                char indicator = line.charAt(6);
                if (indicator=='*' || indicator=='/' || indicator=='D') continue;
                check(indicator!='-', "continuation indicator not supported; continue at a token boundary");
                line = line.substring(7,Math.min(72,line.length()));
            }
            if (line.stripLeading().startsWith("*>")) continue;
            out.append(line).append('\n');
        }
        return out.toString();
    }
    /** Split source into tokens while retaining literal case.
     * @param source guest source text
     * @return result of tokenize
     */
    private static List<String> tokenize(String source) {
        List<String> a = new ArrayList<>();
        Matcher m = TOKEN.matcher(source); int end=0;
        while(m.find()) {
            check(source.substring(end,m.start()).isBlank(),"invalid source near "+source.substring(end,m.start()));
            String x=m.group();
            if(x.equals(".")&&m.end()<source.length()&&!Character.isWhitespace(source.charAt(m.end())))x="~.";
            a.add(quoted(x)?x:x.toUpperCase(Locale.ROOT)); end=m.end();
        }
        check(source.substring(end).isBlank(),"invalid trailing source"); a.add("<EOF>"); return a;
    }
    /** Parse source without COPY resolution.
     * @param source guest source text
     * @return resulting text
     */
    public static String compile(String source) { return compile(source,null); }
    /** Expand authorized COPY members before validating and storing a self-contained deck.
     * @param source guest source text
     * @param copies COPY member resolver
     * @return resulting text
     */
    public static String compile(String source,Function<String,String> copies) {
        String text=esa390.sql.Embedded.translate(expand(normalize(source),copies,new LinkedHashSet<>()),"COBOL");
        new Parser(text).program();return MAGIC+text;
    }
    /** Resolve nested COPY members and detect cycles.
     * @param source guest source text
     * @param copies COPY member resolver
     * @param active active for expand
     * @return resulting text
     */
    private static String expand(String source,Function<String,String> copies,Set<String> active) {
        Matcher m=TOKEN.matcher(source);StringBuilder out=new StringBuilder();int previous=0;
        while(m.find()){
            if(!m.group().equalsIgnoreCase("COPY"))continue;
            int start=m.start(),end=m.end();
            check(m.find()&&source.substring(end,m.start()).isBlank(),"COPY member expected");
            String member=m.group();
            member=(quoted(member)?unquote(member):member).toUpperCase(Locale.ROOT);
            check(member.matches("[A-Z0-9@$#]{1,8}"),"invalid COPY member name");
            end=m.end();
            check(m.find()&&m.group().equals(".")&&source.substring(end,m.start()).isBlank(),"COPY member. expected");
            check(copies!=null,"COPY requires a member resolver");
            check(active.size()<16&&active.add(member),"recursive or deeply nested COPY "+member);
            try{
                String body=copies.apply(member);check(body!=null,"missing COPY member "+member);
                String expanded=expand(normalize(body),copies,active);
                out.append(source,previous,start).append(' ').append(expanded).append('\n');
                check(out.length()<=MAX_SOURCE,"expanded COPY source limit");
            }finally{active.remove(member);}
            previous=m.end();
        }
        out.append(source,previous,source.length());check(out.length()<=MAX_SOURCE,"expanded COPY source limit");
        return out.toString();
    }
    /** Validate a single deck when loading, even if the guest edited it.
     * @param deck compiled program text
     * @return resulting text
     */
    public static String load(String deck) {
        check(deck!=null && deck.startsWith(MAGIC) && deck.length()<=MAX_SOURCE+MAGIC.length()+1,"invalid COBOL TEXT");
        new Parser(deck.substring(MAGIC.length())).program(); return deck;
    }
    /** Execute a fresh working-storage instance; returns 0 on STOP RUN.
     * @param deck compiled program text
     * @param devices devices for run
     * @return computed integer or guest status
     */
    public static int run(String deck, Devices devices) {
        load(deck);
        Program p=new Parser(deck.substring(MAGIC.length())).program();
        check(p.using.isEmpty(),"main program cannot require linkage parameters");
        RunContext ctx=new RunContext(devices);Machine main=ctx.create(p);
        try{return main.execute(List.of());}catch(Halt h){return h.rc;}
    }

    /** Physical representation of a COBOL data item. */
    private enum Usage { /** External decimal characters. */
    DISPLAY, /** Signed binary representation. */
    BINARY, /** Packed decimal with sign nibble. */
    PACKED }

    /** Parsed PICTURE and its numeric or character storage constraints.
     * @param digits digits for Picture
     * @param scale scale for Picture
     * @param width field width
     * @param signed signed for Picture
     * @param numeric numeric for Picture
     * @param usage usage for Picture
     * @param edit edit for Picture
     */
    private record Picture(int digits,int scale,int width,boolean signed,boolean numeric,Usage usage,String edit) {
        /** Select the internal numeric encoding.
         * @param u u for representation
         * @return result of representation
         */
        Picture representation(Usage u) {
            check(u==Usage.DISPLAY||numeric&&edit==null,"COMP/COMP-3 requires an unedited numeric picture");
            check(u!=Usage.BINARY||digits<=18,"COMP supports 1–18 decimal digits");
            return new Picture(digits,scale,width,signed,numeric,u,edit);
        }
        /** Calculate the byte extent of one occurrence.
         * @return computed integer or guest status
         */
        int storageWidth(){
            return switch(usage){
                case BINARY->digits<=4?2:digits<=9?4:8;
                case PACKED->(digits+2)/2;
                case DISPLAY->width+(numeric&&signed&&edit==null?1:0);
            };
        }
        /** Write the converted value into guest storage.
         * @param value value for store
         * @return result of store
         */
        Object store(Object value) {
            if (!numeric) {
                String s=render(value);
                return (s+" ".repeat(width)).substring(0,width);
            }
            BigDecimal n=decimal(value).setScale(scale,RoundingMode.DOWN);
            n=n.remainder(BigDecimal.TEN.pow(digits-scale));
            if(!signed) n=n.abs();
            return n;
        }
        /** Extract the unscaled decimal digits.
         * @param n count or position
         * @return resulting text
         */
        String digits(BigDecimal n){
            String d=n.abs().movePointRight(scale).toBigInteger().toString();
            return "0".repeat(Math.max(0,digits-d.length()))+d;
        }
        /** Format a field for DISPLAY.
         * @param value value for display
         * @return resulting text
         */
        String display(Object value) {
            if(!numeric) return value.toString();
            BigDecimal n=(BigDecimal)value;
            if(edit==null)return (signed?(n.signum()<0?"-":"+"):"")+digits(n);
            return edited(n);
        }
        /** Apply the numeric editing picture.
         * @param n count or position
         * @return resulting text
         */
        String edited(BigDecimal n){
            String ds=digits(n);int at=0;boolean significant=false,fraction=false;
            if(n.signum()==0&&edit.matches("[Z,]+(?:\\.Z+)?"))return " ".repeat(edit.length());
            if(n.signum()==0&&edit.matches("[*,]+(?:\\.\\*+)?"))return edit.replaceAll("[^.]","*");
            char fill=edit.indexOf('*')>=0?'*':' ';
            StringBuilder out=new StringBuilder();
            for(int i=0;i<edit.length();i++){
                char c=edit.charAt(i);
                if(c=='9'||c=='Z'||c=='*'){
                    char d=ds.charAt(at++);
                    if(d!='0'||c=='9'||fraction)significant=true;
                    out.append(significant?d:fill);
                }else if(c=='.'){out.append('.');fraction=true;significant=true;}
                else if(c==',')out.append(significant?',':fill);
                else if(c=='B')out.append(' ');
                else if(c=='+'||c=='-')out.append(n.signum()<0?'-':c=='+'?'+':' ');
                else if(c=='C'||c=='D'){out.append(n.signum()<0?edit.substring(i,i+2):"  ");i++;}
                else out.append(c);
            }
            return out.toString();
        }
        /** Convert a value to its physical field representation.
         * @param value value for encode
         * @return encoded byte sequence
         */
        byte[] encode(Object value){
            Object v=store(value);
            if(usage==Usage.DISPLAY)return bytes(display(v));
            BigDecimal n=(BigDecimal)v;
            if(usage==Usage.BINARY){
                byte[] result=new byte[storageWidth()];long x=n.movePointRight(scale).longValueExact();
                for(int i=result.length-1;i>=0;i--){result[i]=(byte)x;x>>=8;}
                return result;
            }
            String ds=digits(n);
            int length=storageWidth(),pad=length*2-digits-1;
            byte[] result=new byte[length];
            for(int k=0;k<digits;k++){
                int pos=k+pad,num=ds.charAt(k)-'0';
                if((pos&1)==0)result[pos/2]=(byte)(num<<4);else result[pos/2]|=(byte)num;
            }
            result[length-1]|=(byte)(signed?(n.signum()<0?0xD:0xC):0xF);
            return result;
        }
        /** Recover a logical value from field bytes.
         * @param data record buffer
         * @return result of decode
         */
        Object decode(byte[] data){
            if(usage==Usage.BINARY){
                BigInteger v=signed?new BigInteger(data):new BigInteger(1,data);
                return new BigDecimal(v,scale);
            }
            if(usage==Usage.PACKED){
                int sign=data[data.length-1]&15;
                check(sign==0xC||sign==0xD||sign==0xF,"invalid packed-decimal sign");
                check(signed||sign!=0xD,"negative unsigned packed decimal");
                int pad=data.length*2-digits-1;
                check(pad==0||((data[0]>>>4)&15)==0,"invalid packed-decimal pad");
                StringBuilder n=new StringBuilder();
                for(int k=0;k<digits;k++){
                    int p=k+pad,d=(data[p/2]>>((p&1)==0?4:0))&15;
                    check(d<=9,"invalid packed-decimal digit");n.append(d);
                }
                return new BigDecimal(new BigInteger((sign==0xD?"-":"")+n),scale);
            }
            String text=new String(data,StandardCharsets.ISO_8859_1);
            if(!numeric)return text;
            if(edit==null){
                check(text.matches(signed?"[+-][0-9]{"+digits+"}":"[0-9]{"+digits+"}"),"invalid numeric DISPLAY data");
                return new BigDecimal(text).movePointLeft(scale);
            }
            // De-edit the numeric digit positions. Validate the rest by reformatting.
            StringBuilder n=new StringBuilder();boolean neg=false;
            for(int i=0;i<edit.length();i++){
                char c=edit.charAt(i),d=text.charAt(i);
                if(c=='9'||c=='Z'||c=='*'){
                    check(d>='0'&&d<='9'||c!='9'&&(d==' '||d=='*'),"invalid edited numeric digit");
                    n.append(d==' '||d=='*'?'0':d);
                }else if(c=='+'||c=='-'){if(d=='-')neg=true;}
                else if(c=='C'||c=='D'){if(d==c)neg=true;i++;}
            }
            BigDecimal v=new BigDecimal(new BigInteger((neg?"-":"")+n),scale);
            check(edited(v).equals(text),"invalid numeric-edited data");
            return v;
        }
    }
    /** Convert a guest operand to decimal arithmetic.
     * @param x x for decimal
     * @return result of decimal
     */
    private static BigDecimal decimal(Object x) {
        try { return x instanceof BigDecimal d ? d : new BigDecimal(x.toString().trim()); }
        catch(NumberFormatException e) { throw new IllegalArgumentException("COBOL72: numeric operand expected"); }
    }
    /** Produce text for a guest value.
     * @param x x for render
     * @return resulting text
     */
    private static String render(Object x) {
        return x instanceof BigDecimal d ? d.stripTrailingZeros().toPlainString():String.valueOf(x);
    }
    /** All DISPLAY storage is byte-addressed. Latin-1 is the guest text bridge,
     * not a claim of native EBCDIC data-set encoding.
     * @param text input text
     * @return encoded byte sequence
     */
    private static byte[] bytes(String text) {
        byte[] b=text.getBytes(StandardCharsets.ISO_8859_1);
        check(new String(b,StandardCharsets.ISO_8859_1).equals(text),"non-Latin-1 text");
        return b;
    }
    /** One item in the COBOL data hierarchy. */
    private static final class Field {
        /** Name for Field. */
        final String name;
        /** Occurs for Field. */
        final int level, occurs;
        /** Table for Field. */
        final boolean table;
        /** Overlay for Field. */
        final Field parent, overlay;
        /** Pic for Field. */
        final Picture pic;
        /** Initial for Field. */
        final Object initial;
        /** Children for Field. */
        final List<Field> children=new ArrayList<>();
        /** Total for Field. */
        int offset, size, total;
        /** Initialize the Field instance from its supplied state.
         * @param name logical name
         * @param level level for Field
         * @param occurs occurs for Field
         * @param table table for Field
         * @param parent parent for Field
         * @param overlay overlay for Field
         * @param pic pic for Field
         * @param initial initial for Field
         */
        Field(String name,int level,int occurs,boolean table,Field parent,Field overlay,Picture pic,Object initial) {
            this.name=name;this.level=level;this.occurs=occurs;this.table=table;this.parent=parent;
            this.overlay=overlay;this.pic=pic;this.initial=initial;
        }
        /** Collect enclosing OCCURS dimensions in address order.
         * @return result of dimensions
         */
        List<Field> dimensions() {
            List<Field> dims=new ArrayList<>();
            for(Field f=this;f!=null;f=f.parent)if(f.table)dims.add(0,f);
            return dims;
        }
        /** Locate the outermost storage item.
         * @return result of root
         */
        Field root(){Field f=this;while(f.parent!=null)f=f.parent;return f;}
        /** Determine whether the field has subordinate items.
         * @return whether the condition holds
         */
        boolean group(){return pic==null;}
        /** Check record compatibility with sequential text I/O.
         * @return whether the condition holds
         */
        boolean textRecord(){return group()?children.stream().allMatch(Field::textRecord):pic.usage==Usage.DISPLAY;}
        /** Calculate the byte extent of one occurrence.
         * @return computed integer or guest status
         */
        int storageWidth(){return group()?size:pic.storageWidth();}
    }
    /** A field with deferred subscript expressions.
     * @param field field for Ref
     * @param indices indices for Ref
     */
    private record Ref(Field field,List<Expr> indices) {
        /** Evaluate subscripts and compute a bounded byte offset.
         * @param m active guest machine
         * @return computed integer or guest status
         */
        int offset(Machine m){
            int o=field.offset;List<Field> dims=field.dimensions();
            for(int j=0;j<dims.size();j++){
                int k=decimal(indices.get(j).get(m)).intValueExact();
                Field d=dims.get(j);check(k>=1&&k<=d.occurs,"subscript out of range: "+d.name);
                o+=(k-1)*d.size;
            }
            return o;
        }
    }
    /** Inclusive endpoints of a condition value.
     * @param low low for Range
     * @param high high for Range
     */
    private record Range(Object low,Object high) {}
    /** A level-88 name and its accepted values.
     * @param field field for Condition
     * @param ranges ranges for Condition
     */
    private record Condition(Field field,List<Range> ranges) {}
    /** A condition bound to a concrete field reference.
     * @param condition condition for CondRef
     * @param ref ref for CondRef
     */
    private record CondRef(Condition condition,Ref ref) {}
    /** A bounded slice of guest memory.
     * @param data record buffer
     * @param offset starting byte position
     * @param length extent in bytes
     */
    private record Address(byte[] data,int offset,int length) {
        /** Copy the argument bytes for BY CONTENT.
         * @return result of content
         */
        Address content(){return new Address(Arrays.copyOfRange(data,offset,offset+length),0,length);}
    }
    /** A call operand and its passing mode.
     * @param ref ref for CallArg
     * @param content content for CallArg
     */
    private record CallArg(Ref ref,boolean content) {}
    /** Compare arithmetic or padded character operands.
     * @param a first operand
     * @param b second operand
     * @return computed integer or guest status
     */
    private static int compare(Object a,Object b){
        return a instanceof BigDecimal&&b instanceof BigDecimal?decimal(a).compareTo(decimal(b)):
            render(a).stripTrailing().compareTo(render(b).stripTrailing());
    }
    /** Maximum storage allocation in bytes. */
    private static final int MAX_STORAGE=1024*1024;
    /** Assign offsets and validate the storage extent.
     * @param siblings siblings for layout
     * @param base base for layout
     * @return computed integer or guest status
     */
    private static int layout(List<Field> siblings,int base){
        int next=base;
        for(Field f:siblings){
            f.offset=f.overlay==null?next:f.overlay.offset;
            if(f.group()){
                check(!f.children.isEmpty(),"empty group "+f.name);
                f.size=layout(f.children,f.offset)-f.offset;
            }else{
                check(f.children.isEmpty(),"elementary field has children "+f.name);
                f.size=f.storageWidth();
            }
            long total=(long)f.size*f.occurs;
            check(total<=MAX_STORAGE&&f.offset+total<=MAX_STORAGE,"working storage limit");
            f.total=(int)total;
            if(f.overlay!=null)check(f.total<=f.overlay.total,"REDEFINES exceeds original "+f.name);
            else next=f.offset+f.total;
        }
        return next;
    }
    /** An expression evaluated against a running program. */
    @FunctionalInterface private interface Expr { /** Resolve the current guest operand.
     * @param m active guest machine
     * @return result of get
     */
    Object get(Machine m); }
    /** One executable instruction in a COBOL paragraph. */
    @FunctionalInterface private interface Statement { /** Apply this instruction to the active machine.
     * @param m active guest machine
     */
    void exec(Machine m); }
    /** Logical file assignment and optional status field.
     * @param assignment assignment for Selection
     * @param status status for Selection
     */
    private record Selection(String assignment,String status) {}
    /** A selected file with its record layout.
     * @param select select for FileSpec
     * @param record record for FileSpec
     * @param width field width
     */
    private record FileSpec(Selection select,String record,int width) {}
    /** Compiled data definitions, labels and instructions.
     * @param id guest identifier
     * @param fields fields for Program
     * @param code code for Program
     * @param ends exclusive instruction limits for paragraphs and sections
     * @param labels labels for Program
     * @param files files for Program
     * @param roots roots for Program
     * @param storageSize storage size for Program
     * @param linkage linkage for Program
     * @param using using for Program
     */
    private record Program(String id,Map<String,Field> fields, List<Statement> code, Map<String,Integer> labels, Map<String,Integer> ends,
                           Map<String,FileSpec> files,List<Field> roots,int storageSize,List<Field> linkage,List<Field> using) {}
    /** Open sequential file and current record position. */
    private static final class FileState {
        /** Mode for FileState. */
        final String id,mode;
        /** Rows for FileState. */
        final List<String> rows;
        /** Size for FileState. */
        int pos, size;
        /** Initialize the FileState instance from its supplied state.
         * @param id guest identifier
         * @param mode mode for FileState
         * @param rows rows for FileState
         */
        FileState(String id,String mode,List<String> rows){this.id=id;this.mode=mode;this.rows=rows;}
    }

    /** Recursive descent compiler for guest COBOL. */
    private static final class Parser {
        /** Token sequence. */
        final List<String> t;
        /** Depth for Parser. */
        int i, depth;
        /** Fields for Parser. */
        final Map<String,Field> fields = new LinkedHashMap<>();
        /** Conditions for Parser. */
        final Map<String,Condition> conditions=new LinkedHashMap<>();
        /** Using for Parser. */
        final List<Field> roots=new ArrayList<>(), linkage=new ArrayList<>(), using=new ArrayList<>();
        /** Filler for Parser. */
        int filler;
        /** Code for Parser. */
        final List<Statement> code = new ArrayList<>();
        /** Labels for Parser. */
        final Map<String,Integer> labels = new LinkedHashMap<>();
        /** Targets for Parser. */
        final Set<String> targets = new HashSet<>();
        /** Selects for Parser. */
        final Map<String,Selection> selects = new LinkedHashMap<>();
        /** Files for Parser. */
        final Map<String,FileSpec> files = new LinkedHashMap<>();
        /** Record owners for Parser. */
        final Map<String,String> recordOwners = new HashMap<>();
        /** Initialize the Parser instance from its supplied state.
         * @param s input text
         */
        Parser(String s) { t=tokenize(s); }
        /** Inspect the current token without consuming it.
         * @return resulting text
         */
        String peek(){return t.get(i);}
        /** Inspect a token at a relative position.
         * @param n count or position
         * @return resulting text
         */
        String look(int n){return t.get(Math.min(t.size()-1,i+n));}
        /** Test the current token against the expected spelling.
         * @param s input text
         * @return whether the condition holds
         */
        boolean at(String s){return peek().equals(s)||s.equals(".")&&peek().equals("~.");}
        /** Consume the next token.
         * @return resulting text
         */
        String take(){String s=peek();check(!s.equals("<EOF>"),"unexpected end of source");i++;return s;}
        /** Consume a matching token if present.
         * @param s input text
         * @return whether the condition holds
         */
        boolean eat(String s){if(at(s)){i++;return true;}return false;}
        /** Require and consume the specified token.
         * @param s input text
         */
        void expect(String s){check(eat(s),"expected "+s+", got "+peek());}
        /** Parse an identifier and reject reserved words.
         * @return resulting text
         */
        String name(){String s=take();check(s.matches("[A-Z][A-Z0-9-]*")&&!VERBS.contains(s),"invalid name "+s);return s;}
        /** Parse a field reference with optional subscripts.
         * @param f field descriptor
         * @return result of ref
         */
        Ref ref(Field f){
            List<Expr> indices=new ArrayList<>();
            if(eat("(")){
                do{indices.add(expression());eat(",");}while(!at(")")&&indices.size()<f.dimensions().size());
                expect(")");
            }
            check(indices.size()==f.dimensions().size(),"wrong number of subscripts for "+f.name);
            return new Ref(f,List.copyOf(indices));
        }
        /** Resolve a declared data name.
         * @return result of field
         */
        Ref field(){String n=name();Field f=fields.get(n);check(f!=null,"unknown field "+n);return ref(f);}
        /** Form an unsubscripted field reference.
         * @param f field descriptor
         * @return result of scalar
         */
        Ref scalar(Field f){check(f.dimensions().isEmpty(),"table requires subscripts "+f.name);return new Ref(f,List.of());}
        /** Parse a conditional expression.
         * @return result of condition
         */
        CondRef condition(){String n=name();Condition c=conditions.get(n);check(c!=null,"unknown condition "+n);return new CondRef(c,ref(c.field));}
        /** Reject conflicting declarations.
         * @param n count or position
         */
        void unique(String n){check(!fields.containsKey(n)&&!conditions.containsKey(n)&&fields.size()+conditions.size()<MAX_FIELDS,"duplicate/too many fields "+n);}
        /** Parse storage declarations and their hierarchy.
         * @param fileRecord file record for dataEntries
         * @return result of data entries
         */
        List<Field> dataEntries(boolean fileRecord){
            List<Field> result=new ArrayList<>(),stack=new ArrayList<>();
            Field last=null;
            while(peek().matches("[0-9]{2}")){
                int level=Integer.parseInt(take());

                if(level==88){
                    check(last!=null&&!last.group(),"88 requires elementary parent");
                    String n=name();unique(n);if(!eat("VALUE"))expect("VALUES");if(!eat("IS"))eat("ARE");
                    List<Range> r=new ArrayList<>();
                    do{Object a=literal();Object b=(eat("THRU")||eat("THROUGH"))?literal():a;
                       Object x=last.pic.store(a),y=last.pic.store(b);check(compare(x,y)<=0,"reversed 88 range");
                       r.add(new Range(x,y));eat(",");}while(!at("."));
                    expect(".");conditions.put(n,new Condition(last,List.copyOf(r)));continue;
                }
                check(level>=1&&(level<=49||level==77),"unsupported data level "+level);
                while(!stack.isEmpty()&&stack.get(stack.size()-1).level>=level)stack.remove(stack.size()-1);
                Field parent=(level==1||level==77||stack.isEmpty())?null:stack.get(stack.size()-1);
                check(parent==null?(level==1||level==77):parent.group()&&parent.level!=77,"invalid hierarchy");
                check(!fileRecord||level!=77,"FD level 77 not allowed");
                String n=name();if(n.equals("FILLER"))n="$FILLER"+(++filler);unique(n);
                Field overlay=null;int occurs=1;boolean table=false;Picture pic=null;Object initial=null;Usage rep=Usage.DISPLAY;boolean specifiedUsage=false;
                if(eat("REDEFINES")){
                    overlay=fields.get(name());
                    check(overlay!=null&&overlay.parent==parent&&overlay.level==level&&!overlay.table,
                          "REDEFINES requires previous sibling at same level");
                    List<Field> sib=parent==null?result:parent.children;
                    check(sib.contains(overlay)&&sib.indexOf(overlay)>=0,"REDEFINES target outside section");
                }
                while(!at(".")){
                    if(eat("OCCURS")){check(!table&&overlay==null,"invalid OCCURS");table=true;occurs=count();eat("TIMES");}
                    else if(eat("PIC")||eat("PICTURE")){check(pic==null,"duplicate PICTURE");eat("IS");pic=picture();}
                    else if(at("USAGE")||Set.of("DISPLAY","COMP","COMPUTATIONAL","COMP-3","COMPUTATIONAL-3","BINARY","PACKED-DECIMAL").contains(peek())){
                        check(!specifiedUsage,"duplicate USAGE");specifiedUsage=true;
                        if(eat("USAGE"))eat("IS");
                        rep=switch(take()){case "DISPLAY"->Usage.DISPLAY;case "COMP","COMPUTATIONAL","BINARY"->Usage.BINARY;
                            case "COMP-3","COMPUTATIONAL-3","PACKED-DECIMAL"->Usage.PACKED;
                            default->throw new IllegalArgumentException("COBOL72: unsupported USAGE");};
                    }
                    else if(eat("VALUE")){check(initial==null,"duplicate VALUE");eat("IS");initial=literal();}
                    else throw new IllegalArgumentException("COBOL72: unsupported data clause "+peek());
                }
                expect(".");
                check(level!=77||pic!=null,"77 must be elementary");
                check(level!=77||!table,"77 cannot OCCUR");
                check(level!=1||!table,"01 OCCURS is not supported");
                check(pic!=null||initial==null,"group VALUE not supported");
                check(pic!=null||!specifiedUsage,"group USAGE not supported");
                if(pic!=null)pic=pic.representation(rep);
                if(initial!=null){for(Field a=parent;a!=null;a=a.parent)check(a.overlay==null,"VALUE in REDEFINES");
                    check(overlay==null,"VALUE in REDEFINES");initial=pic.store(initial);}
                // Alternate 01 descriptions of one FD share the same record area.
                if(fileRecord && level==1 && !result.isEmpty())overlay=result.get(0);
                Field f=new Field(n,level,occurs,table,parent,overlay,pic,initial);
                fields.put(n,f);if(parent==null)result.add(f);else parent.children.add(f);
                if(level==1||level==77)stack.clear();
                stack.add(f);last=f;
            }
            return result;
        }
        /** Read a bounded repetition count.
         * @return computed integer or guest status
         */
        int count(){String x=take();check(x.matches("\\d{1,4}"),"invalid repetition");int n=Integer.parseInt(x);check(n>=1&&n<=1024,"picture size limit");return n;}
        /** Parse a PICTURE specification.
         * @return result of picture
         */
        Picture picture(){
            StringBuilder p=new StringBuilder();
            while(!Set.of("VALUE","USAGE","DISPLAY","OCCURS","COMP","COMPUTATIONAL","COMP-3","COMPUTATIONAL-3","BINARY","PACKED-DECIMAL",".","<EOF>").contains(peek())){
                String x=take();if(x.equals("~."))x=".";
                check(x.matches("[S9VXA0Z*+,$./BCRD-]+"),"unsupported picture "+x);
                for(int j=0;j<x.length();j++) {
                    int n=1;
                    if(j==x.length()-1&&eat("(")){n=count();expect(")");}
                    p.append(String.valueOf(x.charAt(j)).repeat(n));
                    check(p.length()<=1024,"picture limit");
                }
            }
            String x=p.toString();
            if(x.matches("[XA]+"))return new Picture(0,0,x.length(),false,false,Usage.DISPLAY,null);
            if(x.matches("S?9+V?9*")){
                int d=(int)x.chars().filter(c->c=='9').count(),v=x.indexOf('V');
                check(d<=31&&(v<0||v<x.length()-1),"numeric picture size");
                return new Picture(d,v<0?0:x.length()-v-1,d,x.startsWith("S"),true,Usage.DISPLAY,null);
            }
            // Numeric editing subset: fixed sign/currency, Z or *, insertion, decimal and CR/DB.
            check(x.matches("[9Z*+,$./B0-]+(?:CR|DB)?"),"unsupported numeric-edited picture "+x);
            int dot=x.indexOf('.'),d=(int)x.chars().filter(c->c=='9'||c=='Z'||c=='*').count();
            boolean allSuppressed=x.matches("[Z,]+(?:\\.Z+)?")||x.matches("[*,]+(?:\\.\\*+)?");
            int scale=dot<0?0:(int)x.substring(dot+1).chars().filter(c->c=='9'||c=='Z'||c=='*').count();
            check(d>0&&d<=31&&(dot<0||x.lastIndexOf('.')==dot&&scale>0&&(allSuppressed||x.substring(dot+1).matches("9+(?:[+-]|CR|DB)?"))),"invalid edited decimal picture");
            check(!(x.contains("Z")&&x.contains("*")),"mixed zero suppression");
            check(x.chars().filter(c->c=='+'||c=='-').count()+(x.endsWith("CR")||x.endsWith("DB")?1:0)<=1&&x.chars().filter(c->c=='$').count()<=1,"floating signs/currency not supported");
            check(!x.matches(".*9[Z*].*"),"suppression must precede mandatory digits");
            boolean signed=x.contains("+")||x.contains("-")||x.endsWith("CR")||x.endsWith("DB");
            return new Picture(d,scale,x.length(),signed,true,Usage.DISPLAY,x);
        }
        /** Parse the complete program and validate its data and control flow.
         * @return result of program
         */
        Program program(){
            if(!eat("IDENTIFICATION")) expect("ID");
            expect("DIVISION");expect(".");expect("PROGRAM-ID");expect(".");String programId=name();expect(".");
            if(eat("ENVIRONMENT")) {
                expect("DIVISION");expect(".");
                if(eat("INPUT-OUTPUT")){
                    expect("SECTION");expect(".");expect("FILE-CONTROL");expect(".");
                    while(eat("SELECT")){
                        String f=name();check(selects.size()<32&&!selects.containsKey(f),"duplicate/too many file definitions");
                        expect("ASSIGN");eat("TO");String a=take();
                        String assignment;
                        if(quoted(a)){
                            assignment=unquote(a).toUpperCase(Locale.ROOT);
                            check(assignment.matches("[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]1?"),"ASSIGN requires a CMS file id or FILEDEF name");
                        }else{
                            check(a.matches("[A-Z0-9]{1,8}"),"invalid FILEDEF name");assignment="DD:"+a;
                        }
                        String status=null;
                        if(eat("ORGANIZATION")){eat("IS");expect("SEQUENTIAL");}
                        if(eat("ACCESS")){eat("MODE");eat("IS");expect("SEQUENTIAL");}
                        if(eat("FILE")){expect("STATUS");eat("IS");status=name();}
                        expect(".");selects.put(f,new Selection(assignment,status));
                    }
                }
            }
            if(eat("DATA")){
                expect("DIVISION");expect(".");
                if(eat("FILE")){
                    expect("SECTION");expect(".");
                    while(eat("FD")){
                        String f=name();check(selects.containsKey(f)&&!files.containsKey(f),"FD requires a unique SELECT "+f);
                        int expected=0;
                        if(eat("RECORD")){expect("CONTAINS");expected=count();eat("CHARACTERS");}
                        expect(".");
                        List<Field> record=dataEntries(true);
                        check(!record.isEmpty(),"FD requires a level 01 record");
                        Field root=record.get(0);
                        layout(record,0);
                        check(expected==0||root.size==expected,"FD RECORD CONTAINS mismatch");
                        for(Field view:record){
                            check(view.level==1&&view.textRecord()&&(view.group()||!view.pic.numeric),"FD requires DISPLAY text records");
                            check(view.size==root.size,"Alternate FD records require identical fixed widths");
                            recordOwners.put(view.name,f);
                        }
                        roots.addAll(record);
                        files.put(f,new FileSpec(selects.get(f),root.name,root.size));
                    }
                }
                if(eat("WORKING-STORAGE")) {expect("SECTION");expect(".");roots.addAll(dataEntries(false));}
                if(eat("LINKAGE")){
                    expect("SECTION");expect(".");linkage.addAll(dataEntries(false));layout(linkage,0);
                    for(Field f:fields.values())if(linkage.contains(f.root())){
                        check(f.initial==null,"VALUE not permitted in LINKAGE");
                        check(f.parent!=null||f.overlay==null,"LINKAGE root REDEFINES not supported");
                    }
                }
            }
            unique("RETURN-CODE");
            Field rc=new Field("RETURN-CODE",77,1,false,null,null,
                new Picture(9,0,9,true,true,Usage.BINARY,null),BigDecimal.ZERO);
            fields.put(rc.name,rc);roots.add(rc);
            int storageSize=layout(roots,0);
            check(files.keySet().equals(selects.keySet()),"SELECT requires matching FD");
            for(Selection sel:selects.values())if(sel.status!=null){
                Field fs=fields.get(sel.status);check(fs!=null&&!fs.group()&&!fs.pic.numeric&&fs.pic.width==2&&fs.dimensions().isEmpty()&&!recordOwners.containsKey(sel.status),"FILE STATUS requires PIC XX");
            }
            expect("PROCEDURE");expect("DIVISION");
            if(eat("USING")){
                while(!at(".")){
                    if(eat("BY"))expect("REFERENCE");
                    String n=name();Field f=fields.get(n);
                    check(linkage.contains(f)&&!using.contains(f),"USING requires distinct LINKAGE roots");
                    using.add(f);eat(",");
                }
                check(!using.isEmpty()&&using.size()<=32,"invalid PROCEDURE USING count");
            }
            check(using.size()==linkage.size()&&using.containsAll(linkage),"LINKAGE roots must appear in PROCEDURE USING");
            expect(".");
            // The first paragraph can start at exactly the same instruction as its section.
            Map<String,Integer> ends=new HashMap<>();
            String section=null, paragraph=null;
            while(!at("<EOF>")){
                if(!VERBS.contains(peek())){
                    String n=name();boolean isSection=eat("SECTION");expect(".");
                    if(paragraph!=null)ends.put(paragraph,code.size());
                    paragraph=null;
                    if(isSection){
                        if(section!=null)ends.put(section,code.size());
                        section=n;
                    }else paragraph=n;
                    check(labels.putIfAbsent(n,code.size())==null,"duplicate paragraph "+n);
                } else {
                    while(!at(".")) code.add(statement());
                    expect(".");
                }
            }
            if(paragraph!=null)ends.put(paragraph,code.size());
            if(section!=null)ends.put(section,code.size());
            check(!code.isEmpty(),"empty PROCEDURE DIVISION");
            for(String target:targets)check(labels.containsKey(target),"unknown paragraph "+target);
            return new Program(programId,fields,code,labels,ends,files,List.copyOf(roots),storageSize,List.copyOf(linkage),List.copyOf(using));
        }
        /** Resolve a declared file.
         * @return resulting text
         */
        String file(){String f=name();check(files.containsKey(f),"unknown file "+f);return f;}
        /** Parse a quoted or numeric constant.
         * @return result of literal
         */
        Object literal(){
            String x=take();
            if(quoted(x))return unquote(x);
            if(number(x))return new BigDecimal(x);
            if(Set.of("ZERO","ZEROS","ZEROES").contains(x))return BigDecimal.ZERO;
            if(Set.of("SPACE","SPACES").contains(x))return " ";
            throw new IllegalArgumentException("COBOL72: unsupported literal "+x);
        }
        /** Parse a primary operand.
         * @return result of atom
         */
        Expr atom(){
            String x=peek();
            if(quoted(x)||number(x)||Set.of("ZERO","ZEROS","ZEROES","SPACE","SPACES").contains(x)){
                Object v=literal();return m->v;
            }
            Ref n=field();return m->m.get(n);
        }
        /** Parse a signed arithmetic operand.
         * @return result of factor
         */
        Expr factor(){
            if(eat("(")){Expr e=expression();expect(")");return e;}
            if(eat("-")){Expr e=factor();return m->decimal(e.get(m)).negate();}
            return atom();
        }
        /** Parse multiplicative operators.
         * @return result of term
         */
        Expr term(){
            Expr a=factor();
            while(at("*")||at("/")){String op=take();Expr l=a,r=factor();a=m->op.equals("*")?decimal(l.get(m)).multiply(decimal(r.get(m))):decimal(l.get(m)).divide(decimal(r.get(m)),31,RoundingMode.DOWN);}
            return a;
        }
        /** Parse an arithmetic expression with precedence.
         * @return result of expression
         */
        Expr expression(){
            Expr a=term();
            while(at("+")||at("-")){String op=take();Expr l=a,r=term();a=m->op.equals("+")?decimal(l.get(m)).add(decimal(r.get(m))):decimal(l.get(m)).subtract(decimal(r.get(m)));}
            return a;
        }
        /** Test whether the next token ends the current operand list.
         * @return whether the condition holds
         */
        boolean boundary(){return at(".")||at("ELSE")||at("<EOF>")||VERBS.contains(peek());}
        /** Compile a conditional instruction sequence.
         * @return result of branch
         */
        List<Statement> branch(){
            List<Statement> a=new ArrayList<>();
            while(!at(".")&&!at("ELSE")&&!at("<EOF>"))a.add(statement());
            check(!a.isEmpty(),"empty IF branch");return a;
        }
        /** Compile the next executable statement.
         * @return result of statement
         */
        Statement statement(){
            check(++depth<=64,"statement nesting limit");
            try{return parseStatement();}finally{depth--;}
        }
        /** Dispatch a statement by its leading verb.
         * @return result of parse statement
         */
        Statement parseStatement(){
            String verb=take();
            switch(verb){
                case "MOVE": {
                    Expr v=atom();expect("TO");List<Ref> dst=new ArrayList<>();
                    do{dst.add(field());eat(",");}while(!boundary());
                    return m->{Object q=v.get(m);for(Ref n:dst)m.put(n,q);};
                }
                case "DISPLAY": {
                    List<Expr> a=new ArrayList<>();
                    do {
                        if(fields.containsKey(peek())){Ref n=field();a.add(m->m.display(n));}
                        else a.add(atom());
                        eat(",");
                    }while(!boundary());
                    return m->{StringBuilder b=new StringBuilder();for(Expr e:a)b.append(render(e.get(m)));m.io.print(b.toString());};
                }
                case "ACCEPT": {
                    Ref dst=field();return m->{String s=m.io.input();check(s!=null,"end of input");m.put(dst,s);};
                }
                case "ADD": case "SUBTRACT": case "MULTIPLY": case "DIVIDE": {
                    Expr v=atom();expect(switch(verb){case "ADD"->"TO";case "SUBTRACT"->"FROM";case "MULTIPLY"->"BY";default->"INTO";});
                    Ref dst=field();Ref result=eat("GIVING")?field():dst;
                    return m->{BigDecimal a=decimal(m.get(dst)),b=decimal(v.get(m));
                        m.put(result,switch(verb){case "ADD"->a.add(b);case "SUBTRACT"->a.subtract(b);case "MULTIPLY"->a.multiply(b);default->a.divide(b,31,RoundingMode.DOWN);});};
                }
                case "COMPUTE": {
                    Ref dst=field();expect("=");Expr e=expression();return m->m.put(dst,e.get(m));
                }
                case "IF": {
                    boolean prefixNot=eat("NOT");
                    if(conditions.containsKey(peek())){
                        CondRef c=condition();List<Statement> yes=branch(),no=eat("ELSE")?branch():List.of();
                        return m->{for(Statement st:(m.test(c)!=prefixNot?yes:no)){m.step();st.exec(m);}};
                    }
                    Expr a=atom();eat("IS");boolean not=eat("NOT")!=prefixNot;String op=take();
                    if(op.equals("EQUAL")){eat("TO");op="=";}
                    else if(op.equals("GREATER")||op.equals("LESS")){eat("THAN");op=op.equals("GREATER")?">":"<";}
                    final String cmp=op;check(Set.of("=","<>",">","<",">=","<=").contains(cmp),"invalid relation");
                    Expr b=atom();List<Statement> yes=branch(),no=eat("ELSE")?branch():List.of();
                    return m->{Object x=a.get(m),y=b.get(m);int c=compare(x,y);
                        boolean ok=switch(cmp){case "="->c==0;case "<>"->c!=0;case ">"->c>0;case "<"->c<0;case ">="->c>=0;default->c<=0;};
                        for(Statement s:(ok!=not?yes:no)){m.step();s.exec(m);}};
                }
                case "SET": {
                    List<CondRef> cs=new ArrayList<>();do{cs.add(condition());eat(",");}while(!at("TO"));
                    expect("TO");expect("TRUE");
                    return m->{for(CondRef c:cs)m.put(c.ref,c.condition.ranges.get(0).low);};
                }
                case "PERFORM": {
                    String n=name();targets.add(n);
                    String last=(eat("THRU")||eat("THROUGH"))?name():n;
                    targets.add(last);
                    boolean repeated=!boundary();
                    Expr times=repeated?atom():m->BigDecimal.ONE;
                    if(repeated)expect("TIMES");
                    return m->{int k=decimal(times.get(m)).intValueExact();check(k>=0&&k<=MAX_STEPS,"PERFORM count");for(int j=0;j<k;j++){m.step();m.perform(n,last);}};
                }
                case "OPEN": {
                    String mode=take();check(Set.of("INPUT","OUTPUT").contains(mode),"OPEN INPUT or OUTPUT");
                    String f=file();return m->m.open(f,mode);
                }
                case "READ": {
                    String f=file();Ref dst=eat("INTO")?field():null;
                    List<Statement> atEnd=List.of();
                    if(eat("AT")){expect("END");atEnd=branch();}
                    final List<Statement> onEnd=atEnd;
                    return m->{String status=m.read(f,dst);if(status.equals("10"))for(Statement st:onEnd){m.step();st.exec(m);}};
                }
                case "WRITE": {
                    Ref record=field();String f=recordOwners.get(record.field.name);check(f!=null,"WRITE requires an FD record");
                    Expr from=eat("FROM")?atom():null;
                    return m->{if(from!=null)m.put(record,from.get(m));m.write(f);};
                }
                case "CLOSE": {String f=file();return m->m.close(f);}
                case "VSMCALL": {
                    String sql=new String(java.util.HexFormat.of().parseHex(unquote(take())),StandardCharsets.UTF_8);
                    return m->{
                        int code=esa390.dasd.Keyed.current().execute(sql,
                            id->render(m.get(m.scalar(id))).stripTrailing(),
                            (id,value)->m.put(m.scalar(id),value));
                        m.put(m.scalar(m.p.fields.containsKey("VSAMRC")?"VSAMRC":"RETURN-CODE"),new BigDecimal(code));
                    };
                }
                case "SQLCALL": {
                    String sql=new String(java.util.HexFormat.of().parseHex(unquote(take())),StandardCharsets.UTF_8);
                    return m->{
                        int code=esa390.sql.Sql.current().execute(sql,
                            id->render(m.get(m.scalar(id))).stripTrailing(),
                            (id,value)->m.put(m.scalar(id),value));
                        m.put(m.scalar(m.p.fields.containsKey("SQLCODE")?"SQLCODE":"RETURN-CODE"),new BigDecimal(code));
                    };
                }
                case "CICSCALL": {
                    int site=Integer.parseInt(take());
                    return m->{int rc=m.io.cics(site,id->{
                        Field f=m.p.fields.get(id);check(f!=null&&f.dimensions().isEmpty(),"Invalid CICS field "+id);
                        return m.raw(m.address(m.scalar(id)));},(id,value)->m.put(m.scalar(id),value));
                        if(rc!=0)throw new Halt(rc);};
                }
                case "CALL": {
                    Expr target=atom();List<CallArg> args=new ArrayList<>();
                    if(eat("USING")){
                        boolean content=false;
                        while(!boundary()){
                            if(eat("BY")){
                                if(eat("REFERENCE"))content=false;
                                else {expect("CONTENT");content=true;}
                            }
                            args.add(new CallArg(field(),content));eat(",");
                            check(args.size()<=32,"CALL argument limit");
                        }
                        check(!args.isEmpty(),"CALL USING requires arguments");
                    }
                    return m->{
                        List<Address> actual=new ArrayList<>();
                        String name=render(target.get(m)).trim().toUpperCase(Locale.ROOT);
                        for(CallArg a:args){Address v=m.address(a.ref);actual.add(a.content?v.content():v);}
                        if (name.equals("LSTPUT")) {
                            check(args.size()==2,"LSTPUT requires a cell key and a value");
                            String pair=m.raw(actual.get(0))+(char)0+m.raw(actual.get(1)).stripTrailing();
                            m.put(m.scalar("RETURN-CODE"),new BigDecimal(m.io.listCall("lstput",pair)));
                            return;
                        }
                        if (name.equals("LSTOPEN") || name.equals("WEBREQ") || name.equals("LSTGET")) {
                            boolean open=name.equals("LSTOPEN");
                            check(args.size()==(open?1:2) && (open || !args.get(1).content),"Invalid list arguments");
                            String answer=name.equals("WEBREQ") ? esa390.c.WebRequest.call(m.raw(actual.get(0))) : m.io.listCall(open?"lstopen":"lstget",m.raw(actual.get(0)));
                            if (!open) m.put(args.get(1).ref,answer);
                            m.put(m.scalar("RETURN-CODE"),open?new BigDecimal(answer):BigDecimal.ZERO);
                            return;
                        }
                        int rc=m.ctx.call(name,actual);m.put(m.scalar("RETURN-CODE"),BigDecimal.valueOf(rc));
                    };
                }
                case "GOBACK": return m->{throw new Return();};
                case "EXIT": {expect("PROGRAM");return m->{throw new Return();};}
                case "GO": {eat("TO");String n=name();targets.add(n);return m->{throw new Jump(n);};}
                case "STOP": {expect("RUN");return m->{throw new Halt(m.returnCode());};}
                default: throw new IllegalArgumentException("COBOL72: unsupported statement "+verb);
            }
        }
    }
    /** Transfer control to a named paragraph. */
    private static final class Jump extends RuntimeException {/** Label for Jump. */
    final String label;/** Initialize the Jump instance from its supplied state.
     * @param n count or position
     */
    Jump(String n){label=n;}}
    /** Terminate the run unit with a guest return code. */
    private static final class Halt extends RuntimeException {/** Guest completion code. */
    final int rc;/** Initialize the Halt instance from its supplied state.
     * @param rc guest completion status
     */
    Halt(int rc){this.rc=rc;}}
    /** Signal a return from a called program. */
    private static final class Return extends RuntimeException {
    /** Create an empty Return instance. */
    Return() {}
}
    /** Shared limits and module instances for one run unit. */
    private static final class RunContext {
        /** Guest device adapter. */
        final Devices io;/** Modules for RunContext. */
        final Map<String,Machine> modules=new LinkedHashMap<>();
        /** Allocated for RunContext. */
        int steps,depth,allocated;
        /** Initialize the RunContext instance from its supplied state.
         * @param io guest device adapter
         */
        RunContext(Devices io){this.io=Objects.requireNonNull(io);}
        /** Instantiate a module within the storage budget.
         * @param p compiled program
         * @return result of create
         */
        Machine create(Program p){
            check(modules.size()<64&&allocated+p.storageSize<=16*1024*1024,"run-unit storage limit");
            check(!modules.containsKey(p.id),"duplicate program id "+p.id);
            allocated+=p.storageSize;
            Machine m=new Machine(p,this);modules.put(p.id,m);return m;
        }
        /** Bind actual arguments and execute the requested module.
         * @param name logical name
         * @param args args for call
         * @return computed integer or guest status
         */
        int call(String name,List<Address> args){
            check(name.matches("[A-Z0-9@$#]{1,8}"),"invalid CALL target");
            Machine m=modules.get(name);
            if(m==null){
                String deck=io.program(name);check(deck!=null,"CALL target not found "+name);
                check(deck.startsWith(MAGIC)&&deck.length()<=MAX_SOURCE+MAGIC.length()+1,"invalid called TEXT deck");
                Program p=new Parser(deck.substring(MAGIC.length())).program();
                check(p.id.equals(name),"CALL target PROGRAM-ID mismatch "+name);
                m=create(p);
            }
            return m.execute(args);
        }
    }
    /** Working storage and execution state of one program. */
    private static final class Machine {
        /** Compiled program. */
        final Program p; /** Guest device adapter. */
        final Devices io;/** Shared program run context. */
        final RunContext ctx; /** Memory for Machine. */
        final byte[] memory;
        /** Bindings for Machine. */
        final Map<Field,Address> bindings=new HashMap<>();
        /** Active for Machine. */
        boolean active;
        /** Open files for Machine. */
        final Map<String,FileState> openFiles=new LinkedHashMap<>();
        /** Calls for Machine. */
        int calls;
        /** Update the file status item after an I/O operation.
         * @param f field descriptor
         * @param value value for status
         * @return resulting text
         */
        String status(String f,String value){
            String key=p.files.get(f).select.status;
            if(key!=null)put(scalar(key),value);
            else check(value.equals("00")||value.equals("10"),"file "+f+" status "+value);
            return value;
        }
        /** Establish a sequential file binding.
         * @param f field descriptor
         * @param mode mode for open
         */
        void open(String f,String mode){
            if(openFiles.containsKey(f)){status(f,"41");return;}
            FileSpec spec=p.files.get(f);
            String id;
            List<String> rows;
            try{
                id=io.resolve(spec.select.assignment,mode.equals("OUTPUT"));
                // Disallow aliasing an already-open physical file.
                if(openFiles.values().stream().anyMatch(x->x.id.equals(id))){status(f,"41");return;}
                if(mode.equals("INPUT")){
                    String text=io.read(id);
                    if(text==null){status(f,"35");return;}
                    if(text.length()>4*1024*1024){status(f,"30");return;}
                    rows=text.isEmpty()?new ArrayList<>():new ArrayList<>(Arrays.asList(text.split("\\n",-1)));
                    if(rows.size()>65536){status(f,"30");return;}
                }else rows=new ArrayList<>();
            }catch(RuntimeException e){status(f,"30");return;}
            openFiles.put(f,new FileState(id,mode,rows));status(f,"00");
        }
        /** Fetch a record and handle end of file.
         * @param f field descriptor
         * @param dst dst for read
         * @return resulting text
         */
        String read(String f,Ref dst){
            FileState state=openFiles.get(f);
            if(state==null||!state.mode.equals("INPUT"))return status(f,"47");
            if(state.pos>=state.rows.size())return status(f,"10");
            FileSpec spec=p.files.get(f);String row=state.rows.get(state.pos++);
            put(scalar(spec.record),row);
            if(dst!=null)put(dst,get(scalar(spec.record)));
            return status(f,row.length()>spec.width?"04":"00");
        }
        /** Append a record subject to file limits.
         * @param f field descriptor
         */
        void write(String f){
            FileState state=openFiles.get(f);
            if(state==null||!state.mode.equals("OUTPUT")){status(f,"48");return;}
            FileSpec spec=p.files.get(f);String row=render(get(scalar(spec.record)));
            if(row.contains("\n")||row.contains("\r")||state.rows.size()>=65536||
               state.size+row.length()+1>4*1024*1024){status(f,"30");return;}
            state.rows.add(row);state.size+=row.length()+1;status(f,"00");
        }
        /** Release the open file and commit pending output.
         * @param f field descriptor
         */
        void close(String f){
            FileState state=openFiles.remove(f);
            if(state==null){status(f,"42");return;}
            if(state.mode.equals("OUTPUT")){
                try{io.write(state.id,String.join("\n",state.rows));}
                catch(RuntimeException e){status(f,"30");return;}
            }
            status(f,"00");
        }
        /** Initialize the Machine instance from its supplied state.
         * @param p compiled program
         * @param ctx ctx for Machine
         */
        Machine(Program p,RunContext ctx){
            this.p=p;this.ctx=ctx;this.io=ctx.io;memory=new byte[p.storageSize];
            Arrays.fill(memory,(byte)' ');for(Field f:p.roots)init(f,0);
        }
        /** Initialize the declared storage with VALUE clauses.
         * @param f field descriptor
         * @param shift shift for init
         */
        void init(Field f,int shift){
            if(f.overlay!=null)return;
            for(int k=0;k<f.occurs;k++){
                int delta=shift+k*f.size;
                if(f.group())for(Field c:f.children)init(c,delta);
                else store(f,f.offset+delta,f.initial!=null?f.initial:f.pic.numeric?BigDecimal.ZERO:"");
            }
        }
        /** Form an unsubscripted field reference.
         * @param n count or position
         * @return result of scalar
         */
        Ref scalar(String n){return new Ref(p.fields.get(n),List.of());}
        /** Charge one instruction to the execution budget. */
        void step(){check(++ctx.steps<=MAX_STEPS,"run-unit instruction limit");}
        /** Resolve a reference in working or linkage storage.
         * @param r r for address
         * @return result of address
         */
        Address address(Ref r){
            Field f=r.field,root=f.root();int at=r.offset(this);
            if(p.linkage.contains(root)){
                Address base=bindings.get(root);check(base!=null,"unbound LINKAGE "+root.name);
                int rel=at-root.offset;check(rel>=0&&rel+f.size<=base.length,"LINKAGE extent exceeded");
                return new Address(base.data,base.offset+rel,f.size);
            }
            return new Address(memory,at,f.size);
        }
        /** Read a field without numeric conversion.
         * @param a first operand
         * @return resulting text
         */
        String raw(Address a){return new String(a.data,a.offset,a.length,StandardCharsets.ISO_8859_1);}
        /** Resolve the current guest operand.
         * @param r r for get
         * @return result of get
         */
        Object get(Ref r){
            Field f=r.field;Address a=address(r);
            if(f.group())return raw(a);
            return f.pic.decode(Arrays.copyOfRange(a.data,a.offset,a.offset+a.length));
        }
        /** Format a field for DISPLAY.
         * @param r r for display
         * @return resulting text
         */
        String display(Ref r){
            Field f=r.field;
            if(f.group()||f.pic.edit!=null)return raw(address(r));
            return f.pic.display(get(r));
        }
        /** Write the converted value into guest storage.
         * @param f field descriptor
         * @param at at for store
         * @param value value for store
         */
        void store(Field f,int at,Object value){store(f,new Address(memory,at,f.size),value);}
        /** Write the converted value into guest storage.
         * @param f field descriptor
         * @param a first operand
         * @param value value for store
         */
        void store(Field f,Address a,Object value){
            byte[] data;
            if(f.group()){String x=render(value);data=bytes((x+" ".repeat(f.size)).substring(0,f.size));}
            else data=f.pic.encode(value);
            check(data.length==a.length,"field storage width");
            System.arraycopy(data,0,a.data,a.offset,a.length);
        }
        /** Assign a value using the receiving field representation.
         * @param r r for put
         * @param v value to convert
         */
        void put(Ref r,Object v){store(r.field,address(r),v);}
        /** Read the current program return code.
         * @return computed integer or guest status
         */
        int returnCode(){return decimal(get(scalar("RETURN-CODE"))).intValueExact();}
        /** Evaluate the condition against its associated field.
         * @param c c for test
         * @return whether the condition holds
         */
        boolean test(CondRef c){
            Object v=get(c.ref);for(Range r:c.condition.ranges)if(compare(v,r.low)>=0&&compare(v,r.high)<=0)return true;return false;
        }
        /** Execute the requested paragraph or section range.
         * @param last final paragraph or section
         * @param n count or position
         */
        void perform(String n,String last){
            check(++calls<=64,"PERFORM nesting limit");
            try {
                int start=p.labels.get(n),end=p.ends.get(last);
                check(p.labels.get(last)>=start,"Reversed PERFORM range");
                for(int j=start;j<end;){
                    step();
                    try{p.code.get(j++).exec(this);}
                    catch(Jump jump){
                        int target=p.labels.get(jump.label);
                        if(target<start||target>=end)throw jump;
                        j=target;
                    }
                }
            }finally{calls--;}
        }
        /** Complete outstanding file operations.
         * @param rc guest completion status
         * @return computed integer or guest status
         */
        int finish(int rc){
            for(String f:new ArrayList<>(openFiles.keySet())){
                close(f);String key=p.files.get(f).select.status;
                if(rc==0&&key!=null&&!get(scalar(key)).equals("00"))rc=8;
            }
            return rc;
        }
        /** Run the program and propagate its termination status.
         * @param args args for execute
         * @return computed integer or guest status
         */
        int execute(List<Address> args){
            check(!active&&ctx.depth<32,"recursive or deeply nested CALL to "+p.id);
            check(args.size()==p.using.size(),"CALL argument count mismatch "+p.id);
            for(int j=0;j<args.size();j++)check(args.get(j).length==p.using.get(j).size,"CALL argument length mismatch "+p.using.get(j).name);
            for(int j=0;j<args.size();j++)bindings.put(p.using.get(j),args.get(j));
            active=true;ctx.depth++;
            try{
                put(scalar("RETURN-CODE"),BigDecimal.ZERO);
                int pc=0;
                try{
                    while(pc<p.code.size()){
                        step();
                        try{p.code.get(pc++).exec(this);}catch(Jump j){pc=p.labels.get(j.label);}
                    }
                }catch(Return r){ /* return to caller */ }
                catch(Halt h){throw new Halt(finish(h.rc));}
                return finish(returnCode());
            }finally{active=false;ctx.depth--;bindings.clear();openFiles.clear();}
        }
    }
}
