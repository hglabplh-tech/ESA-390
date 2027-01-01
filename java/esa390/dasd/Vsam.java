// See VSAM.md in the project root.
package esa390.dasd;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Logical access methods on ESADASD, independent of the ISA and guest language. */
public final class Vsam implements AutoCloseable {
    /** Supported logical dataset organizations. */
    public enum Org {
        /** Catalog records. */
        CATALOG,
        /** Key-sequenced records. */
        KSDS,
        /** Entry-sequenced records. */
        ESDS,
        /** Fixed relative records. */
        RRDS,
        /** Variable relative records. */
        VRRDS,
        /** Linear pages. */
        LDS, AIX, PATH, NONUNIQUE
    }
    /**
     * Catalog attributes and record key layout.
     * @param name member or dataset name
     * @param catalog catalog containing the definition
     * @param org logical dataset organization
     * @param average average record length in bytes
     * @param max largest allowed record length in bytes
     * @param keyLength key length in bytes
     * @param keyOffset zero-based key offset in the record
     */
    public record Spec(String name, String catalog, Org org, int average, int max,
                       int keyLength, int keyOffset) {}
    /**
     * Logical VSAM record with its access key and address.
     * @param address logical address in the selected organization
     * @param key record key bytes
     * @param data record payload in guest encoding
     */
    public record Row(long address, byte[] key, byte[] data) {}
    /** Guest-visible VSAM failure with a numeric feedback code. */
    public static final class Feedback extends IOException {
        /** Serialization format version. */
        private static final long serialVersionUID=1L;
        /** Guest feedback code. */
        public final int code;
        /**
         * Attach the supplied feedback code to the diagnostic.
         * @param code guest feedback code
         * @param message diagnostic returned to the caller
         */
        public Feedback(int code,String message) { super(message); this.code=code; }
    }
    /**
     * Report a VSAM feedback code when a precondition fails.
     * @param ok condition required to proceed
     * @param code guest feedback code
     * @param msg diagnostic if validation fails
     * @throws Feedback if the request violates a cluster constraint
     */
    private static void check(boolean ok, int code,String msg) throws Feedback {
        if(!ok) throw new Feedback(code,msg);
    }
    /** Signature identifying this on-disk format. */
    private static final long MAGIC=0x45535653414d0001L;
    /** Default catalog name. */
    private static final String DEFAULT="MASTER";
    /** Volume containing the cluster. */
    private final Volume v;
    /** Catalog definition of the open cluster. */
    public final Spec spec;
    /** Cluster identity captured at open time. */
    private final UUID generation;
    /** Physical record width in bytes. */
    private final int width;
    /** Whether the cluster handle has been released. */
    private boolean closed;
    /** Encoded search key for the next sequential operation. */
    private byte[] cursor;
    /**
     * Definition and unique identity persisted in record zero.
     * @param spec cluster definition
     * @param id unique cluster generation
     */
    private record Header(Spec spec,UUID id) {}
    /**
     * Check the declared geometry before using it for record addressing.
     * @param s cluster definition
     * @throws Feedback if the request violates a cluster constraint
     */
    private static void validate(Spec s) throws Feedback {
        check(s.average>0 && s.average<=s.max && s.max<=32748,16,"Bad RECORDSIZE");
        if(s.org==Org.KSDS || s.org==Org.AIX || s.org==Org.NONUNIQUE)
            check(s.keyLength>=1 && s.keyLength<=255 && s.keyOffset>=0 &&
                  s.keyOffset<=s.max-s.keyLength,16,"Bad KEYS");
        else check(s.keyLength==0 && s.keyOffset==0,16,"KEYS requires KSDS");
        if(s.org==Org.RRDS) check(s.average==s.max,16,"RRDS requires fixed records");
        if(s.org==Org.LDS) check(s.average==4096 && s.max==4096,16,"LDS uses 4K pages");
    }
    /**
     * Encode the cluster definition, identity and physical width.
     * @param s cluster definition
     * @param id unique cluster generation
     * @param width physical record width in bytes
     * @return encoded header padded to the physical record width
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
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
    /**
     * Recover the cluster definition and identifier from the volume.
     * @param v volume containing the catalog
     * @param name member or dataset name
     * @return cluster definition and generation identifier
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static Header readHeader(Volume v,String name) throws IOException {
        Volume.Entry e=v.info(name);
        check(!e.variable() && e.count()>0 && e.lrecl()>=128,8,"Not VSAM");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(v.record(name,0)))) {
            check(in.readLong()==MAGIC,8,"Not VSAM");
            Spec s=new Spec(name,in.readUTF(),Org.valueOf(in.readUTF()),in.readInt(),in.readInt(),in.readInt(),in.readInt());
            validate(s);
            check(e.lrecl()==Math.max(128,s.max+12),16,"Bad VSAM geometry");
            return new Header(s,new UUID(in.readLong(),in.readLong()));
        }
    }
    /**
     * Enumerates VSAM definitions in the volume catalog.
     * @param v volume containing the catalog
     * @return cataloged cluster definitions
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static List<Spec> list(Volume v) throws IOException {
        synchronized(v) {
            List<Spec> all=new ArrayList<>();
            for(Volume.Entry e:v.directory())
                if(!e.variable() && e.count()>0 && e.lrecl()>=128 && ByteBuffer.wrap(v.record(e.name(),0)).getLong()==MAGIC)
                    all.add(readHeader(v,e.name()).spec);
            return List.copyOf(all);
        }
    }
    /**
     * Creates a catalog entry and its data allocation.
     * @param v volume containing the catalog
     * @param s cluster definition
     * @param tracks number of tracks in the extent
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static void define(Volume v,Spec s,int tracks) throws IOException {
        synchronized(v) {
            validate(s);
            check(!DEFAULT.equals(s.name),16,"MASTER is reserved");
            if(s.org==Org.AIX || s.org==Org.NONUNIQUE) {
                try(Vsam base=new Vsam(v,s.catalog)) {
                    check(base.spec.org==Org.KSDS || base.spec.org==Org.ESDS,16,"Invalid alternate base");
                    check(s.max==base.spec.max,16,"Invalid alternate geometry");
                    validateAlternate(s,base.scan());
                }
            } else if(s.org==Org.PATH) {
                Org related=readHeader(v,s.catalog).spec.org;
                check(related==Org.AIX || related==Org.NONUNIQUE,16,"Expected alternate index");
            } else if(!DEFAULT.equals(s.catalog))
                check(readHeader(v,s.catalog).spec.org==Org.CATALOG,8,"Unknown catalog");
            int w=Math.max(128,s.max+12);
            byte[] hdr=header(s,UUID.randomUUID(),w);
            v.create(s.name,-1,tracks,w);
            try {v.store(s.name,List.of(hdr),false);}
            catch(IOException|RuntimeException ex) {v.delete(s.name);throw ex;}
        }
    }
    /**
     * Removes the cluster definition and its data allocation.
     * @param v volume containing the catalog
     * @param name member or dataset name
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static void drop(Volume v,String name) throws IOException {
        synchronized(v) {
            readHeader(v,name);
                for(Spec s:list(v)) check(!s.catalog.equals(name),16,"Catalog not empty");
            v.delete(name);
        }
    }
    /**
     * Opens a catalogued cluster and prepares the access cursor.
     * @param volume volume containing the cluster
     * @param name member or dataset name
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public Vsam(Volume volume,String name) throws IOException {
        v=volume;
        synchronized(v) {
            Header h=readHeader(v,name);
            spec=h.spec; generation=h.id; width=v.info(name).lrecl();
            check(spec.org!=Org.CATALOG && spec.org!=Org.AIX && spec.org!=Org.NONUNIQUE && spec.org!=Org.PATH,16,"Cannot open a catalog for data");
        }
    }
    /**
     * Encode the sort key appropriate to this cluster organization.
     * @param address logical address in the selected organization
     * @param key record key bytes
     * @return sortable binary representation of the key or address
     * @throws Feedback if the request violates a cluster constraint
     */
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
    /**
     * Extract the key bytes using the declared offset and length.
     * @param data record payload in guest encoding
     * @return key slice, or an empty array for an unkeyed organization
     * @throws Feedback if the request violates a cluster constraint
     */
    private byte[] keyOf(byte[] data) throws Feedback {
        check(data!=null && data.length>0 && data.length<=spec.max &&
              (spec.average!=spec.max || data.length==spec.max),16,"Wrong record length");
        if(spec.org!=Org.KSDS) return new byte[0];
        check(data.length>=spec.keyOffset+spec.keyLength,16,"Short record for key");
        return Arrays.copyOfRange(data,spec.keyOffset,spec.keyOffset+spec.keyLength);
    }
    /**
     * Reconstruct the ordered record map for the current cluster.
     * @return ordered records indexed by access key
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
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
    /** Rebuild unique key projections before publishing any base change. */
    private static void validateAlternate(Spec a, Collection<Row> rows) throws Feedback {
        Set<byte[]> keys=new TreeSet<>(Arrays::compareUnsigned);
        int end=a.keyOffset+a.keyLength;
        for(Row row:rows) {
            check(row.data.length>=end,16,"Record shorter than alternate key");
            check(a.org==Org.NONUNIQUE || keys.add(Arrays.copyOfRange(row.data,a.keyOffset,end)),12,"Duplicate alternate key");
        }
    }

