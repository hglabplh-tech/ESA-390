// See DASD-JCL.md in the project root.
package esa390.dasd;

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardOpenOption.*;

/** VM-only track image. One contiguous extent per fixed or variable record dataset. */
public final class Volume implements AutoCloseable {
    /** System associated with the volume label. */
    public enum SystemType {
        /** MVS volume. */
        MVS,
        /** VSE volume. */
        VSE,
        /** OS volume. */
        OS
    }
    /**
     * Directory entry describing one stored member.
     * @param name member or dataset name
     * @param track first allocated track
     * @param tracks number of tracks in the extent
     * @param lrecl maximum logical record length in bytes
     * @param count number of stored records
     * @param variable true for length-prefixed variable records
     */
    public record Entry(String name, int track, int tracks, int lrecl, int count, boolean variable) {
        /**
         * Describe a fixed-length dataset.
         * @param name member or dataset name
         * @param track first allocated track
         * @param tracks number of tracks in the extent
         * @param lrecl maximum logical record length in bytes
         * @param count number of stored records
         */
        public Entry(String name,int track,int tracks,int lrecl,int count) {
            this(name,track,tracks,lrecl,count,false);
        }
        /**
         * Include the two-byte length prefix for variable records.
         * @return physical bytes reserved per record
         */
        int width() { return lrecl+(variable?2:0); }
        /**
         * Compute usable capacity from the allocated geometry.
         * @return number of logical record slots in the extent
         */
        long capacity() { return (long) tracks * (TRACK / width()); }
        /**
         * Convert a logical address to an absolute byte position.
         * @param i zero-based block or record number
         * @return absolute byte offset
         */
        long offset(int i) {
            int per = TRACK / width();
            return ((long) track + i/per)*TRACK + (long)(i%per)*width();
        }
    }
    /** Track size in bytes and head count per cylinder. */
    public static final int TRACK=65536, HEADS=15;
    /** Directory slot size in bytes and number of slots per track. */
    private static final int SLOT=128, SLOTS=TRACK/SLOT;
    /** Encoding of volume directory strings. */
    private static final Charset EBCDIC=Charset.forName("Cp037");
    /** Signature identifying this on-disk format. */
    private static final long MAGIC=0x4553414441534401L;
    /** Backing file handle. */
    private final HostIO file;
    /** File lock held for this mount. */
    private final FileLock lock;
    /** Allocated extents by directory slot. */
    private final Map<Integer,Entry> entries=new TreeMap<>();
    /** Tracks reserved by the directory and live datasets. */
    private final BitSet used=new BitSet();
    /** Volume serial number. */
    public final String serial;
    /** Operating system recorded on the volume. */
    public final SystemType type;
    /** Number of formatted cylinders. */
    public final int cylinders;

