// See C-DEVICES.md for guest stream names and record conversions.
package esa390.c;


import java.util.*;
import java.util.regex.*;

/** Buffered FILE library. All external operations pass through the current guest driver. */
public final class Streams {
  /** A guest adapter resolves names inside its own session or JCL step. */
  @FunctionalInterface
  public interface Device {
    /**
     * Validate and read a stream, or commit a dirty buffer.
     *
     * @param name logical filename, never a host path
     * @param mode C open mode
     * @param output null on open, complete bytes on commit
     * @return initial contents on open, empty bytes after replacement or null after sequential
     *     publication
     */
    byte[] transfer(String name, String mode, byte[] output);

    /** Resolve an assigned VSAM DD without exposing host filenames.
     * @param name logical DD name
     * @param write whether mutation is required
     * @return cluster handle or null for a non-VSAM assignment
     */
    default esa390.dasd.Vsam openVsam(String name, boolean write) { return null; }

    /** Open an operator-approved guest TCPIP device, or reject it.
     * @param endpoint endpoint for openTcp
     * @return result of open tcp
     * @throws java.io.IOException if the device operation fails
     */
    default TcpConnection openTcp(String endpoint) throws java.io.IOException {
      throw new java.io.IOException("TCPIP device unavailable");
    }

    /**
     * Bind only an admitted MVS batch step to the current station's IPC generation.
     * @return the station namespace or null for a private invocation
     */
    default NamedIpc namedIpc() { return null; }

    /**
     * Execute one statically bound CICS service with checked copies of guest data.
     *
     * @param index call site in the current transaction
     * @param data fixed length input or output buffer
     * @param key four byte record key or an empty array
     * @return EIB response
     */
    default int cics(int index, byte[] data, byte[] key) {
      throw new IllegalStateException("Start this member with CICS");
    }

    /**
     * Execute an isolated assembler routine using copied signed fullwords.
     * @param source single-section teaching assembler source
     * @param args scalar arguments; no cross-arena pointers
     * @return one scalar result, or an empty array if unavailable or invalid
     */
    default int[] assemble(String source, int[] args) {
      return new int[0];
    }

    /**
     * Invoke an optional guest service without exposing host handles.
     *
     * @param operation panel, rexx or system
     * @param name guest member
     * @param stem requested REXX result prefix
     * @return decimal return code followed by zero or more strings
     */
    default String[] invoke(String operation, String name, String stem) {
      return new String[] {"8"};
    }
  }

  /** Maximum buffered bytes across the open streams. */
  private static final int LIMIT = 4 * 1024 * 1024;

  /** User-visible file numbers are separate from memory addresses. */
  private final Map<Integer, File> files = new LinkedHashMap<>();

  /** Callback owned by this invocation. */
  private final Device driver;

  /** Guest buffers. */
  private final Heap heap;

  /** Next independent stream identifier. */
  private int serial = 4;

  /** A POSIX descriptor names a guest stream. It never contains an OS handle. */
  private record Descriptor(int handle, int access, boolean append) {}
  private final Map<Integer,Descriptor> descriptors=new HashMap<>();

  /** Last device diagnostic for perror. */
  private String error = "No error";

  /** One open file description with its own position and indicators. */
  private final class File {
    /** Device identifier. */
    final String name;

    /** Validated access flags. */
    final String mode;
    boolean positional;

    /** Byte buffer and logical length can differ after extending writes. */
    byte[] data;
    /** Socket associated with this stream. */
    TcpConnection tcp;

    /** Current position and valid byte count. */
    int pos, size;

    /** End-of-file, error and pending output indicators. */
    boolean eof, bad, dirty;

    /**
     * Open lazily for standard input so unused readers are not consumed.
     *
     * @param n logical device name
     * @param m open mode
     */
    File(String n, String m) {
      name = n;
      mode = m;
      if (n.startsWith("TCPIP:")) {
        if (!m.matches("r(?:b\\+|\\+b?)")) throw new IllegalArgumentException("TCPIP requires r+ or r+b");
        try { tcp = driver.openTcp(n.substring(6)); }
        catch (java.io.IOException e) { throw new IllegalArgumentException(e.getMessage(),e); }
      } else if (!n.equals("STDIN")) load();
    }

