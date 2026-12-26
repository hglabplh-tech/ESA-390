// See STATE.md in the project root.
package esa390.dasd;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.file.StandardCopyOption.*;

/** Portable ESA390 container. Logical files occupy consecutive whole tracks. */
public final class StorageImage {
    /** Create an instance with no per-instance configuration. */
    public StorageImage() {}
    /** Number of heads per cylinder and bytes per track. */
    public static final int HEADS=15, TRACK=56664;
    /** Signature identifying this on-disk format. */
    private static final long MAGIC=0x4553413333393001L;
    /**
     * Addressable 3390 geometry and allocation mode.
     * @param model 3390 model number
     * @param fixed true to allocate the entire image
     */
    public record Geometry(int model, boolean fixed) {
        /** Reject unsupported model numbers. */
        public Geometry {
            if (model != 1 && model != 2) throw new IllegalArgumentException("3390 model 1 or 2");
        }
        /**
         * Compute the cylinder count for the selected model.
         * @return cylinder count
         */
        public int cylinders() { return model*1113; }
        /**
         * Compute usable capacity from the allocated geometry.
         * @return usable byte count
         */
        public long capacity() { return (long)cylinders()*HEADS*TRACK; }
        /**
         * Convert a logical address to an absolute byte position.
         * @param cylinder zero-based cylinder number
         * @param head zero-based head number
         * @param byteIndex zero-based byte within the track
         * @return absolute byte offset
         */
        public long offset(int cylinder,int head,int byteIndex) {
            if(cylinder<0 || cylinder>=cylinders() || head<0 || head>=HEADS || byteIndex<0 || byteIndex>=TRACK)
                throw new IndexOutOfBoundsException("CCHH outside volume");
            return ((long)cylinder*HEADS+head)*TRACK+byteIndex;
        }
    }
    /** Kind of content identified in an archive member. */
    public enum Medium {
        /** CMS disk. */
        CMS,
        /** VSAM cluster. */
        VSAM,
        /** VSE volume. */
        VSE,
        /** MVS volume. */
        MVS,
        /** OS volume. */
        OS,
        /** Hercules emulated tape. */
        HET,
        /** Tape image. */
        TAPE,
        /** Input spool. */
        READER,
        /** Card output. */
        PUNCH,
        /** Print spool. */
        PRINTER,
        /** Other system data. */
        SYSTEM
    }
    /**
     * Directory entry describing one stored member.
     * @param name member or dataset name
     * @param medium logical storage type
     * @param position member offset in bytes
     * @param size length of the range in bytes
     * @param crc stored checksum of the member
     */
    public record Entry(String name, Medium medium, long position, long size, long crc) {}
    /**
     * Round a byte position up to a track boundary.
     * @param p absolute byte position
     * @return next aligned position, including the input if already aligned
     */
    private static long align(long p) { return ((p+TRACK-1)/TRACK)*TRACK; }
    /**
     * Reject names that could escape the restore directory.
     * @param name member or dataset name
     * @return validated single-component name
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static String safe(String name) throws IOException {
        if(!name.matches("[A-Za-z0-9_@$#.-]+") || name.equals(".") || name.equals(".."))
            throw new IOException("Invalid image member "+name);
        return name;
    }
    /**
     * Read the image signature, model and allocation mode.
     * @param f open file at the input position
     * @return geometry decoded from the image header
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static Geometry header(RandomAccessFile f) throws IOException {
        if(f.readLong()!=MAGIC) throw new IOException("Unknown image format");
        return new Geometry(f.readInt(),f.readBoolean());
    }
    /**
     * Inspect the geometry without extracting members.
     * @param image path of the storage image
     * @return model and allocation policy of the image
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static Geometry geometry(Path image) throws IOException {
        try(var f=new RandomAccessFile(image.toFile(),"r")) { return header(f); }
    }
    /**
     * Classify a member by its header or filename extension.
     * @param name member or dataset name
     * @param start initial bytes read from the member
     * @param n field or transfer length in bytes
     * @return detected medium or SYSTEM for an unrecognized member
     */
    private static Medium identify(String name,byte[] start,int n) {
        String s=name.toLowerCase(Locale.ROOT);
        if(n>=15 && java.nio.ByteBuffer.wrap(start).getLong()==0x4553414441534401L)
            return Medium.valueOf(new String(start,12,3,java.nio.charset.Charset.forName("Cp037")).trim());
        if(s.endsWith(".fba")) return Medium.CMS;
        if(s.endsWith(".ckd")) return Medium.OS;
        if(s.endsWith(".aws")) return Medium.TAPE;
        for(var m:Medium.values()) if(s.endsWith("."+m.name().toLowerCase(Locale.ROOT))) return m;
        return Medium.SYSTEM;
    }
    /**
     * Publish only after every record and directory entry fits.
     * @param image path of the storage image
     * @param archive ZIP archive containing the checkpoint
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static void checkpoint(Path image,Path archive) throws IOException {
        Geometry g=Files.exists(image)?geometry(image):new Geometry(1,false);
        String model=System.getProperty("esa390.image.model",Integer.toString(g.model));
        String mode=System.getProperty("esa390.image.mode",g.fixed?"fixed":"variable");
        if(!Set.of("fixed","variable").contains(mode)) throw new IOException("Invalid image mode");
        g=new Geometry(Integer.parseInt(model),mode.equals("fixed"));
        Path tmp=Files.createTempFile(image.toAbsolutePath().getParent(),".3390-",".tmp");
        try {
            try(var f=new RandomAccessFile(tmp.toFile(),"rw");var zip=new ZipFile(archive.toFile())) {
                var entries=new ArrayList<Entry>();
                byte[] buf=new byte[65536];
                long pos=TRACK;
                for(var it=zip.entries();it.hasMoreElements();) {
                    var item=it.nextElement();
                    String name=safe(item.getName());
                    if(item.getSize()<0 || item.getSize()>g.capacity()-pos) throw new IOException("3390 full at "+name);
                    f.seek(pos);
                    CRC32 crc=new CRC32();
                    Medium type=Medium.SYSTEM;
                    try(var in=zip.getInputStream(item)) {
                        for(int n;(n=in.readNBytes(buf,0,buf.length))>0;) {
                            if(f.getFilePointer()==pos) type=identify(name,buf,n);
                            if(f.getFilePointer()+n>pos+item.getSize()) throw new IOException("Bad size");
                            crc.update(buf,0,n); f.write(buf,0,n);
                        }
                    }
                    if(crc.getValue()!=item.getCrc() || f.getFilePointer()!=pos+item.getSize()) throw new IOException("Invalid member "+name);
                    entries.add(new Entry(name,type,pos,item.getSize(),crc.getValue()));
                    pos=align(f.getFilePointer());
                }
                f.seek(0); f.writeLong(MAGIC); f.writeInt(g.model); f.writeBoolean(g.fixed); f.writeInt(entries.size());
                for(var e:entries) {
                    f.writeUTF(e.name); f.writeUTF(e.medium.name()); f.writeLong(e.position); f.writeLong(e.size); f.writeLong(e.crc);
                    if(f.getFilePointer()>TRACK) throw new IOException("3390 catalog full");
                }
                f.setLength(g.fixed?g.capacity():pos);
                f.getFD().sync();
            }
            Files.move(tmp,image,ATOMIC_MOVE,REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    /**
     * Validate and decode the image directory.
     * @param f open file at the input position
     * @return snapshot of directory entries
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static List<Entry> directory(RandomAccessFile f) throws IOException {
        var g=header(f);
        int count=f.readInt();
        long next=TRACK;
        if(count<0 || count>TRACK/24 || f.length()>g.capacity() || (g.fixed && f.length()!=g.capacity()))
            throw new IOException("Bad image header");
        var entries=new ArrayList<Entry>();
        for(int i=0;i<count;i++) {
            var e=new Entry(safe(f.readUTF()),Medium.valueOf(f.readUTF()),f.readLong(),f.readLong(),f.readLong());
            if(f.getFilePointer()>TRACK || e.position!=next || e.size<0 || e.size>f.length()-next)
                throw new IOException("Bad extent");
            entries.add(e); next=align(next+e.size);
        }
        return List.copyOf(entries);
    }
    /**
     * Read the member directory without extracting data.
     * @param image path of the storage image
     * @return entries in directory order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static List<Entry> list(Path image) throws IOException {
        try(var f=new RandomAccessFile(image.toFile(),"r")) { return directory(f); }
    }
    /**
     * Extract into a fresh directory only. Never replace another VM's working files.
     * @param image path of the storage image
     * @param destination new directory for restored members
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static void restore(Path image,Path destination) throws IOException {
        Path dir=destination.toAbsolutePath();
        if(Files.exists(dir)) throw new FileAlreadyExistsException(dir.toString());
        Path tmp=Files.createTempDirectory(dir.getParent(),".restore-");
        try(var f=new RandomAccessFile(image.toFile(),"r")) {
            byte[] buf=new byte[65536];
            for(var e:directory(f)) {
                f.seek(e.position); CRC32 crc=new CRC32();
                try(var out=Files.newOutputStream(tmp.resolve(e.name),StandardOpenOption.CREATE_NEW)) {
                    for(long left=e.size;left>0;) {
                        int n=(int)Math.min(left,buf.length);
                        f.readFully(buf,0,n); crc.update(buf,0,n); out.write(buf,0,n); left-=n;
                    }
                }
                if(crc.getValue()!=e.crc) throw new IOException("CRC error "+e.name);
            }
            Files.copy(image,tmp.resolve("system.3390"));
            Files.move(tmp,dir);
        } finally {
            if(Files.exists(tmp)) {
                try(var paths=Files.list(tmp)){for(Path p:paths.toList()) Files.delete(p);}
                Files.delete(tmp);
            }
        }
    }
    /**
     * List, restore or pack a storage image from command-line arguments.
     * @param args command-line arguments in invocation order
     * @throws IOException if the command or its file operation fails
     */
    public static void main(String[] args) throws IOException {
        if(args.length<2) throw new IllegalArgumentException("list IMAGE | restore IMAGE NEW_DIR | pack IMAGE ZIP");
        Path image=Path.of(args[1]);
        switch(args[0]) {
            case "list" -> { System.out.println(geometry(image)); list(image).forEach(System.out::println); }
            case "restore" -> restore(image,Path.of(args[2]));
            case "pack" -> {if(Files.exists(image)) throw new FileAlreadyExistsException(args[1]); checkpoint(image,Path.of(args[2]));}
            default -> throw new IllegalArgumentException("Unknown action");
        }
    }
}
