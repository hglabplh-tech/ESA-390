package esa390.sql;

import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

/** Translate SQL before the native guest parser. Keep text in the compiled deck, never credentials. */
public final class Embedded {
    private Embedded(){}
    private static final Pattern HOST=Pattern.compile("'(?:''|[^'])*'|:([a-zA-Z_][a-zA-Z0-9_-]*)");
    static String normalize(String s){return s.trim().replaceAll("[\\r\\n]+[ \\t]*"," ");}
    public static String translate(String source,String lang){
        return translate(source,lang,null);
    }
    /** Capture SQL in encounter order for job-local DBRM preparation. */
    public static String translate(String source,String lang,List<String> statements){
        boolean cob=lang.equals("COBOL"),c=lang.equals("C");
        String atom="'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"";
        String stmt="\\bEXEC\\s+(SQL|VSAM)\\s+("+ (cob?"[\\s\\S]*?":"(?:'(?:''|[^'])*'|[^;'])*") +")"+(cob?"\\s+END-EXEC\\b":";");
        Pattern re=Pattern.compile("(?is)/\\*.*?\\*/|"+(c?"//[^\\n]*|":"")+atom+"|"+stmt);
        return re.matcher(source).replaceAll(m->{
            if(m.group(1)==null)return Matcher.quoteReplacement(m.group());
            String sql=normalize(m.group(2));
            if(m.group(1).equalsIgnoreCase("VSAM")){
                if(cob)return "VSMCALL '"+HexFormat.of().formatHex(sql.getBytes(StandardCharsets.UTF_8))+"'";
                return Matcher.quoteReplacement(nativeCode(source,sql,c).replace("SQLCODE","VSAMRC")
                    .replace("sqlrun(","vsmrun(").replace("sqlbind","vsmbind").replace("sqltext(","vsmtext(")
                    .replace("SQLRUN(","VSMRUN(").replace("SQLBIND(","VSMBIND(").replace("SQLGET(","VSMGET("));
            }
            if(statements!=null)statements.add(sql);
            if(sql.matches("(?i)(BEGIN|END) DECLARE SECTION"))return "";
            if(sql.equalsIgnoreCase("INCLUDE SQLCA"))
                return cob?"77 SQLCODE PIC S9(9)":c?"int SQLCODE;":"DCL SQLCODE FIXED BIN(31);";
            if(cob)return "SQLCALL '"+HexFormat.of().formatHex(sql.getBytes(StandardCharsets.UTF_8))+"'";
            return Matcher.quoteReplacement(nativeCode(source,sql,c));
        });
    }
    private static String nativeCode(String src,String sql,boolean c){
        Set<String> in=new LinkedHashSet<>(),out=new LinkedHashSet<>();
        Matcher m=HOST.matcher(sql);
        while(m.find())if(m.group(1)!=null){
            boolean dest=sql.substring(0,m.start()).matches("(?is).*\\bINTO\\s+(?::[A-Za-z0-9_-]+\\s*,\\s*)*");
            (dest?out:in).add(m.group(1));
        }
        StringBuilder b=new StringBuilder(c?"{":"DO; ");
        for(String id:in){
            if(c){
                boolean chars=Pattern.compile("\\bchar\\s*\\*?\\s*"+Pattern.quote(id)+"\\b").matcher(src).find();
                b.append(chars?"sqlbinds(":"sqlbindi(").append("\""+id+"\","+id+");");
            } else b.append("SQLCODE=SQLBIND('"+id+"',"+id+");");
        }
        b.append("SQLCODE=").append(c?"sqlrun(\""+sql.replace("\\","\\\\").replace("\"","\\\"")+"\");":"SQLRUN('"+sql.replace("'","''")+"');");
        for(String id:out){
            if(!c)b.append("IF SQLCODE=0 THEN "+id+"=SQLGET('"+id+"');");
            else {
                Matcher a=Pattern.compile("\\bchar\\s+"+Pattern.quote(id)+"\\s*\\[\\s*([0-9]+)\\s*\\]").matcher(src);
                b.append("if(SQLCODE==0) ");
                if(a.find())b.append("SQLCODE=sqltext(\""+id+"\","+id+",sizeof("+id+"));");
                else b.append(id+"=sqlint(\""+id+"\");");
            }
        }
        return b.append(c?"}":" END;").toString();
    }
}
