package esa390.dasd;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Logical access methods on ESADASD, independent of the ISA and guest language. */
public final class Vsam implements AutoCloseable {
    public enum Org { CATALOG, KSDS, ESDS, RRDS, VRRDS, LDS }
    public record Spec(String name, String catalog, Org org, int average, int max,
                       int keyLength, int keyOffset) {}
    public record Row(long address, byte[] key, byte[] data) {}
    public static final class Feedback extends IOException {
        private static final long serialVersionUID=1L;
        public final int code;
        public Feedback(int code,String message) { super(message); this.code=code; }
    }
    /** Report a VSAM feedback code when a precondition fails. */
    private static void check(boolean ok, int code,String msg) throws Feedback {
        if(!ok) throw new Feedback(code,msg);
    }
    private static final long MAGIC=0x45535653414d0001L;
    private static final String DEFAULT="MASTER";
    private final Volume v;
    public final Spec spec;
    private final UUID generation;
    private final int width;
    private boolean closed;
    private byte[] cursor;
    private record Header(Spec spec,UUID id) {}
    /** Check the declared geometry before using it for record addressing. */
    private static void validate(Spec s) throws Feedback {
        check(s.average>0 && s.average<=s.max && s.max<=32748,16,"Bad RECORDSIZE");
        if(s.org==Org.KSDS)
            check(s.keyLength>=1 && s.keyLength<=255 && s.keyOffset>=0 &&
                  s.keyOffset<=s.max-s.keyLength,16,"Bad KEYS");
        else check(s.keyLength==0 && s.keyOffset==0,16,"KEYS requires KSDS");
        if(s.org==Org.RRDS) check(s.average==s.max,16,"RRDS requires fixed records");
        if(s.org==Org.LDS) check(s.average==4096 && s.max==4096,16,"LDS uses 4K pages");
    }
    /** Encode the cluster definition, identity and physical width. */
    private static byte[] header(Spec s,UUID id,int width) throws IOException {
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buf)) {
            out.writeLong(MAGIC); out.writeUTF(s.catalog); out.writeUTF(s.org.name());
            out.writeInt(s.average); out.writeInt(s.max); out.writeInt(s.keyLength); out.writeInt(s.keyOffset);
            out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits());
        }
        check(buf.size()<=width,16,"Header too large");
        return Arrays.copyOf(buf.toByteArray(),width);
    }
    /** Recover the cluster definition and identifier from the volume. */
    private static Header readHeader(Volume v,String name) throws IOException {
        Volume.Entry e=v.info(name);
        check(e.count()>0 && e.lrecl()>=128,8,"Not VSAM");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(v.record(name,0)))) {
            check(in.readLong()==MAGIC,8,"Not VSAM");
            Spec s=new Spec(name,in.readUTF(),Org.valueOf(in.readUTF()),in.readInt(),in.readInt(),in.readInt(),in.readInt());
            validate(s);
            check(e.lrecl()==Math.max(128,s.max+12),16,"Bad VSAM geometry");
            return new Header(s,new UUID(in.readLong(),in.readLong()));
        }
    }
    /** Enumerates VSAM definitions in the volume catalog. */
    public static List<Spec> list(Volume v) throws IOException {
        synchronized(v) {
            List<Spec> all=new ArrayList<>();
            for(Volume.Entry e:v.directory())
                if(e.count()>0 && e.lrecl()>=128 && ByteBuffer.wrap(v.record(e.name(),0)).getLong()==MAGIC)
                    all.add(readHeader(v,e.name()).spec);
            return List.copyOf(all);
        }
    }
    /** Creates a catalog entry and its data allocation. */
    public static void define(Volume v,Spec s,int tracks) throws IOException {
        synchronized(v) {
            validate(s);
            check(!DEFAULT.equals(s.name),16,"MASTER is reserved");
            if(!DEFAULT.equals(s.catalog))
                check(readHeader(v,s.catalog).spec.org==Org.CATALOG,8,"Unknown catalog");
            int w=Math.max(128,s.max+12);
            byte[] hdr=header(s,UUID.randomUUID(),w);
            v.create(s.name,-1,tracks,w);
            try {v.store(s.name,List.of(hdr),false);}
            catch(IOException|RuntimeException ex) {v.delete(s.name);throw ex;}
        }
    }
    /** Removes the cluster definition and its data allocation. */
    public static void drop(Volume v,String name) throws IOException {
        synchronized(v) {
            if(readHeader(v,name).spec.org==Org.CATALOG)
                for(Spec s:list(v)) check(!s.catalog.equals(name),16,"Catalog not empty");
            v.delete(name);
        }
    }
    /** Opens a catalogued cluster and prepares the access cursor. */
    public Vsam(Volume volume,String name) throws IOException {
        v=volume;
        synchronized(v) {
            Header h=readHeader(v,name);
            spec=h.spec; generation=h.id; width=v.info(name).lrecl();
            check(spec.org!=Org.CATALOG,16,"Cannot open a catalog for data");
        }
    }
    /** Encode the sort key appropriate to this cluster organization. */
    private byte[] index(long address,byte[] key) throws Feedback {
        if(spec.org==Org.KSDS) {
            check(key!=null && key.length==spec.keyLength,16,"Wrong key length");
            return key.clone();
        }
        check(address>=0 && address<=0xffffffffL,16,"Bad address");
        if(spec.org==Org.RRDS || spec.org==Org.VRRDS) check(address>0,16,"RRN starts at 1");
        if(spec.org==Org.LDS) check(address%4096==0,16,"Unaligned linear address");
        return ByteBuffer.allocate(4).putInt((int)address).array();
    }
    /** Extract the key bytes using the declared offset and length. */
    private byte[] keyOf(byte[] data) throws Feedback {
        check(data!=null && data.length>0 && data.length<=spec.max &&
              (spec.average!=spec.max || data.length==spec.max),16,"Wrong record length");
        if(spec.org!=Org.KSDS) return new byte[0];
        check(data.length>=spec.keyOffset+spec.keyLength,16,"Short record for key");
        return Arrays.copyOfRange(data,spec.keyOffset,spec.keyOffset+spec.keyLength);
    }
    /** Reconstruct the ordered record map for the current cluster. */
    private NavigableMap<byte[],Row> load() throws IOException {
        check(!closed && generation.equals(readHeader(v,spec.name).id),16,"Closed or stale handle");
        NavigableMap<byte[],Row> rows=new TreeMap<>(Arrays::compareUnsigned);
        int n=v.info(spec.name).count();
        for(int i=1;i<n;i++) {
            ByteBuffer b=ByteBuffer.wrap(v.record(spec.name,i));
            long a=b.getLong(); int len=b.getInt();
            check(len>0 && len<=spec.max,16,"Corrupt record");
            byte[] data=new byte[len]; b.get(data);
            byte[] key=keyOf(data);
            check(rows.put(index(a,key),new Row(a,key,data))==null,16,"Duplicate cluster entry");
        }
        return rows;
    }
    /** Persist the revised entries in the backing volume. */
    private void save(NavigableMap<byte[],Row> rows) throws IOException {
        List<byte[]> out=new ArrayList<>();
        out.add(header(spec,generation,width));
        for(Row r:rows.values()) out.add(ByteBuffer.allocate(width).putLong(r.address)
            .putInt(r.data.length).put(r.data).array());
        try {v.store(spec.name,out,false);}
        catch(IllegalArgumentException ex) {throw new Feedback(20,ex.getMessage());}
    }
    /** Compare the current KSDS with a region snapshot before publishing one complete unit of work. */
    public void publish(List<byte[]> before, List<byte[]> after) throws IOException {
        synchronized(v) {
            check(spec.org==Org.KSDS,16,"KSDS required");
            var current=load();
            check(current.size()==before.size(),16,"Changed file size");
            for(byte[] b:before) {
                Row previous=current.remove(keyOf(b));
                check(previous!=null && Arrays.equals(previous.data,b),16,"Stale region snapshot");
            }
            for(byte[] b:after) {
                byte[] key=keyOf(b);
                check(current.putIfAbsent(key,new Row(0,key,b.clone()))==null,12,"Duplicate key");
            }
            save(current);
        }
    }
    /** Looks up the requested record according to the cluster organization. */
    public Row get(long address,byte[] key) throws IOException {
        synchronized(v) {
            Row r=load().get(index(address,key)); check(r!=null,8,"Not found");return r;
        }
    }
    /** Inserts a record using the key or position required by the cluster. */
    public Row put(long address,byte[] data) throws IOException {
        synchronized(v) {
            var rows=load();
            byte[] key=keyOf(data);
            if(spec.org==Org.ESDS) {
                Row prev=rows.isEmpty()?null:rows.lastEntry().getValue();
                address=prev==null?0:prev.address+prev.data.length;
            } else if(spec.org==Org.KSDS) address=0;
            Row r=new Row(address,key,data.clone());
            check(rows.putIfAbsent(index(address,key),r)==null,12,"Duplicate key or address");
            save(rows);return r;
        }
    }
    /** Replaces the selected record while preserving the cluster organization. */
    public void update(long address,byte[] key,byte[] data) throws IOException {
        synchronized(v) {
            var rows=load(); byte[] ix=index(address,key); Row old=rows.get(ix);
            check(old!=null,8,"Not found"); byte[] newKey=keyOf(data);
            check(Arrays.equals(old.key,newKey),16,"Key change");
            check(spec.org!=Org.ESDS || old.data.length==data.length,16,"ESDS length change");
            rows.put(ix,new Row(old.address,newKey,data.clone())); save(rows);
        }
    }
    /** Removes the selected record from the cluster. */
    public void erase(long address,byte[] key) throws IOException {
        synchronized(v) {
            check(spec.org!=Org.ESDS && spec.org!=Org.LDS,16,"ERASE not supported");
            var rows=load(); check(rows.remove(index(address,key))!=null,8,"Not found"); save(rows);
        }
    }
    /** Positions the cursor for the following sequential read. */
    public void point(long address,byte[] key) throws IOException {
        synchronized(v) {
            var rows=load(); byte[] ix=index(address,key);
            check(rows.ceilingKey(ix)!=null,8,"No key at or above target");
            cursor=ix; exclusive=false;
        }
    }
    private boolean exclusive;
    /** Resets the sequential cursor to the beginning. */
    public void rewind() {synchronized(v) {cursor=null; exclusive=false;}}
    /** Returns the next sequential record and advances the cursor. */
    public Row next() throws IOException {return next(Integer.MAX_VALUE);}
    /** Returns the next sequential record and advances the cursor. */
    public Row next(int capacity) throws IOException {
        synchronized(v) {
            var rows=load();
            var e=cursor==null?rows.firstEntry():(exclusive?rows.higherEntry(cursor):rows.ceilingEntry(cursor));
            check(e!=null,4,"End of file"); check(e.getValue().data.length<=capacity,16,"Buffer short");
            cursor=e.getKey().clone(); exclusive=true; return e.getValue();
        }
    }
    /** Collects the records in access order. */
    public List<Row> scan() throws IOException {synchronized(v){return List.copyOf(load().values());}}
    /** Releases the backing file or volume handle. */
    public void close() {synchronized(v){closed=true;}}
}
