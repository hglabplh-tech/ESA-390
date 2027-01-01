package esa390.dasd;

import java.util.*;
import java.util.function.*;
import java.util.regex.*;

/** Each command or JCL step supplies its own DD resolver. No guest can pass a host path. */
public final class Keyed implements AutoCloseable {
    private static final ThreadLocal<Keyed> ACTIVE = new ThreadLocal<>();
    private final Keyed parent;
    private final Function<String[],String[]> access;
    private final Map<String,String> values = new HashMap<>();
    private static final Pattern COMMAND=Pattern.compile(
        "(?i)(READ|WRITE|UPDATE|DELETE)\\s+([A-Z@$#][A-Z0-9@$#]{0,7})"+
        "(?:\\s+KEY\\s+:([\\w-]+))?(?:\\s+(FROM|INTO)\\s+:([\\w-]+))?");
    public Keyed(Function<String[],String[]> access) {
        this.access=access;
        parent=ACTIVE.get();
        ACTIVE.set(this);
    }
    public static Keyed current(){return Objects.requireNonNull(ACTIVE.get(),"No VSAM scope");}
    @Override public void close(){if(parent==null)ACTIVE.remove();else ACTIVE.set(parent);}
    public void bind(String name,String value){values.put(name.toUpperCase(Locale.ROOT),value);}
    public String get(String name){return values.getOrDefault(name.toUpperCase(Locale.ROOT),"");}
    public int run(String cmd){return execute(cmd,values::get,values::put);}
    /** Bind scalars before dispatch and only copy a successful read into guest storage. */
    public int execute(String text,Function<String,String> read,BiConsumer<String,String> write){
        Matcher m=COMMAND.matcher(text.trim().toUpperCase(Locale.ROOT));
        if(!m.matches())return 20;
        String op=m.group(1),dd=m.group(2),key=m.group(3),dir=m.group(4),row=m.group(5);
        boolean input=op.equals("READ"), delete=op.equals("DELETE");
        if((input||delete)!=(key!=null) || !Objects.equals(dir,input?"INTO":delete?null:"FROM"))return 20;
        String[] result=access.apply(new String[]{dd,op,key==null?null:read.apply(key),
            input||delete?null:read.apply(row)});
        int rc=Integer.parseInt(result[0]);
        if(input && rc==0)write.accept(row,result[1]);
        return rc;
    }
}
