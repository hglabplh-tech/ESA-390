// See DASD-JCL.md in the project root.
package esa390.dasd;

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardOpenOption.*;

/** Uncompressed single-file Hercules 3390 and 512-byte 3370 images. */
public final class ClassicDisk implements AutoCloseable {
    /** Number of heads per cylinder and bytes per track. */
    private static final int HEADS=15, TRACK=56832;
    /** EBCDIC encoding for disk labels. */
    private static final Charset CP=Charset.forName("Cp037");
    /** Signature identifying this on-disk format. */
    private static final byte[] MAGIC="CKD_P370".getBytes(StandardCharsets.US_ASCII);
    /**
     * Decoded CKD record with its key and payload.
     * @param id record identifier on the track
     * @param key record key bytes
     * @param data record payload in guest encoding
     */
    public record Record(int id,byte[] key,byte[] data) {}
    /** Channel for the mounted image. */
    private final HostIO f;
    /** True for CKD tracks, false for fixed blocks. */
    public final boolean ckd;
    /** Formatted cylinder or block count. */
    public final int units;
    /**
     * Reject invalid geometry or record bounds before accessing the image.
     * @param ok condition required to proceed
     * @param msg diagnostic if validation fails
     */
    private static void test(boolean ok,String msg) {
        if(!ok) throw new IllegalArgumentException(msg);
    }
    /**
     * Write the entire buffer at an absolute file position.
     * @param file backing I/O channel
     * @param pos absolute byte position
     * @param b buffer at the transfer position
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static void write(HostIO file,long pos,ByteBuffer b) throws IOException {
        while(b.hasRemaining()) pos+=file.write(b,pos);
    }
    /**
     * Read the requested range at an absolute offset.
     * @param pos absolute byte position
     * @param size length of the range in bytes
     * @return buffer ready for reading
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private ByteBuffer read(long pos,int size) throws IOException {
        ByteBuffer b=ByteBuffer.allocate(size);
        while(b.hasRemaining()) {
            int n=f.read(b,pos);
            if(n<0) throw new EOFException("Short DASD image");
            pos+=n;
        }
        return b.flip();
    }
    /**
     * Process the volume identifier for the selected geometry.
     * @param serial volume serial number
     * @param ckd true for CKD, false for fixed blocks
     * @return encoded volume label
     */
    private static byte[] label(String serial,boolean ckd) {
        byte[] v=new byte[ckd?80:512];
        if(ckd) Arrays.fill(v,(byte)64);
        ByteBuffer b=ByteBuffer.wrap(v);
        b.put(("VOL1"+serial+" ".repeat(6-serial.length())).getBytes(CP));
        if(ckd) {
            b.position(11).putInt(1).put((byte)1);
            b.position(41).put("HERCULES".getBytes(CP));
        }
        return v;
    }
    /**
     * Append count, key and data fields of a CKD record to the track buffer.
     * @param b buffer at the transfer position
     * @param address encoded cylinder and head
     * @param id record identifier on the track
     * @param key record key bytes
     * @param data record payload in guest encoding
     */
    private static void put(ByteBuffer b,int address,int id,byte[] key,byte[] data) {
        test(key.length<=255 && data.length<=65535 && b.remaining()>=16+key.length+data.length,"Track overflow");
        b.putInt(address).put((byte)id).put((byte)key.length).putShort((short)data.length).put(key).put(data);
    }
    /**
     * Skip the 512-byte header and all preceding fixed-size track slots.
     * @param t linear track number
     * @return absolute byte offset
     */
    private static long offset(int t) {return 512L+(long)t*TRACK;}
    /**
     * Initializes the on-disk header and geometry before opening the volume.
     * @param path path of the backing file
     * @param ckd true for CKD, false for fixed blocks
     * @param serial volume serial number
     * @param units cylinder count for CKD or block count for FBA
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static void format(Path path,boolean ckd,String serial,int units) throws IOException {
        test(serial.matches("[A-Z0-9]{1,6}") && units>0 && (!ckd || units<=65535),"Invalid geometry or label");
        test(ckd || units>=2,"FBA requires two blocks");
        try(HostIO f=HostIO.open(path,CREATE_NEW,WRITE)) {
            if(!ckd) {
                write(f,512L*units-1,ByteBuffer.allocate(1));
                write(f,512,ByteBuffer.wrap(label(serial,false)));
            } else {
                ByteBuffer h=ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN);
                h.put(MAGIC).putInt(HEADS).putInt(TRACK).put((byte)0x90);
                write(f,0,h.rewind());
                write(f,offset(units*HEADS)-1,ByteBuffer.allocate(1));
                ByteBuffer b=ByteBuffer.allocate(512);
                for(int t=0;t<units*HEADS;t++) {
                    int a=(t/HEADS<<16)|(t%HEADS);
                    b.clear().put((byte)0).putInt(a);
                    put(b,a,0,new byte[0],new byte[8]);
                    if(t==0) {
                        byte[] ipl=new byte[24];
                        ipl[1]=6; ipl[7]=15; ipl[8]=3; ipl[15]=1;
                        put(b,0,1,"IPL1".getBytes(CP),ipl);
                        put(b,0,2,"IPL2".getBytes(CP),new byte[144]);
                        put(b,0,3,"VOL1".getBytes(CP),label(serial,true));
                    }
                    write(f,offset(t),b.putLong(-1L).flip());
                }
            }
            f.force(true);
        }
    }
    /**
     * Opens the device with the requested access mode and validates its geometry.
     * @param path path of the backing file
     * @param ckd true for CKD, false for fixed blocks
     * @param writable true to allow updates
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public ClassicDisk(Path path,boolean ckd,boolean writable) throws IOException {
        this.ckd=ckd;
        f=HostIO.open(path,writable?Set.of(READ,WRITE):Set.of(READ));
        try {
            if(f.tryLock(0,Long.MAX_VALUE,!writable)==null) throw new IOException("Busy device");
            long len=f.size();
            ByteBuffer h=read(0,512).order(ByteOrder.LITTLE_ENDIAN);
            boolean signature=Arrays.equals(MAGIC,Arrays.copyOf(h.array(),8));
            if(ckd) {
                test(signature && h.getInt(8)==15 && h.getInt(12)==TRACK && h.get(16)==(byte)0x90 &&
                     h.get(17)==0 && h.getShort(18)==0 && (len-512)%(TRACK*HEADS)==0,"Expected single-file CKD 3390");
                units=Math.toIntExact((len-512)/(TRACK*HEADS));
                test(units>=1 && units<=65535,"Bad cylinder count");
            } else {
                String prefix=new String(h.array(),0,4,StandardCharsets.US_ASCII);
                test(!signature && !prefix.startsWith("CKD") && !prefix.startsWith("FBA_") &&
                     !prefix.equals("ESAD") && len>=1024 && len%512==0,"Expected raw FBA");
                units=Math.toIntExact(len/512);
            }
        } catch(Exception e) { f.close(); throw e; }
    }
    /**
     * Accesses one fixed block by its logical block number.
     * @param i zero-based block or record number
     * @return contents of the requested fixed block
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized byte[] block(int i) throws IOException {
        test(!ckd && i>=0 && i<units,"Invalid block");
        return read(512L*i,512).array();
    }
    /**
     * Accesses one fixed block by its logical block number.
     * @param i zero-based block or record number
     * @param data record payload in guest encoding
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized void block(int i,byte[] data) throws IOException {
        test(!ckd && i>=0 && i<units && data.length==512,"Invalid block or length");
        write(f,512L*i,ByteBuffer.wrap(data)); f.force(false);
    }
    /**
     * Convert a checked cylinder and head pair to a linear track number.
     * @param c zero-based cylinder
     * @param h zero-based head
     * @return linear track index
     */
    private int track(int c,int h) {
        test(ckd && c>=0 && c<units && h>=0 && h<HEADS,"Invalid CCHH");
        return c*HEADS+h;
    }
    /**
     * Reads the records of a CKD track in physical order.
     * @param c zero-based cylinder
     * @param h zero-based head
     * @return records in physical track order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized List<Record> records(int c,int h) throws IOException {
        ByteBuffer b=read(offset(track(c,h)),TRACK);
        int a=(c<<16)|h;
        test(b.get()==0 && b.getInt()==a,"Bad home address");
        List<Record> rows=new ArrayList<>();
        while(b.remaining()>=8 && b.getLong(b.position())!=-1L) {
            test(b.getInt()==a,"Unsupported count address");
            int id=b.get()&255, kl=b.get()&255, dl=b.getShort()&65535;
            test(kl+dl<=b.remaining(),"Invalid CKD count");
            rows.add(new Record(id,take(b,kl),take(b,dl)));
        }
        test(b.remaining()>=8 && !rows.isEmpty() && rows.get(0).id==0,"Missing R0 or end marker");
        return rows;
    }
    /**
     * Consume exactly n bytes from the current buffer position.
     * @param b buffer at the transfer position
     * @param n field or transfer length in bytes
     * @return bytes removed from the buffer
     */
    private static byte[] take(ByteBuffer b,int n) {byte[] a=new byte[n]; b.get(a); return a;}
    /**
     * Writes the records subject to the capacity of their assigned area.
     * @param c zero-based cylinder
     * @param h zero-based head
     * @param id record identifier on the track
     * @param key record key bytes
     * @param data record payload in guest encoding
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public synchronized void store(int c,int h,int id,byte[] key,byte[] data) throws IOException {
        test(id>=1 && id<=255,"Record zero is reserved");
        List<Record> rows=records(c,h);
        int at=-1;
        for(int i=0;i<rows.size();i++) if(rows.get(i).id==id) {
            test(at<0,"Duplicate record id"); at=i;
        }
        Record r=new Record(id,key,data);
        if(at>=0) rows.set(at,r); else rows.add(r);
        int a=(c<<16)|h;
        ByteBuffer b=ByteBuffer.allocate(TRACK);
        b.put((byte)0).putInt(a);
        for(Record row:rows) put(b,a,row.id,row.key,row.data);
        b.putLong(-1L);
        write(f,offset(track(c,h)),b.rewind()); f.force(false);
    }
    /** Releases the backing file or volume handle. */
    public synchronized void close() throws IOException {f.close();}
}