    /** Initialize the buffer and truncate only after validating the mode. */
    void load() {
      if (tcp != null || data != null) return;
      data = driver.transfer(name, mode, null);
      if (data == null || data.length > room())
        throw new IllegalArgumentException("Device unavailable or too large");
      size = data.length;
      if (mode.startsWith("w")) {
        size = 0;
        dirty = true;
      }
      if (mode.startsWith("a") && !mode.contains("+")) pos = size;
    }

    /**
     * Extract up to the requested count and mark short reads.
     *
     * @param n requested bytes
     * @return actual data

     * @throws java.io.IOException if the device operation fails
     */
    byte[] take(int n) throws java.io.IOException {
      if (!mode.startsWith("r") && !mode.contains("+"))
        throw new IllegalArgumentException("Stream not readable");
      if (tcp != null) {
        if(n<1||n>65536)throw new IllegalArgumentException("TCPIP fread limit");
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        long until=System.nanoTime()+3000000000L;
        while(out.size()<n){
          try{
            if(System.nanoTime()>until)throw new java.net.SocketTimeoutException("TCPIP read timeout");
            byte[] b=tcp.receive(n-out.size());if(b.length==0)break;
            out.writeBytes(b);
          }catch(java.io.IOException e){bad=true;if(out.size()==0)throw e;break;}
        }
        eof=tcp.eof();return out.toByteArray();
      }
      load();
      int len = Math.min(n, Math.max(0, size - pos));
      if (len < n) eof = true;
      if (len == 0) return new byte[0];
      pos += len;
      return Arrays.copyOfRange(data, pos - len, pos);
    }

    /**
     * Buffer one write, honoring append mode after every seek.
     *
     * @param bytes input
     * @return number of bytes accepted

     * @throws java.io.IOException if the device operation fails
     */
    int send(byte[] bytes) throws java.io.IOException {
      if (mode.startsWith("r") && !mode.contains("+"))
        throw new IllegalArgumentException("Stream not writable");
      if (tcp != null) return tcp.send(bytes);
      // Duplex terminals have independent input and output directions.
      if (name.matches("TERM3270|CONSOLE") && !dirty) {
        pos = size = 0;
      }
      if (mode.startsWith("a") && !positional) pos = size;
      long end = (long) pos + bytes.length;
      if (end > room() + data.length) throw new IllegalArgumentException("Stream quota exceeded");
      if (end > data.length)
        data =
            Arrays.copyOf(
                data, Math.min(room() + data.length, Math.max((int) end, data.length * 2)));
      System.arraycopy(bytes, 0, data, pos, bytes.length);
      pos = (int) end;
      size = Math.max(size, pos);
      dirty = true;
      return bytes.length;
    }

    /** Commit pending bytes once. Sequential output starts a fresh batch after flush. */
    void flush() {
      if (!dirty) return;
      boolean published = driver.transfer(name, mode, Arrays.copyOf(data, size)) == null;
      dirty = false;
      if (published || name.matches("STDOUT|STDERR|CONSOLE|TERM3270|PUN|PUNCH|PRT|PRINTER")) {
        size = pos = 0;
        Arrays.fill(data, (byte) 0);
      }
    }
  }

  /**
   * Install stdin, stdout and stderr.
   *
   * @param h invocation memory
   * @param d guest device driver
   */
  public Streams(Heap h, Device d) {
    heap = h;
    driver = d;
    descriptors.put(0,new Descriptor(1,0,false));
    descriptors.put(1,new Descriptor(2,1,false));
    descriptors.put(2,new Descriptor(3,1,false));
    files.put(1, new File("STDIN", "r"));
    files.put(2, new File("STDOUT", "w"));
    files.put(3, new File("STDERR", "w"));
    files.get(2).dirty = files.get(3).dirty = false;
  }

  /**
   * Account for open buffers.
   *
   * @return available capacity
   */
  private int room() {
    int n = LIMIT;
    for (File f : files.values()) if (f.data != null) n -= f.data.length;
    return n;
  }

