// See HET.md in the project root.
package esa390.dasd;

import java.io.*;

/** HET physical chunks. The existing tape layer handles decompression. */
public final class Het {
    /** Create an instance with no per-instance configuration. */
    public Het() {}
    /**
     * Assembled HET chunks and continuation state for the next read.
     * @param next absolute position after this block
     * @param previous byte length of the preceding physical chunk
     * @param codec compression method encoded in the chunk header
     * @param data payload bytes, or null for a tape mark
     */
    public record Block(long next,int previous,int codec,byte[] data) {}
    /**
     * Decode a little-endian unsigned 16-bit chunk length.
     * @param f open file at the input position
     * @return unsigned length in host byte order
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static int little(RandomAccessFile f) throws IOException {
        return f.readUnsignedByte() | (f.readUnsignedByte()<<8);
    }
    /**
     * Follow a HET chunk chain and validate the previous-length links.
     * @param f open file at the input position
     * @param previous byte length of the preceding physical chunk
     * @return assembled block, or null at physical end of file
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static Block read(RandomAccessFile f,int previous) throws IOException {
        if(f.getFilePointer()==f.length()) return null;
        var out=new ByteArrayOutputStream();
        int method=-1;
        while(true){
            int n=little(f), prior=little(f), flags=f.readUnsignedByte(), ext=f.readUnsignedByte();
            int codec=ext==128?1:flags&3;
            if(previous!=prior || (ext!=0 && ext!=128) || (flags&28)!=0)
                throw new IOException("Invalid HET chunk header");
            if((flags&64)!=0){
                if(method!=-1 || n!=0) throw new IOException("Invalid tape mark");
                return new Block(f.getFilePointer(),0,0,null);
            }
            if(n==0 || (method==-1)!=((flags&128)!=0) || (method!=-1 && method!=codec) || out.size()+n>2097152)
                throw new IOException("Invalid HET sequence or oversized block");
            byte[] chunk=new byte[n]; f.readFully(chunk); out.write(chunk);
            if((flags&32)!=0) return new Block(f.getFilePointer(),n,codec,out.toByteArray());
            previous=n; method=codec;
        }
    }
    /**
     * Return the previous-length field for the next block. Null writes a mark.
     * @param out destination for the physical chunks
     * @param previous byte length of the preceding physical chunk
     * @param data payload bytes, or null for a tape mark
     * @return length of the final physical chunk
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static int write(DataOutput out,int previous,byte[] data) throws IOException {
        if(previous<0 || previous>65535 || (data!=null && (data.length==0 || data.length>2097152)))
            throw new IllegalArgumentException("Invalid HET length");
        int length=data==null?0:data.length;
        for(int p=0;;) {
            int n=Math.min(65535,length-p);
            out.writeByte(n); out.writeByte(n>>>8);
            out.writeByte(previous); out.writeByte(previous>>>8);
            out.writeByte(data==null?64:((p==0?128:0)|(p+n==length?32:0)));
            out.writeByte(0);
            if(n>0) out.write(data,p,n);
            if((p+=n)==length) return n;
            previous=n;
        }
    }
}