    /**
     * Fail before acting on an invalid volume parameter.
     * @param ok condition required to proceed
     * @param msg diagnostic if validation fails
     */
    private static void require(boolean ok,String msg) {
        if (!ok) throw new IllegalArgumentException(msg);
    }
    /**
     * Process the volume identifier for the selected geometry.
     * @param s volume serial number
     * @param cylinders number of cylinders on the volume
     */
    private static void label(String s,int cylinders) {
        require(s.matches("[A-Z0-9]{1,6}") && cylinders>0 && cylinders<=65535,"Bad serial or geometry");
    }
    /**
     * Transfer a fixed-width EBCDIC field at the current buffer position.
     * @param b buffer at the transfer position
     * @param s field value to encode
     * @param n field or transfer length in bytes
     */
    private static void field(ByteBuffer b,String s,int n) {
        b.put((s+" ".repeat(n-s.length())).getBytes(EBCDIC));
    }
    /**
     * Transfer a fixed-width EBCDIC field at the current buffer position.
     * @param b buffer at the transfer position
     * @param n field or transfer length in bytes
     * @return decoded and trimmed EBCDIC value
     */
    private static String field(ByteBuffer b,int n) {
        byte[] raw=new byte[n]; b.get(raw); return new String(raw,EBCDIC).trim();
    }
    /**
     * Write the entire buffer at an absolute file position.
     * @param f volume channel
     * @param p absolute byte position
     * @param b buffer at the transfer position
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static void write(HostIO f,long p,ByteBuffer b) throws IOException {
        while(b.hasRemaining()) p+=f.write(b,p);
    }
    /**
     * Read the requested range at an absolute offset.
     * @param p absolute byte position
     * @param n field or transfer length in bytes
     * @return buffer ready for reading
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private ByteBuffer read(long p,int n) throws IOException {
        ByteBuffer b=ByteBuffer.allocate(n);
        while(b.hasRemaining()) {
            int k=file.read(b,p);
            if(k<0) throw new EOFException("Truncated image");
            p+=k;
        }
        return b.flip();
    }
    /**
     * Create only. Never truncate an existing path.
     * @param path path of the backing file
     * @param type system recorded in the volume label
     * @param serial volume serial number
     * @param cylinders number of cylinders on the volume
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static void format(Path path,SystemType type,String serial,int cylinders) throws IOException {
        label(serial,cylinders);
        ByteBuffer b=ByteBuffer.allocate(SLOT);
        b.putLong(MAGIC); field(b,"VOL1",4); field(b,type.name(),3); field(b,serial,6);
        b.putInt(cylinders);
        try(HostIO f=HostIO.open(path,CREATE_NEW,WRITE)) {
            write(f,(long)cylinders*HEADS*TRACK-1,ByteBuffer.allocate(1));
            write(f,0,b.flip()); f.force(true);
        }
    }
    /**
     * Opens the image and reconstructs its directory.
     * @param path path of the backing file
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public Volume(Path path) throws IOException { this(path,true); }

    /** Whether updates are permitted on this mount. */
    private final boolean writable;
    /**
     * A read-only guest never receives a writable host channel.
     * @param path path of the backing file
     * @param writable true to allow updates
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public Volume(Path path,boolean writable) throws IOException {
        this.writable=writable;
        file=writable?HostIO.open(path,READ,WRITE):HostIO.open(path,READ);
        try {
            lock=file.tryLock(0,Long.MAX_VALUE,!writable);
            if(lock==null) throw new IOException("Image in use");
            ByteBuffer b=read(0,TRACK);
            require(b.getLong()==MAGIC && field(b,4).equals("VOL1"),"Not an ESADASD v1 image");
            type=SystemType.valueOf(field(b,3)); serial=field(b,6); cylinders=b.getInt();
            label(serial,cylinders);
            require(file.size()==(long)cylinders*HEADS*TRACK,"Image size mismatch");
            used.set(0);
            for(int i=1;i<SLOTS;i++) {
                b.position(i*SLOT);
                int tag=b.getInt();
                if(tag==0) continue;
                require(tag==1 || tag==2,"Bad directory slot");
                Entry e=new Entry(field(b,44),b.getInt(),b.getInt(),b.getInt(),b.getInt(),tag==2);
                validate(e); entries.put(i,e); used.set(e.track,e.track+e.tracks);
            }
        } catch(Exception x) { file.close(); throw x; }
    }
    /**
     * Check the declared geometry before using it for record addressing.
     * @param e directory entry under consideration
     */
    private void validate(Entry e) {
        String pattern=type!=SystemType.VSE ?
          "[A-Z#$@][A-Z0-9#$@-]{0,7}(\\.[A-Z#$@][A-Z0-9#$@-]{0,7})*" :
          "[A-Z0-9$#@][A-Z0-9$#@.\\-]{0,43}";
        require(e.name.length()<=44 && e.name.matches(pattern),"Bad dataset name: "+e.name);
        require(entries.values().stream().noneMatch(v->v.name.equals(e.name)),"Dataset already exists");
        require(e.track>0 && e.tracks>0 && (long)e.track+e.tracks<=cylinders*HEADS,"Extent outside usable tracks");
        require(used.nextSetBit(e.track)<0 || used.nextSetBit(e.track)>=e.track+e.tracks,"Extent overlap");
        require(e.lrecl>0 && e.lrecl<=32760 && e.count>=0 && e.count<=e.capacity(),"Bad record geometry");
    }
    /**
     * Persist the revised entries in the backing volume.
     * @param slot directory slot number
     * @param e directory entry under consideration
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private void save(int slot,Entry e) throws IOException {
        require(writable,"Read-only volume");
        ByteBuffer b=ByteBuffer.allocate(SLOT);
        if(e!=null) {
            b.putInt(e.variable?2:1); field(b,e.name,44);
            b.putInt(e.track).putInt(e.tracks).putInt(e.lrecl).putInt(e.count);
        }
        write(file,(long)slot*SLOT,b.rewind()); file.force(true);
        if(e==null) entries.remove(slot); else entries.put(slot,e);
    }
    /** Reject use after the volume lock has been released. */
    private void active() { if(!lock.isValid()) throw new IllegalStateException("Closed volume"); }
    /**
     * Returns a snapshot of the current directory entries.
     * @return snapshot of directory entries
     */
    public synchronized List<Entry> directory() { active(); return List.copyOf(entries.values()); }
    /**
     * Resolve the dataset name to its directory slot.
     * @param name member or dataset name
     * @return matching directory slot
     */
    private int slot(String name) {
        active();
        for(var item:entries.entrySet()) if(item.getValue().name.equals(name)) return item.getKey();
        throw new NoSuchElementException(name);
    }
    /**
     * Looks up the named dataset and returns its extent and record geometry.
     * @param name member or dataset name
     * @return current extent and record attributes
     */
    public synchronized Entry info(String name) { return entries.get(slot(name)); }
    /**
     * -1 requests first fit. All other track numbers are absolute.
     * @param name member or dataset name
     * @param first first track, or -1 to select the first suitable extent
     * @param tracks number of tracks in the extent
     * @param lrecl maximum logical record length in bytes
     * @return newly allocated directory entry
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized Entry create(String name,int first,int tracks,int lrecl) throws IOException {
        return create(name,first,tracks,lrecl,false);
    }
    /**
     * Reserve a contiguous extent and publish its record layout.
     * @param name member or dataset name
     * @param first first track, or -1 to select the first suitable extent
     * @param tracks number of tracks in the extent
     * @param lrecl maximum logical record length in bytes
     * @param variable true for length-prefixed variable records
     * @return newly allocated directory entry
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized Entry create(String name,int first,int tracks,int lrecl,boolean variable) throws IOException {
        active();
        require(tracks>0 && tracks<cylinders*HEADS,"Bad extent size");
        if(first==-1) {
            first=1;
            while(true) {
                first=used.nextClearBit(first);
                int end=used.nextSetBit(first);
                if(end<0 || end-first>=tracks) break;
                first=end;
            }
        }
        Entry e=new Entry(name,first,tracks,lrecl,0,variable);
        validate(e);
        int i=1; while(entries.containsKey(i)) i++;
        require(i<SLOTS,"Directory full");
        save(i,e); used.set(first,first+tracks); return e;
    }
    /**
     * Removes a dataset from the volume directory.
     * @param name member or dataset name
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized void delete(String name) throws IOException {
        int i=slot(name); Entry e=entries.get(i);
        save(i,null); used.clear(e.track,e.track+e.tracks);
    }
    /**
     * Reads one fixed-length record at a zero-based position.
     * @param name member or dataset name
     * @param index zero-based record number
     * @return logical record without a length prefix
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized byte[] record(String name,int index) throws IOException {
        Entry e=info(name);
        require(index>=0 && index<e.count,"Record outside dataset");
        if(!e.variable) return read(e.offset(index),e.lrecl).array();
        int n=Short.toUnsignedInt(read(e.offset(index),2).getShort());
        require(n<=e.lrecl,"Invalid record length");
        return n==0?new byte[0]:read(e.offset(index)+2,n).array();
    }
    /**
     * Preflight the complete batch before changing the logical record count.
     * @param name member or dataset name
     * @param records input records in logical order
     * @param append true to preserve existing records
     * @return updated directory entry
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized Entry store(String name,List<byte[]> records,boolean append) throws IOException {
        int i=slot(name); Entry e=entries.get(i);
        require(writable,"Read-only volume");
        int start=append?e.count:0;
        int n=Math.addExact(start,records.size());
        require(n<=e.capacity(),"Extent full");
        for(byte[] r:records) require(e.variable?r.length<=e.lrecl:r.length==e.lrecl,"LRECL mismatch");
        for(byte[] r:records) {
            ByteBuffer data=e.variable?ByteBuffer.allocate(r.length+2).putShort((short)r.length).put(r).flip():ByteBuffer.wrap(r);
            write(file,e.offset(start++),data);
        }
        Entry result=new Entry(name,e.track,e.tracks,e.lrecl,n,e.variable);
        save(i,result); return result;
    }
    /** Releases the backing file or volume handle. */
    public synchronized void close() throws IOException { file.close(); }
}