  /** Close all TCP connections without committing file buffers on cancellation. */
  public synchronized void closeNetwork() {
    for (File f : files.values()) if (f.tcp != null) f.tcp.close();
  }

  /** Commit remaining output on normal main return. */
  public synchronized void finish() {
    for (File f : files.values()) f.flush();
  }

  /**
   * Convert a guest string to one-byte characters.
   *
   * @param s text
   * @return encoded bytes
   */
  private static byte[] bytes(String s) {
    return s.getBytes(esa390.CodePage.cText());
  }

  /** Format integer, string, pointer and character conversions with bounded width. */
  private static final Pattern FORMAT =
      Pattern.compile("%([-+ #0]*)([0-9]{0,4})(?:\\.([0-9]{1,4}))?[hl]?([diuxXocspfFeEgG%])");

  /**
   * Render a checked format without forwarding guest format strings to the host.
   *
   * @param a argument words
   * @param i format argument index
   * @return rendered output
   */
  private String format(int[] a, int i,java.math.BigDecimal[] decimals) {
    String fmt = heap.string(a[i++]);
    StringBuilder out = new StringBuilder();
    Matcher m = FORMAT.matcher(fmt);
    for (int p = 0; p < fmt.length(); ) {
      if (out.length() > 1048576) throw new IllegalArgumentException("Format output limit");
      if (fmt.charAt(p) != '%') {
        out.append(fmt.charAt(p++));
        continue;
      }
      if (!m.region(p, fmt.length()).lookingAt())
        throw new IllegalArgumentException("Unsupported format");
      p = m.end();
      String f = m.group(1), kind = m.group(4);
      int w = Integer.parseInt("0" + m.group(2)),
          prec = m.group(3) == null ? -1 : Integer.parseInt(m.group(3));
      if (kind.equals("%")) {
        out.append('%');
        continue;
      }
      int v = a[i++];
      String prefix = "", s;
      if("fFeEgG".contains(kind)){
        if(decimals==null||decimals[i-1]==null||prec>256)throw new IllegalArgumentException("Floating format");
        String number=String.format(Locale.ROOT,"%"+f+m.group(2)+"."+(prec<0?6:prec)+(kind.equals("F")?"f":kind),decimals[i-1]);
        out.append(number);continue;
      }
      if (kind.equals("s")) {
        s = heap.string(v);
        if (prec >= 0) s = s.substring(0, Math.min(s.length(), prec));
      } else if (kind.equals("c")) s = String.valueOf((char) (v & 255));
      else {
        boolean signed = "di".contains(kind);
        int base = "xpX".contains(kind) ? 16 : kind.equals("o") ? 8 : 10;
        s = Long.toString(signed ? Math.abs((long) v) : Integer.toUnsignedLong(v), base);
        if (kind.equals("X")) s = s.toUpperCase(Locale.ROOT);
        if (prec == 0 && v == 0) s = "";
        if (signed) prefix = v < 0 ? "-" : f.contains("+") ? "+" : f.contains(" ") ? " " : "";
        if (kind.equals("p") || f.contains("#") && base == 16 && v != 0)
          prefix = kind.equals("X") ? "0X" : "0x";
        if (base == 8 && f.contains("#") && !s.startsWith("0")) prefix = "0";
        if (prec < 0 && f.contains("0") && !f.contains("-")) prec = w - prefix.length();
        s = "0".repeat(Math.max(0, prec - s.length())) + s;
      }
      String pad = " ".repeat(Math.max(0, w - prefix.length() - s.length()));
      out.append(f.contains("-") ? prefix + s + pad : pad + prefix + s);
    }
    return out.toString();
  }

