// COBOL.md — first level of a checked COBOL-72 guest compiler and interpreter.
package esa390.cobol;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.*;

/** A bounded, independent COBOL-72 interpreter. TEXT is a portable ESA390 deck. */
public final class Cobol72 {
    /** Marks a COBOL deck, not native machine code. */
    public static final String MAGIC = "ESA390 COBOL72 1\n";
    /** Per-invocation terminal adapter. Null input represents EOF. */
    public interface Devices {
        String input();
        void print(String line);
        /** Resolve one logical guest assignment and check output authorization. */
        default String resolve(String assignment, boolean output) { throw new UnsupportedOperationException("No file adapter"); }
        /** Read a logical file as LF-separated records; null means missing. */
        default String read(String id) { throw new UnsupportedOperationException("No file adapter"); }
        /** Commit a sequential output member, subject to guest disk protection. */
        default void write(String id, String records) { throw new UnsupportedOperationException("No file adapter"); }
    }
    private static final Set<String> VERBS = Set.of("MOVE","DISPLAY","ACCEPT","ADD","SUBTRACT",
        "MULTIPLY","DIVIDE","COMPUTE","IF","PERFORM","GO","STOP","OPEN","READ","WRITE","CLOSE");
    private static final Pattern TOKEN = Pattern.compile("'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|[+-]?\\d+(?:\\.\\d+)?|[A-Za-z][A-Za-z0-9-]*|>=|<=|<>|[.,()=<>+*/-]");
    private static final int MAX_SOURCE = 262144, MAX_FIELDS = 1024, MAX_STEPS = 100000;

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException("COBOL72: " + message);
    }
    private static boolean quoted(String x) { return x.startsWith("'") || x.startsWith("\""); }
    private static boolean number(String x) { return x.matches("[+-]?\\d+(?:\\.\\d+)?"); }
    private static String unquote(String x) {
        String q=x.substring(0,1); return x.substring(1,x.length()-1).replace(q+q,q);
    }
    private static String normalize(String source) {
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
    private static List<String> tokenize(String source) {
        List<String> a = new ArrayList<>();
        Matcher m = TOKEN.matcher(source); int end=0;
        while(m.find()) {
            check(source.substring(end,m.start()).isBlank(),"invalid source near "+source.substring(end,m.start()));
            String x=m.group(); a.add(quoted(x)?x:x.toUpperCase(Locale.ROOT)); end=m.end();
        }
        check(source.substring(end).isBlank(),"invalid trailing source"); a.add("<EOF>"); return a;
    }
    /** Parse source and generate a validated, reloadable guest TEXT deck. */
    public static String compile(String source) {
        String text=normalize(source); new Parser(text).program();
        return MAGIC+text;
    }
    /** Validate a single deck when loading, even if the guest edited it. */
    public static String load(String deck) {
        check(deck!=null && deck.startsWith(MAGIC) && deck.length()<=MAX_SOURCE+MAGIC.length()+1,"invalid COBOL TEXT");
        new Parser(deck.substring(MAGIC.length())).program(); return deck;
    }
    /** Execute a fresh working-storage instance; returns 0 on STOP RUN. */
    public static int run(String deck, Devices devices) {
        load(deck);
        Program p=new Parser(deck.substring(MAGIC.length())).program();
        return new Machine(p,devices).run();
    }

    private record Picture(int digits,int scale,int width,boolean signed,boolean numeric) {
        Object store(Object value) {
            if (!numeric) {
                String s=render(value);
                return (s+" ".repeat(width)).substring(0,width);
            }
            BigDecimal n=decimal(value).setScale(scale,RoundingMode.DOWN);
            // COBOL receiving field keeps low-order digits for unrounded MOVE.
            n=n.remainder(BigDecimal.TEN.pow(digits-scale));
            if(!signed) n=n.abs();
            return n;
        }
        String display(Object value) {
            if(!numeric) return value.toString();
            BigDecimal n=(BigDecimal)value;
            String s=n.abs().movePointRight(scale).toBigInteger().toString();
            return (signed?(n.signum()<0?"-":"+"):"")+"0".repeat(Math.max(0,digits-s.length()))+s;
        }
    }
    private static BigDecimal decimal(Object x) {
        try { return x instanceof BigDecimal d ? d : new BigDecimal(x.toString().trim()); }
        catch(NumberFormatException e) { throw new IllegalArgumentException("COBOL72: numeric operand expected"); }
    }
    private static String render(Object x) {
        return x instanceof BigDecimal d ? d.stripTrailingZeros().toPlainString():String.valueOf(x);
    }
    private record Field(Picture pic,Object initial) {}
    @FunctionalInterface private interface Expr { Object get(Machine m); }
    @FunctionalInterface private interface Statement { void exec(Machine m); }
    private record Selection(String assignment,String status) {}
    private record FileSpec(Selection select,String record,int width) {}
    private record Program(Map<String,Field> fields, List<Statement> code, Map<String,Integer> labels,
                           Map<String,FileSpec> files) {}
    private static final class FileState {
        final String id,mode;
        final List<String> rows;
        int pos, size;
        FileState(String id,String mode,List<String> rows){this.id=id;this.mode=mode;this.rows=rows;}
    }

    private static final class Parser {
        final List<String> t;
        int i, depth;
        final Map<String,Field> fields = new LinkedHashMap<>();
        final List<Statement> code = new ArrayList<>();
        final Map<String,Integer> labels = new LinkedHashMap<>();
        final Set<String> targets = new HashSet<>();
        final Map<String,Selection> selects = new LinkedHashMap<>();
        final Map<String,FileSpec> files = new LinkedHashMap<>();
        final Map<String,String> recordOwners = new HashMap<>();
        Parser(String s) { t=tokenize(s); }
        String peek(){return t.get(i);}
        String look(int n){return t.get(Math.min(t.size()-1,i+n));}
        boolean at(String s){return peek().equals(s);}
        String take(){String s=peek();check(!s.equals("<EOF>"),"unexpected end of source");i++;return s;}
        boolean eat(String s){if(at(s)){i++;return true;}return false;}
        void expect(String s){check(eat(s),"expected "+s+", got "+peek());}
        String name(){String s=take();check(s.matches("[A-Z][A-Z0-9-]*")&&!VERBS.contains(s),"invalid name "+s);return s;}
        String field(){String n=name();check(fields.containsKey(n),"unknown field "+n);return n;}
        int count(){String x=take();check(x.matches("\\d{1,4}"),"invalid repetition");int n=Integer.parseInt(x);check(n>=1&&n<=1024,"picture size limit");return n;}
        Picture picture(){
            StringBuilder p=new StringBuilder();
            while(!Set.of("VALUE","USAGE","DISPLAY",".","<EOF>").contains(peek())){
                String x=take();
                check(x.matches("[S9VXA]+"),"unsupported picture "+x);
                for(int j=0;j<x.length();j++) {
                    int n=1;
                    if(j==x.length()-1&&eat("(")){n=count();expect(")");}
                    p.append(String.valueOf(x.charAt(j)).repeat(n));
                    check(p.length()<=1024,"picture limit");
                }
            }
            String x=p.toString();
            if(x.matches("[XA]+")) return new Picture(0,0,x.length(),false,false);
            check(x.matches("S?9+V?9*"),"only DISPLAY X/A and S9...V9 pictures supported");
            int d=(int)x.chars().filter(c->c=='9').count(), v=x.indexOf('V');
            check(d<=31 && (v<0 || v<x.length()-1),"numeric picture size");
            return new Picture(d,v<0?0:x.length()-v-1,d,x.startsWith("S"),true);
        }
        Program program(){
            if(!eat("IDENTIFICATION")) expect("ID");
            expect("DIVISION");expect(".");expect("PROGRAM-ID");expect(".");name();expect(".");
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
                        if(eat("RECORD")){expect("CONTAINS");int n=count();eat("CHARACTERS");expect(".");expect("01");
                            String record=name();if(!eat("PIC"))expect("PICTURE");Picture pic=picture();
                            check(!pic.numeric&&pic.width==n,"FD RECORD CONTAINS must match PIC X size");
                            expect(".");addFile(f,record,pic);
                        }else{
                            expect(".");expect("01");String record=name();if(!eat("PIC"))expect("PICTURE");
                            Picture pic=picture();check(!pic.numeric,"FD requires a text DISPLAY record");
                            expect(".");addFile(f,record,pic);
                        }
                    }
                }
                if(eat("WORKING-STORAGE")) {expect("SECTION");expect(".");
                while(!at("PROCEDURE")){
                    String level=take();check(level.equals("01")||level.equals("77"),"only elementary 01/77 items supported");
                    String n=name();check(!fields.containsKey(n)&&fields.size()<MAX_FIELDS,"duplicate/too many fields "+n);
                    if(!eat("PIC"))expect("PICTURE");eat("IS");
                    Picture pic=picture();
                    if(eat("USAGE")){eat("IS");expect("DISPLAY");}else eat("DISPLAY");
                    Object initial=pic.numeric?BigDecimal.ZERO:"";
                    if(eat("VALUE")) {eat("IS");initial=literal();}
                    expect(".");fields.put(n,new Field(pic,pic.store(initial)));
                }}
            }
            check(files.keySet().equals(selects.keySet()),"SELECT requires matching FD");
            for(Selection sel:selects.values())if(sel.status!=null){
                Field fs=fields.get(sel.status);check(fs!=null&&!fs.pic.numeric&&fs.pic.width==2&&!recordOwners.containsKey(sel.status),"FILE STATUS requires PIC XX");
            }
            expect("PROCEDURE");expect("DIVISION");expect(".");
            while(!at("<EOF>")){
                if(!VERBS.contains(peek())){
                    String n=name();if(eat("SECTION")){}expect(".");
                    check(labels.putIfAbsent(n,code.size())==null,"duplicate paragraph "+n);
                } else {
                    while(!at(".")) code.add(statement());
                    expect(".");
                }
            }
            check(!code.isEmpty(),"empty PROCEDURE DIVISION");
            for(String target:targets)check(labels.containsKey(target),"unknown paragraph "+target);
            return new Program(fields,code,labels,files);
        }
        void addFile(String f,String record,Picture pic){
            check(!fields.containsKey(record)&&fields.size()<MAX_FIELDS,"duplicate/too many data items "+record);
            fields.put(record,new Field(pic,pic.store("")));
            recordOwners.put(record,f);files.put(f,new FileSpec(selects.get(f),record,pic.width));
        }
        String file(){String f=name();check(files.containsKey(f),"unknown file "+f);return f;}
        Object literal(){
            String x=take();
            if(quoted(x))return unquote(x);
            if(number(x))return new BigDecimal(x);
            if(Set.of("ZERO","ZEROS","ZEROES").contains(x))return BigDecimal.ZERO;
            if(Set.of("SPACE","SPACES").contains(x))return " ";
            throw new IllegalArgumentException("COBOL72: unsupported literal "+x);
        }
        Expr atom(){
            String x=peek();
            if(quoted(x)||number(x)||Set.of("ZERO","ZEROS","ZEROES","SPACE","SPACES").contains(x)){
                Object v=literal();return m->v;
            }
            String n=field();return m->m.values.get(n);
        }
        Expr factor(){
            if(eat("(")){Expr e=expression();expect(")");return e;}
            if(eat("-")){Expr e=factor();return m->decimal(e.get(m)).negate();}
            return atom();
        }
        Expr term(){
            Expr a=factor();
            while(at("*")||at("/")){String op=take();Expr l=a,r=factor();a=m->op.equals("*")?decimal(l.get(m)).multiply(decimal(r.get(m))):decimal(l.get(m)).divide(decimal(r.get(m)),31,RoundingMode.DOWN);}
            return a;
        }
        Expr expression(){
            Expr a=term();
            while(at("+")||at("-")){String op=take();Expr l=a,r=term();a=m->op.equals("+")?decimal(l.get(m)).add(decimal(r.get(m))):decimal(l.get(m)).subtract(decimal(r.get(m)));}
            return a;
        }
        boolean boundary(){return at(".")||at("ELSE")||at("<EOF>")||VERBS.contains(peek());}
        List<Statement> branch(){
            List<Statement> a=new ArrayList<>();
            while(!at(".")&&!at("ELSE")&&!at("<EOF>"))a.add(statement());
            check(!a.isEmpty(),"empty IF branch");return a;
        }
        Statement statement(){
            check(++depth<=64,"statement nesting limit");
            try{return parseStatement();}finally{depth--;}
        }
        Statement parseStatement(){
            String verb=take();
            switch(verb){
                case "MOVE": {
                    Expr v=atom();expect("TO");List<String> dst=new ArrayList<>();
                    do{dst.add(field());eat(",");}while(!boundary());
                    return m->{Object q=v.get(m);for(String n:dst)m.put(n,q);};
                }
                case "DISPLAY": {
                    List<Expr> a=new ArrayList<>();
                    do {
                        if(fields.containsKey(peek())){String n=field();a.add(m->fields.get(n).pic.display(m.values.get(n)));}
                        else a.add(atom());
                        eat(",");
                    }while(!boundary());
                    return m->{StringBuilder b=new StringBuilder();for(Expr e:a)b.append(render(e.get(m)));m.io.print(b.toString());};
                }
                case "ACCEPT": {
                    String dst=field();return m->{String s=m.io.input();check(s!=null,"end of input");m.put(dst,s);};
                }
                case "ADD": case "SUBTRACT": case "MULTIPLY": case "DIVIDE": {
                    Expr v=atom();expect(switch(verb){case "ADD"->"TO";case "SUBTRACT"->"FROM";case "MULTIPLY"->"BY";default->"INTO";});
                    String dst=field();String result=eat("GIVING")?field():dst;
                    return m->{BigDecimal a=decimal(m.values.get(dst)),b=decimal(v.get(m));
                        m.put(result,switch(verb){case "ADD"->a.add(b);case "SUBTRACT"->a.subtract(b);case "MULTIPLY"->a.multiply(b);default->a.divide(b,31,RoundingMode.DOWN);});};
                }
                case "COMPUTE": {
                    String dst=field();expect("=");Expr e=expression();return m->m.put(dst,e.get(m));
                }
                case "IF": {
                    Expr a=atom();eat("IS");boolean not=eat("NOT");String op=take();
                    if(op.equals("EQUAL")){eat("TO");op="=";}
                    else if(op.equals("GREATER")||op.equals("LESS")){eat("THAN");op=op.equals("GREATER")?">":"<";}
                    final String cmp=op;check(Set.of("=","<>",">","<",">=","<=").contains(cmp),"invalid relation");
                    Expr b=atom();List<Statement> yes=branch(),no=eat("ELSE")?branch():List.of();
                    return m->{Object x=a.get(m),y=b.get(m);int c=x instanceof BigDecimal&&y instanceof BigDecimal?decimal(x).compareTo(decimal(y)):render(x).stripTrailing().compareTo(render(y).stripTrailing());
                        boolean ok=switch(cmp){case "="->c==0;case "<>"->c!=0;case ">"->c>0;case "<"->c<0;case ">="->c>=0;default->c<=0;};
                        for(Statement s:(ok!=not?yes:no)){m.step();s.exec(m);}};
                }
                case "PERFORM": {
                    String n=name();targets.add(n);
                    boolean repeated=!boundary();
                    Expr times=repeated?atom():m->BigDecimal.ONE;
                    if(repeated)expect("TIMES");
                    return m->{int k=decimal(times.get(m)).intValueExact();check(k>=0&&k<=MAX_STEPS,"PERFORM count");for(int j=0;j<k;j++){m.step();m.perform(n);}};
                }
                case "OPEN": {
                    String mode=take();check(Set.of("INPUT","OUTPUT").contains(mode),"OPEN INPUT or OUTPUT");
                    String f=file();return m->m.open(f,mode);
                }
                case "READ": {
                    String f=file();String dst=eat("INTO")?field():null;
                    List<Statement> atEnd=List.of();
                    if(eat("AT")){expect("END");atEnd=branch();}
                    final List<Statement> onEnd=atEnd;
                    return m->{String status=m.read(f,dst);if(status.equals("10"))for(Statement st:onEnd){m.step();st.exec(m);}};
                }
                case "WRITE": {
                    String record=field(),f=recordOwners.get(record);check(f!=null,"WRITE requires an FD record");
                    Expr from=eat("FROM")?atom():null;
                    return m->{if(from!=null)m.put(record,from.get(m));m.write(f);};
                }
                case "CLOSE": {String f=file();return m->m.close(f);}
                case "GO": {eat("TO");String n=name();targets.add(n);return m->{throw new Jump(n);};}
                case "STOP": {expect("RUN");return m->{throw new Halt();};}
                default: throw new IllegalArgumentException("COBOL72: unsupported statement "+verb);
            }
        }
    }
    private static final class Jump extends RuntimeException {final String label;Jump(String n){label=n;}}
    private static final class Halt extends RuntimeException {}
    private static final class Machine {
        final Program p; final Devices io; final Map<String,Object> values=new HashMap<>();
        final Map<String,FileState> openFiles=new LinkedHashMap<>();
        int steps, calls;
        String status(String f,String value){
            String key=p.files.get(f).select.status;
            if(key!=null)put(key,value);
            else check(value.equals("00")||value.equals("10"),"file "+f+" status "+value);
            return value;
        }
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
        String read(String f,String dst){
            FileState state=openFiles.get(f);
            if(state==null||!state.mode.equals("INPUT"))return status(f,"47");
            if(state.pos>=state.rows.size())return status(f,"10");
            FileSpec spec=p.files.get(f);String row=state.rows.get(state.pos++);
            put(spec.record,row);
            if(dst!=null)put(dst,values.get(spec.record));
            return status(f,row.length()>spec.width?"04":"00");
        }
        void write(String f){
            FileState state=openFiles.get(f);
            if(state==null||!state.mode.equals("OUTPUT")){status(f,"48");return;}
            FileSpec spec=p.files.get(f);String row=render(values.get(spec.record));
            if(row.contains("\n")||row.contains("\r")||state.rows.size()>=65536||
               state.size+row.length()+1>4*1024*1024){status(f,"30");return;}
            state.rows.add(row);state.size+=row.length()+1;status(f,"00");
        }
        void close(String f){
            FileState state=openFiles.remove(f);
            if(state==null){status(f,"42");return;}
            if(state.mode.equals("OUTPUT")){
                try{io.write(state.id,String.join("\n",state.rows));}
                catch(RuntimeException e){status(f,"30");return;}
            }
            status(f,"00");
        }
        Machine(Program p,Devices io){this.p=p;this.io=Objects.requireNonNull(io);p.fields.forEach((k,v)->values.put(k,v.initial));}
        void step(){check(++steps<=MAX_STEPS,"instruction limit");}
        void put(String n,Object v){values.put(n,p.fields.get(n).pic.store(v));}
        void perform(String n){
            check(++calls<=64,"PERFORM nesting limit");
            try {
                int start=p.labels.get(n),end=p.code.size();
                for(int label:p.labels.values())if(label>start&&label<end)end=label;
                for(int j=start;j<end;j++){step();p.code.get(j).exec(this);}
            }finally{calls--;}
        }
        int run(){
            int pc=0;
            try{
                while(pc<p.code.size()){
                    step();
                    try{p.code.get(pc++).exec(this);}catch(Jump j){pc=p.labels.get(j.label);}
                }
            }catch(Halt h){ /* normal STOP RUN */ }
            int rc=0;
            for(String f:new ArrayList<>(openFiles.keySet())){
                close(f);String key=p.files.get(f).select.status;
                if(key!=null&&!values.get(key).equals("00"))rc=8;
            }
            return rc;
        }
    }
}
