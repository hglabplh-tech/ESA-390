// C90-835.md
package esa390.c;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

/** The legacy entry length stays unchanged. Large C payloads may contain a bounded compressed stream. */
public final class CImage {
  private CImage() {}
  private static final int LIMIT=2097152;

  /** Preserve old listings byte for byte for small sources. */
  public static byte[] encode(String text) throws IOException {
    byte[] data=text.getBytes(StandardCharsets.UTF_8);
    if(data.length>LIMIT)throw new IOException("C source exceeds 2 MiB");
    if(data.length<=65536)return data;
    var buffer=new ByteArrayOutputStream();
    buffer.write(new byte[]{67,90,49,0});
    try(var packed=new DeflaterOutputStream(buffer)){packed.write(data);}
    return buffer.size()<data.length?buffer.toByteArray():data;
  }

  /** Accept plain C, existing PL/I and the CZ1 C envelope. */
  public static String decode(byte[] data) throws IOException {
    if(data.length>=4&&data[0]==67&&data[1]==90&&data[2]==49&&data[3]==0){
      try(var stream=new InflaterInputStream(new ByteArrayInputStream(data,4,data.length-4))){
        data=stream.readNBytes(LIMIT+1);
        if(data.length>LIMIT)throw new IOException("Expanded C source exceeds 2 MiB");
      }
    }
    return new String(data,StandardCharsets.UTF_8);
  }
}