  /**
   * Match scanf literals and fields without regular expressions supplied by the guest.
   *
   * @param file optional source stream
   * @param text remaining input
   * @param args guest argument list
   * @param i format index
   * @return converted fields or EOF
   */
  private int scan(File file, String text, int[] args, int i) {
    String fmt = heap.string(args[i++]);
    int n = 0, p = 0;
    for (int j = 0; j < fmt.length(); ) {
      char c = fmt.charAt(j++);
      if (Character.isWhitespace(c)) {
        while (p < text.length() && Character.isWhitespace(text.charAt(p))) p++;
        continue;
      }
      if (c != '%' || fmt.charAt(j) == '%') {
        if (c == '%') j++;
        if (p >= text.length() || text.charAt(p) != c) break;
        p++;
        continue;
      }
      int width = 0;
      while (Character.isDigit(fmt.charAt(j)))
        width = Math.addExact(Math.multiplyExact(width, 10), fmt.charAt(j++) - '0');
      if ("hl".indexOf(fmt.charAt(j)) >= 0) j++;
      char k = fmt.charAt(j++);
      if (k != 'c') while (p < text.length() && Character.isWhitespace(text.charAt(p))) p++;
      if (p == text.length()) break;
      int end = width == 0 ? text.length() : p + Math.min(width, text.length() - p);
      if (k == 'c') {
        int count = Math.max(1, width);
        if (count > end - p) break;
        heap.write(args[i++], bytes(text.substring(p, p + count)));
        p += count;
      } else {
        String pattern =
            switch (k) {
              case 's' -> "\\S+";
              case 'x', 'X' -> "(?:0[xX])?[a-fA-F0-9]+";
              case 'o' -> "[0-7]+";
              case 'd', 'u' -> "[+-]?[0-9]+";
              case 'i' -> "[+-]?(?:0[xX][0-9a-fA-F]+|0[0-7]*|[1-9][0-9]*)";
              default -> throw new IllegalArgumentException("Unsupported scan conversion");
            };
        Matcher m = Pattern.compile(pattern).matcher(text).region(p, end);
        if (!m.lookingAt()) break;
        String s = m.group();
        p = m.end();
        if (k == 's') heap.string(args[i++], s);
        else
          heap.put(
              args[i++],
              4,
              k == 'i'
                  ? Long.decode(s).intValue()
                  : (int)
                      Long.parseLong(
                          s.replaceFirst("^0[xX]", ""),
                          k == 'o' ? 8 : k == 'x' || k == 'X' ? 16 : 10));
      }
      n++;
    }
    if (file != null) {
      file.pos += p;
      if (n == 0 && p == text.length()) file.eof = true;
    }
    return n == 0 && p == text.length() ? -1 : n;
  }

  /**
   * Dispatch a supported stdio call with the original C argument order.
   *
   * @param op C function name
   * @param a evaluated arguments
   * @return C result, including zero handles and EOF
   */
  public int call(String op, int[] a) {
    return call(op, a, false);
  }

  /**
   * Execute one serialized FILE operation; worker reads cannot prompt on a terminal.
   * @param op C function name
   * @param a evaluated arguments
   * @param worker true outside the foreground guest interpreter
   * @return C result, including zero handles and EOF
   */
  public synchronized int call(String op,int[] a,boolean worker){return call(op,a,worker,null);}