    /** Empty a cluster only on an explicit OPEN_WRITE. */
    public void clear() throws IOException {
        synchronized(v) {var rows=load(); rows.clear(); save(rows); rewind();}
    }

    /**
     * Persist the revised entries in the backing volume.
     * @param rows records indexed by encoded access key
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private void save(NavigableMap<byte[],Row> rows) throws IOException {
        if(spec.org==Org.KSDS || spec.org==Org.ESDS)
            for(Spec a:list(v)) if((a.org==Org.AIX || a.org==Org.NONUNIQUE) && a.catalog.equals(spec.name))
                validateAlternate(a,rows.values());
        List<byte[]> out=new ArrayList<>();
        out.add(header(spec,generation,width));
        for(Row r:rows.values()) out.add(ByteBuffer.allocate(width).putLong(r.address)
            .putInt(r.data.length).put(r.data).array());
        try {v.store(spec.name,out,false);}
        catch(IllegalArgumentException ex) {throw new Feedback(20,ex.getMessage());}
    }
    /**
     * Compare the current KSDS with a region snapshot before publishing one complete unit of work.
     * @param before expected records before publication
     * @param after replacement records in access order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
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
    /**
     * Looks up the requested record according to the cluster organization.
     * @param address logical address in the selected organization
     * @param key record key bytes
     * @return matching row
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public Row get(long address,byte[] key) throws IOException {
        synchronized(v) {
            Row r=load().get(index(address,key)); check(r!=null,8,"Not found");return r;
        }
    }
    /**
     * Inserts a record using the key or position required by the cluster.
     * @param address encoded cylinder and head
     * @param data record payload in guest encoding
     * @return inserted row with its assigned address
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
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
    /**
     * Replaces the selected record while preserving the cluster organization.
     * @param address logical address in the selected organization
     * @param key record key bytes
     * @param data record payload in guest encoding
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public void update(long address,byte[] key,byte[] data) throws IOException {
        synchronized(v) {
            var rows=load(); byte[] ix=index(address,key); Row old=rows.get(ix);
            check(old!=null,8,"Not found"); byte[] newKey=keyOf(data);
            check(Arrays.equals(old.key,newKey),16,"Key change");
            check(spec.org!=Org.ESDS || old.data.length==data.length,16,"ESDS length change");
            rows.put(ix,new Row(old.address,newKey,data.clone())); save(rows);
        }
    }
    /**
     * Removes the selected record from the cluster.
     * @param address logical address in the selected organization
     * @param key record key bytes
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public void erase(long address,byte[] key) throws IOException {
        synchronized(v) {
            check(spec.org!=Org.ESDS && spec.org!=Org.LDS,16,"ERASE not supported");
            var rows=load(); check(rows.remove(index(address,key))!=null,8,"Not found"); save(rows);
        }
    }
    /**
     * Positions the cursor for the following sequential read.
     * @param address logical address in the selected organization
     * @param key record key bytes
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public void point(long address,byte[] key) throws IOException {
        synchronized(v) {
            var rows=load(); byte[] ix=index(address,key);
            check(rows.ceilingKey(ix)!=null,8,"No key at or above target");
            cursor=ix; exclusive=false;
        }
    }
    /** Whether to skip the current key on the next read. */
    private boolean exclusive;
    /** Resets the sequential cursor to the beginning. */
    public void rewind() {synchronized(v) {cursor=null; exclusive=false;}}
    /**
     * Returns the next sequential record and advances the cursor.
     * @return next row in access order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public Row next() throws IOException {return next(Integer.MAX_VALUE);}
    /**
     * Returns the next sequential record and advances the cursor.
     * @param capacity maximum number of bytes accepted by the caller
     * @return next row in access order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public Row next(int capacity) throws IOException {
        synchronized(v) {
            var rows=load();
            var e=cursor==null?rows.firstEntry():(exclusive?rows.higherEntry(cursor):rows.ceilingEntry(cursor));
            check(e!=null,4,"End of file"); check(e.getValue().data.length<=capacity,16,"Buffer short");
            cursor=e.getKey().clone(); exclusive=true; return e.getValue();
        }
    }
    /**
     * Collects the records in access order.
     * @return snapshot of all rows in access order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public List<Row> scan() throws IOException {synchronized(v){return List.copyOf(load().values());}}
    /** Releases the backing file or volume handle. */
    public void close() {synchronized(v){closed=true;}}
}
