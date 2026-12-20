package esa390.dasd;

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardOpenOption.*;

/** VM-only track image. One contiguous extent per fixed-record file. */
public final class Volume implements AutoCloseable {
    public enum SystemType { MVS, VSE }
    public record Entry(String name, int track, int tracks, int lrecl, int count) {
        long capacity() { return (long) tracks * (TRACK / lrecl); }
        long offset(int i) {
            int per = TRACK / lrecl;
            return ((long) track + i/per)*TRACK + (long)(i%per)*lrecl;
        }
    }
    public static final int TRACK=65536, HEADS=15;
    private static final int SLOT=128, SLOTS=TRACK/SLOT;
    private static final Charset EBCDIC=Charset.forName("Cp037");
    private static final long MAGIC=0x4553414441534401L;
    private final HostIO file;
    private final FileLock lock;
    private final Map<Integer,Entry> entries=new TreeMap<>();
    private final BitSet used=new BitSet();
    public final String serial;
    public final SystemType type;
    public final int cylinders;

    /** Fail before acting on an invalid volume parameter. */
    private static void require(boolean ok,String msg) {
        if (!ok) throw new IllegalArgumentException(msg);
    }
    /** Process the volume identifier for the selected geometry. */
    private static void label(String s,int cylinders) {
        require(s.matches("[A-Z0-9]{1,6}") && cylinders>0 && cylinders<=65535,"Bad serial or geometry");
    }
    /** Transfer a fixed-width EBCDIC field at the current buffer position. */
    private static void field(ByteBuffer b,String s,int n) {
        b.put((s+" ".repeat(n-s.length())).getBytes(EBCDIC));
    }
    /** Transfer a fixed-width EBCDIC field at the current buffer position. */
    private static String field(ByteBuffer b,int n) {
        byte[] raw=new byte[n]; b.get(raw); return new String(raw,EBCDIC).trim();
    }
    /** Write the entire buffer at an absolute file position. */
    private static void write(HostIO f,long p,ByteBuffer b) throws IOException {
        while(b.hasRemaining()) p+=f.write(b,p);
    }
    /** Read the requested range at an absolute offset. */
    private ByteBuffer read(long p,int n) throws IOException {
        ByteBuffer b=ByteBuffer.allocate(n);
        while(b.hasRemaining()) {
            int k=file.read(b,p);
            if(k<0) throw new EOFException("Truncated image");
            p+=k;
        }
        return b.flip();
    }
    /** Create only. Never truncate an existing path. */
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
    /** Opens the image and reconstructs its directory. */
    public Volume(Path path) throws IOException {
        file=HostIO.open(path,READ,WRITE);
        try {
            lock=file.tryLock();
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
                require(tag==1,"Bad directory slot");
                Entry e=new Entry(field(b,44),b.getInt(),b.getInt(),b.getInt(),b.getInt());
                validate(e); entries.put(i,e); used.set(e.track,e.track+e.tracks);
            }
        } catch(Exception x) { file.close(); throw x; }
    }
    /** Check the declared geometry before using it for record addressing. */
    private void validate(Entry e) {
        String pattern=type==SystemType.MVS ?
          "[A-Z#$@][A-Z0-9#$@-]{0,7}(\\.[A-Z#$@][A-Z0-9#$@-]{0,7})*" :
          "[A-Z0-9$#@][A-Z0-9$#@.\\-]{0,43}";
        require(e.name.length()<=44 && e.name.matches(pattern),"Bad dataset name: "+e.name);
        require(entries.values().stream().noneMatch(v->v.name.equals(e.name)),"Dataset already exists");
        require(e.track>0 && e.tracks>0 && (long)e.track+e.tracks<=cylinders*HEADS,"Extent outside usable tracks");
        require(used.nextSetBit(e.track)<0 || used.nextSetBit(e.track)>=e.track+e.tracks,"Extent overlap");
        require(e.lrecl>0 && e.lrecl<=32760 && e.count>=0 && e.count<=e.capacity(),"Bad record geometry");
    }
    /** Persist the revised entries in the backing volume. */
    private void save(int slot,Entry e) throws IOException {
        ByteBuffer b=ByteBuffer.allocate(SLOT);
        if(e!=null) {
            b.putInt(1); field(b,e.name,44);
            b.putInt(e.track).putInt(e.tracks).putInt(e.lrecl).putInt(e.count);
        }
        write(file,(long)slot*SLOT,b.rewind()); file.force(true);
        if(e==null) entries.remove(slot); else entries.put(slot,e);
    }
    /** Reject use after the volume lock has been released. */
    private void active() { if(!lock.isValid()) throw new IllegalStateException("Closed volume"); }
    /** Returns a snapshot of the current directory entries. */
    public synchronized List<Entry> directory() { active(); return List.copyOf(entries.values()); }
    /** Resolve the dataset name to its directory slot. */
    private int slot(String name) {
        active();
        for(var item:entries.entrySet()) if(item.getValue().name.equals(name)) return item.getKey();
        throw new NoSuchElementException(name);
    }
    /** Looks up the named dataset and returns its extent and record geometry. */
    public synchronized Entry info(String name) { return entries.get(slot(name)); }
    /** -1 requests first fit. All other track numbers are absolute. */
    public synchronized Entry create(String name,int first,int tracks,int lrecl) throws IOException {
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
        Entry e=new Entry(name,first,tracks,lrecl,0);
        validate(e);
        int i=1; while(entries.containsKey(i)) i++;
        require(i<SLOTS,"Directory full");
        save(i,e); used.set(first,first+tracks); return e;
    }
    /** Removes a dataset from the volume directory. */
    public synchronized void delete(String name) throws IOException {
        int i=slot(name); Entry e=entries.get(i);
        save(i,null); used.clear(e.track,e.track+e.tracks);
    }
    /** Reads one fixed-length record at a zero-based position. */
    public synchronized byte[] record(String name,int index) throws IOException {
        Entry e=info(name);
        require(index>=0 && index<e.count,"Record outside dataset");
        return read(e.offset(index),e.lrecl).array();
    }
    /** Preflight the complete batch before changing the logical record count. */
    public synchronized Entry store(String name,List<byte[]> records,boolean append) throws IOException {
        int i=slot(name); Entry e=entries.get(i);
        int start=append?e.count:0;
        int n=Math.addExact(start,records.size());
        require(n<=e.capacity(),"Extent full");
        for(byte[] r:records) require(r.length==e.lrecl,"LRECL mismatch");
        for(byte[] r:records) write(file,e.offset(start++),ByteBuffer.wrap(r));
        Entry result=new Entry(name,e.track,e.tracks,e.lrecl,n);
        save(i,result); return result;
    }
    /** Releases the backing file or volume handle. */
    public synchronized void close() throws IOException { file.close(); }
}
