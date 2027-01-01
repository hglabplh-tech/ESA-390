package esa390.sql;

import java.sql.*;
import java.util.*;
import java.util.function.*;
import java.util.regex.*;

/** One authenticated invocation owns one JDBC unit of work. Nested tasks restore their parent. */
public final class Sql implements AutoCloseable {
    private static final ThreadLocal<Sql> CURRENT=new ThreadLocal<>();
    private final Sql parent;
    private final String uid;
    private final boolean cics;
    private Connection db;
    private final Map<String,PreparedStatement> plans=new HashMap<>();
    private final Map<String,String> cursors=new HashMap<>();
    private final Map<String,ResultSet> results=new HashMap<>();
    private final Map<String,String> vars=new HashMap<>();
    private boolean failed;
    private int code,count;
    private String state="00000",message="";
    private Sql(String uid,boolean cics){this.uid=uid;this.cics=cics;parent=CURRENT.get();CURRENT.set(this);}
    public static Sql enter(String uid){return new Sql(uid,false);}
    public static Sql task(){return new Sql(active()?current().uid:null,true);}
    public static Sql current(){return Objects.requireNonNull(CURRENT.get(),"No SQL invocation");}
    public static boolean active(){return CURRENT.get()!=null;}
    public String user(){return uid;}
    public int code(){return code;}
    public String state(){return state;}
    public int count(){return count;}
    public String message(){return message;}
    public void bind(String name,String value){vars.put(upper(name),value);}
    public String get(String name){return vars.getOrDefault(upper(name),"");}
    public int run(String sql){return execute(sql,vars::get,vars::put);}
    private static String upper(String x){return x.toUpperCase(Locale.ROOT);}
    private static SQLException error(String text,String state){return new SQLException(text,state);}
    private static Matcher match(String pattern,String text){return Pattern.compile(pattern,Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(text);}
    private static final String ID="([A-Za-z][A-Za-z0-9_]*)";
    private static final String HOST=":[A-Za-z_][A-Za-z0-9_-]*";
    private static final Pattern TOKENS=Pattern.compile("'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|`[^`]*`|"+HOST);
    /** Replace host parameters outside SQL literals with JDBC placeholders. */
    private static String params(String sql,List<String> args,Function<String,String> read){
        return TOKENS.matcher(sql).replaceAll(m->{
            if(!m.group().startsWith(":"))return Matcher.quoteReplacement(m.group());
            args.add(read.apply(upper(m.group().substring(1))));
            return "?";
        });
    }
    private static List<String> names(String list)throws SQLException{
        List<String> ids=new ArrayList<>();
        if(list!=null)for(String x:list.trim().split("\\s*,\\s*",-1)){
            if(!x.matches(HOST))throw error("Expected :host variable","42601");
            ids.add(upper(x.substring(1)));
        }
        return ids;
    }
    /** Guest DDL and transaction control cannot bypass the CICS coordinator. */
    private PreparedStatement prepare(String sql)throws SQLException{
        if(sql.length()>65536)throw error("Statement too large","54000");
        String shape=TOKENS.matcher(sql).replaceAll("?");
        if(!match("\\s*(SELECT|INSERT|UPDATE|DELETE)\\b.*",sql).matches()
           ||shape.contains(";")||shape.contains("/*")||shape.contains("--")||shape.contains("#")
           ||sql.contains("\\")||match("\\b(OUTFILE|DUMPFILE|LOAD_FILE|CALL)\\b",shape).find())
            throw error("Use a single SELECT, INSERT, UPDATE or DELETE","42501");
        PreparedStatement p=db.prepareStatement(sql);
        p.setQueryTimeout(15);p.setMaxRows(10001);
        return p;
    }
    private ResultSet send(PreparedStatement p,List<String> args)throws SQLException{
        p.clearParameters();
        for(int i=0;i<args.size();i++)p.setString(i+1,args.get(i));
        if(p.execute())return p.getResultSet();
        count=p.getUpdateCount();return null;
    }
    private void row(ResultSet r,List<String> ids,BiConsumer<String,String> write,boolean one)throws SQLException{
        if(r==null||r.getMetaData().getColumnCount()!=ids.size())throw error("Result column count mismatch","07001");
        if(!r.next()){code=100;state="02000";return;}
        if(r.getRow()>10000)throw error("Cursor row limit","54000");
        List<String> data=new ArrayList<>();
        for(int i=1;i<=ids.size();i++){
            String v=r.getString(i);
            if(v==null)throw error("Use COALESCE for nullable results","22002");
            if(v.length()>65535)throw error("Result too long","22001");
            data.add(v);
        }
        if(one&&r.next())throw error("More than one row","21000");
        for(int i=0;i<ids.size();i++)write.accept(ids.get(i),data.get(i));
        count=1;
    }
    private void finish(boolean commit)throws SQLException{
        for(ResultSet rs:results.values())rs.close();
        results.clear();
        if(db!=null){if(commit)db.commit();else db.rollback();}
        failed=false;
    }
    public void sync(boolean commit)throws SQLException{
        if(commit&&failed){finish(false);throw error("SQL unit rolled back after error","40000");}
        finish(commit);
    }
    private void disconnect()throws SQLException{
        if(db==null)return;
        try{finish(false);}finally{try{db.close();}finally{db=null;plans.clear();cursors.clear();results.clear();}}
    }
    @Override public void close()throws SQLException{
        try{disconnect();}finally{if(parent==null)CURRENT.remove();else CURRENT.set(parent);}
    }
    /** SQLCA-style result. Database errors remain visible to the guest with their SQLSTATE. */
    public int execute(String text,Function<String,String> read,BiConsumer<String,String> write){
        code=count=0;message="";state="00000";
        try{dispatch(text.trim().replaceFirst("(?i)^EXEC\\s*SQL\\s+","").trim(),read,write);}
        catch(SQLException e){
            code=-Math.max(1,e.getErrorCode());state=Objects.toString(e.getSQLState(),"HY000");
            message=e.getErrorCode()==0 && e.getClass()==SQLException.class && !state.startsWith("08") ? e.getMessage():"SQL error "+code+" ("+state+")";
            if(cics)failed=true;
        }
        return code;
    }
    private void dispatch(String sql,Function<String,String> read,BiConsumer<String,String> write)throws SQLException{
        Matcher m;
        if((m=match("CONNECT(?: TO)? ("+HOST+")",sql)).matches()){
            String alias=read.apply(upper(m.group(1).substring(1)));
            if(alias==null||!alias.trim().matches("[A-Za-z][A-Za-z0-9_]{0,31}"))throw error("Invalid alias","42501");
            sql="CONNECT "+alias.trim();
        }
        if((m=match("CONNECT(?: TO)? "+ID,sql)).matches()){
            if(db!=null)throw error("Already connected","08002");
            db=Connections.guest(upper(m.group(1)),uid);return;
        }
        if(db==null)throw error("CONNECT required","08003");
        if(upper(sql).matches("(COMMIT|ROLLBACK)( WORK)?|DISCONNECT( CURRENT)?")){
            if(cics)throw error("Use EXEC CICS SYNCPOINT","25000");
            if(upper(sql).startsWith("DISCONNECT"))disconnect();else finish(upper(sql).startsWith("COMMIT"));return;
        }
        if((m=match("PREPARE "+ID+" FROM (.+)",sql)).matches()){
            String id=upper(m.group(1));String raw=dynamic(m.group(2),read);
            if(plans.size()>=64&&!plans.containsKey(id))throw error("Too many plans","54000");
            if(results.keySet().stream().anyMatch(k->id.equals(cursors.get(k))))throw error("Statement in use","24502");
            PreparedStatement old=plans.put(id,prepare(raw));if(old!=null)old.close();return;
        }
        if((m=match("DECLARE "+ID+" CURSOR FOR "+ID,sql)).matches()){
            if(results.containsKey(upper(m.group(1))))throw error("Cursor already open","24502");
            if(cursors.size()>=64)throw error("Too many cursors","54000");
            cursors.put(upper(m.group(1)),upper(m.group(2)));return;
        }
        if((m=match("FETCH(?: FROM)? "+ID+" INTO (.+)",sql)).matches()){
            ResultSet rs=results.get(upper(m.group(1)));if(rs==null)throw error("Cursor not open","24000");
            row(rs,names(m.group(2)),write,false);return;
        }
        if((m=match("CLOSE "+ID,sql)).matches()){
            ResultSet rs=results.remove(upper(m.group(1)));if(rs==null)throw error("Cursor not open","24000");rs.close();return;
        }
        List<String> args=new ArrayList<>();
        if((m=match("(OPEN|EXECUTE) "+ID+"(?: INTO (.*?))?(?: USING (.+))?",sql)).matches()){
            String id=upper(m.group(2));boolean open=m.group(1).equalsIgnoreCase("OPEN");
            PreparedStatement p=plans.get(open?cursors.get(id):id);
            if(p==null)throw error("Unknown statement","26000");
            if(results.keySet().stream().anyMatch(k->p==plans.get(cursors.get(k))))throw error("Cursor already open","24502");
            if(open&&results.containsKey(id))throw error("Cursor already open","24502");
            for(String key:names(m.group(4)))args.add(read.apply(key));
            if(open && p.getMetaData()==null)throw error("Cursor requires a query","24000");
            ResultSet rs=send(p,args);
            if(open){if(rs==null)throw error("Cursor requires a query","24000");results.put(id,rs);}
            else if(rs!=null)try(rs){row(rs,names(m.group(3)),write,true);}
            return;
        }
        if((m=match("EXECUTE IMMEDIATE (.+)",sql)).matches())sql=dynamic(m.group(1),read);
        List<String> ids=List.of();
        m=match("(SELECT .+?) INTO ("+HOST+"(?:\\s*,\\s*"+HOST+")*)( FROM .+)?",sql);
        if(m.matches()){ids=names(m.group(2));sql=m.group(1)+Objects.toString(m.group(3),"");}
        try(PreparedStatement p=prepare(params(sql,args,read));ResultSet rs=send(p,args)){
            if(rs!=null)row(rs,ids,write,true);
        }
    }
    private String dynamic(String source,Function<String,String> read)throws SQLException{
        String s=source.trim();
        if(s.matches(HOST)){String v=read.apply(upper(s.substring(1)));if(v!=null)return v.trim();}
        if(s.length()>=2&&s.startsWith("'")&&s.endsWith("'"))return s.substring(1,s.length()-1).replace("''","'");
        throw error("Expected SQL text or :host","42601");
    }
}