  /** Format guest real values without narrowing them to integer argument words. */
  synchronized int call(String op,int[] a,boolean worker,java.math.BigDecimal[] decimals) {
    int x = a.length > 0 ? a[0] : 0;
    File f = null;
    try {
      switch (op) {
        case "open": case "creat": {
          String name=heap.string(x).toUpperCase(Locale.ROOT);
          if (!name.matches("[A-Z0-9@$#]{1,8} [A-Z0-9@$#]{1,8} [A-Z]|DD:[A-Z@$#][A-Z0-9@$#]{0,7}"))
            throw new IllegalArgumentException("Expected CMS file id or DD:name");
          int flags=op.equals("creat")?577:a[1], access=flags&3;
          boolean truncate=(flags&512)!=0, create=(flags&64)!=0, append=(flags&1024)!=0;
          if ((flags & ~1603)!=0 || access==3 || (access==0 && (truncate||create||append)) ||
              files.size()>=64 || descriptors.size()>=64)
            throw new IllegalArgumentException("Unsupported guest open flags or descriptor limit");
          // Never retry a failed access as a truncating open. The CMS adapter
          // validates write permission and returns existing data for append.
          String mode=access==0?"rb":truncate&&create?(access==1?"wb":"wb+"):create?"ab+":"rb+";
          File opened=new File(name,mode);
          opened.positional=!append;
          if (truncate) {opened.size=0; opened.data=new byte[0]; opened.dirty=true;}
          if (create && opened.size==0) opened.dirty=true;
          int fd=3;
          while(descriptors.containsKey(fd)) fd++;
          descriptors.put(fd,new Descriptor(serial,access,append));
          files.put(serial++,opened);
          return fd;
        }
        case "fileno": {
          File existing=files.get(x);
          if(existing==null) return -1;
          for(var entry:descriptors.entrySet()) if(entry.getValue().handle()==x) return entry.getKey();
          int fd=3;
          while(descriptors.containsKey(fd)) fd++;
          int mode=existing.mode.contains("+")?2:existing.mode.startsWith("r")?0:1;
          descriptors.put(fd,new Descriptor(x,mode,existing.mode.startsWith("a")));
          return fd;
        }
        case "read": case "write": case "close": case "lseek": case "fsync": case "isatty": {
          Descriptor desc=descriptors.get(x);
          if(desc==null || (f=files.get(desc.handle()))==null) return op.equals("isatty")?0:-1;
          if(op.equals("isatty")) return f.name.matches("STDIN|STDOUT|STDERR|CONSOLE|TERM3270")?1:0;
          if(op.equals("close")) return call("fclose",new int[]{desc.handle()},worker);
          if(op.equals("fsync")) {f.flush();return 0;}
          if(op.equals("lseek")) {
            if(f.tcp!=null || f.name.matches("STDIN|STDOUT|STDERR|CONSOLE|TERM3270|RDR|PUN|PRT")) return -1;
            return call("fseek",new int[]{desc.handle(),a[1],a[2]},worker)==0?f.pos:-1;
          }
          int count=a[2];
          boolean reading=op.equals("read");
          if(count<0 || count>LIMIT || (reading?desc.access()==1:desc.access()==0)) return -1;
          if(count==0) return 0;
          if(reading) {
            if(worker && f.name.matches("STDIN|CONSOLE|TERM3270")) return -1;
            byte[] data=f.take(count);
            if(data.length!=0)heap.write(a[1],data);
            return data.length;
          }
          if(desc.append()) f.pos=f.size;
          return f.send(heap.read(a[1],count));
        }
        case "fopen":
          {
            String name = heap.string(x).toUpperCase(Locale.ROOT), mode = heap.string(a[1]);
            if (name.startsWith("/DEV/")) name = name.substring(5);
            if (worker && name.matches("STDIN|CONSOLE|TERM3270") && (mode.startsWith("r") || mode.contains("+"))) return 0;
            if (!mode.matches("[rwa](?:b\\+?|\\+b?)?") || files.size() >= 64) return 0;
            files.put(serial, new File(name, mode));
            return serial++;
          }
        case "sprintf":
          {
            String s = format(a,1,decimals);
            heap.string(x, s);
            return s.length();
          }
        case "sscanf":
          return scan(null, heap.string(x), a, 1);
        case "fflush":
          if (x == 0) {
            finish();
            return 0;
          }
          break;
        case "perror":
          return files.get(3).send(bytes(heap.string(x) + ": " + error + "\n"));
      }
      int id =
          switch (op) {
            case "fread", "fwrite" -> a[3];
            case "fgets" -> a[2];
            case "putc", "fputc", "fputs" -> a[1];
            case "printf", "putchar", "puts" -> 2;
            case "getchar", "scanf" -> 1;
            default -> x;
          };
      f = files.get(id);
      if (f == null) throw new IllegalArgumentException("Invalid FILE handle");
      if (worker && f.name.matches("STDIN|CONSOLE|TERM3270")
          && Set.of("fread", "fgets", "getc", "fgetc", "getchar", "scanf", "fscanf").contains(op))
        return op.equals("fread") || op.equals("fgets") ? 0 : -1;
      if (op.equals("fclose")) {
        files.remove(id);
        descriptors.values().removeIf(d -> d.handle()==id);
        if(f.tcp!=null)f.tcp.close();else f.flush();
        return 0;
      }
      if (op.equals("feof")) return f.eof ? 1 : 0;
      if (op.equals("ferror")) return f.bad ? 1 : 0;
      if (op.equals("fflush")) {
        f.flush();
        return 0;
      }
      if (f.tcp != null && Set.of("ftell","rewind","fseek","fscanf").contains(op))
        throw new IllegalArgumentException("TCPIP does not support seeking or formatted input");
      f.load();
      switch (op) {
        case "clearerr":
          f.bad = f.eof = false;
          return 0;
        case "ftell":
          return f.pos;
        case "rewind":
          f.pos = 0;
          f.eof = f.bad = false;
          return 0;
        case "fseek":
          {
            int pos =
                Math.addExact(
                    a[1],
                    switch (a[2]) {
                      case 0 -> 0;
                      case 1 -> f.pos;
                      case 2 -> f.size;
                      default -> -LIMIT - 1;
                    });
            if (pos < 0 || pos > LIMIT || a[2] < 0 || a[2] > 2) return -1;
            f.pos = pos;
            f.eof = false;
            return 0;
          }
        case "fread":
        case "fwrite":
          {
            if (a[1] <= 0 || a[2] <= 0) return 0;
            int n = Math.multiplyExact(a[1], a[2]);
            if (n > LIMIT) throw new IllegalArgumentException("Transfer limit");
            if (op.equals("fwrite")) return f.send(heap.read(x, n)) / a[1];
            byte[] data = f.take(n);
            if (data.length > 0) heap.write(x, data);
            return data.length / a[1];
          }
        case "getc":
        case "fgetc":
        case "getchar":
          {
            byte[] b = f.take(1);
            return b.length == 0 ? -1 : b[0] & 255;
          }
        case "fgets":
          {
            if (a[1] < 2) return 0;
            if(f.tcp!=null){
              if(a[1]>65536)throw new IllegalArgumentException("TCPIP fgets limit");
              java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
              long until=System.nanoTime()+3000000000L;
              while(out.size()<a[1]-1){
                if(System.nanoTime()>until){f.bad=true;break;}
                byte[] b=f.take(1);if(b.length==0)break;
                out.write(b[0]);if(b[0]==10)break;
              }
              if(out.size()==0)return 0;
              heap.string(x,new String(out.toByteArray(),esa390.CodePage.cText()));return x;
            }
            int start = f.pos;
            while (f.pos < f.size && f.pos - start < a[1] - 1) if (f.take(1)[0] == 10) break;
            if (start == f.pos) {
              f.eof = true;
              return 0;
            }
            heap.string(x, new String(f.data, start, f.pos - start, esa390.CodePage.cText()));
            return x;
          }
        case "putchar":
        case "putc":
        case "fputc":
          f.send(new byte[] {(byte) x});
          return x & 255;
        case "puts":
        case "fputs":
          return f.send(bytes(heap.string(x) + (op.equals("puts") ? "\n" : "")));
        case "printf":
        case "fprintf":
          return f.send(bytes(format(a,op.equals("printf")?0:1,decimals)));
        case "scanf":
        case "fscanf":
          {
            if (!f.mode.startsWith("r") && !f.mode.contains("+")) return -1;
            return scan(
                f,
                new String(
                    f.data, Math.min(f.size, f.pos), Math.max(0, f.size - f.pos), esa390.CodePage.cText()),
                a,
                op.equals("scanf") ? 0 : 1);
          }
        default:
          throw new IllegalArgumentException("Unknown stdio function " + op);
      }
    } catch (Exception e) {
      // Clojure drivers can propagate checked device errors across the interface.
      error = e.getMessage();
      if (f != null) {
        f.bad = true;
        if (op.equals("fflush")) f.dirty = false;
      }
      return switch (op) {
        case "fopen", "fread", "fwrite", "fgets" -> 0;
        default -> -1;
      };
    }
  }
}
