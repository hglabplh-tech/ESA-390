// C90-835.md
package esa390.c;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import org.anarres.cpp.*;

/** Run the macro engine in a bounded JVM. Header requests go back to the guest disk reader. */
public final class CPreprocessor {
  private static final int LIMIT = 2097152;
  private static final Set<String> SYSTEM = Set.of("stdio.h","stdlib.h","stddef.h","string.h","strings.h","unistd.h","fcntl.h",
      "esa390.h","pthread.h","semaphore.h","mvsipc.h","limits.h","float.h","math.h","errno.h","stdint.h","stdarg.h","setjmp.h","signal.h","ctype.h","assert.h","time.h","inttypes.h");
  private CPreprocessor() {}

  /** Send a UTF-8 frame without the 64K modified UTF length limit. */
  private static void send(DataOutputStream out, String text) throws IOException {
    byte[] b=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    if(b.length>LIMIT) throw new IOException("C preprocessor size limit");
    out.writeInt(b.length); out.write(b); out.flush();
  }

  /** Read one complete bounded frame. */
  private static String receive(DataInputStream in) throws IOException {
    int n=in.readInt();
    if(n<0||n>LIMIT) throw new IOException("C preprocessor size limit");
    byte[] b=new byte[n]; in.readFully(b);
    return new String(b,java.nio.charset.StandardCharsets.UTF_8);
  }

  /** Expand directives without exposing host include paths or guest-controlled process options. */
  public static String expand(String source, Function<String,String> reader) throws IOException {
    return mapped(source,reader,"","");
  }

  /** Accept only whitelisted guest aliases and one-token per-unit compiler definitions. */
  public static String mapped(String source, Function<String,String> reader,String unit,String map) throws IOException {
    Map<String,String> aliases=new LinkedHashMap<>();
    Map<String,String> defines=new LinkedHashMap<>();
    for(String line:map.split("\\R")){
      if(line.isBlank()||line.startsWith("*"))continue;
      String[] parts=line.trim().split("\\s+");
      if(parts.length==4&&parts[1].equals("DEFINE")&&parts[2].matches("[a-zA-Z_][a-zA-Z_0-9]*")&&parts[3].matches("[0-9]+")){
        if(parts[0].equalsIgnoreCase(unit))defines.put(parts[2],parts[3]);
      }else if(parts.length==2&&parts[0].matches("([a-zA-Z0-9_-]+/)*[a-zA-Z0-9_-]+[.]h")&&
          parts[1].matches("[A-Z0-9@$#_]{1,8}")&&!SYSTEM.contains(parts[0])&&aliases.putIfAbsent(parts[0],parts[1])==null){
        // Valid mapping. The child sees only virtual CMS members.
      }else throw new IOException("Invalid or duplicate CHEADERS record: "+line);
    }
    if(aliases.size()+defines.size()>512)throw new IOException("CHEADERS limit");
    String javaExe=System.getProperty("java.home")+File.separator+"bin"+File.separator+"java";
    Process child=new ProcessBuilder(javaExe,"-XX:-UsePerfData","-Xmx96m","-cp",System.getProperty("java.class.path"),
        CPreprocessor.class.getName()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    var timer=Executors.newSingleThreadScheduledExecutor();
    // Include CMS disk latency in the deadline for large translation units.
    timer.schedule(child::destroyForcibly,120,TimeUnit.SECONDS);
    Map<String,String> headers=new HashMap<>();
    try(var in=new DataInputStream(child.getInputStream());var out=new DataOutputStream(child.getOutputStream())){
      out.writeInt(aliases.size());
      for(var entry:aliases.entrySet()){send(out,entry.getKey());send(out,entry.getValue());}
      out.writeInt(defines.size());
      for(var entry:defines.entrySet()){send(out,entry.getKey());send(out,entry.getValue());}
      send(out,source);
      for(int count=0;count<=128;count++){
        int op=in.readUnsignedByte();
        String text=receive(in);
        if(op==0)return text;
        if(op==2)throw new IOException(text);
        if(op!=1||!text.matches("[A-Za-z0-9@$#_]{1,8}"))throw new IOException("Invalid CMS header name");
        String body=headers.computeIfAbsent(text.toUpperCase(Locale.ROOT),reader);
        if(body==null)throw new IOException("Missing header "+text);
        send(out,body);
      }
      throw new IOException("Too many headers");
    }catch(EOFException ex){throw new IOException("Preprocessor stopped or exceeded resource limit",ex);}
    finally{timer.shutdownNow();child.destroyForcibly();}
  }

  /** Virtual files represent CMS members. No path is passed to the Java file system. */
  private record Header(String path,DataInputStream in,DataOutputStream out) implements VirtualFile {
    public boolean isFile(){return path.matches("(?i)[a-z0-9@$#_]{1,8}\\.h")||SYSTEM.contains(path);}
    public String getPath(){return path;}
    public String getName(){return path;}
    public VirtualFile getParentFile(){return null;}
    public VirtualFile getChildFile(String n){return new Header(n,in,out);}
    public Source getSource() throws IOException {
      String body;
      if(SYSTEM.contains(path)){
        body=switch(path){
          case "unistd.h" -> "typedef long ssize_t; typedef long off_t;\n#define STDIN_FILENO 0\n#define STDOUT_FILENO 1\n#define STDERR_FILENO 2\n";
          case "fcntl.h" -> "#define O_RDONLY 0\n#define O_WRONLY 1\n#define O_RDWR 2\n#define O_CREAT 64\n#define O_TRUNC 512\n#define O_APPEND 1024\n";
          case "stdint.h","inttypes.h" -> "typedef signed char int8_t; typedef unsigned char uint8_t; typedef short int16_t; typedef unsigned short uint16_t; typedef int int32_t; typedef unsigned int uint32_t; typedef long intptr_t; typedef unsigned long uintptr_t;\n";
          case "stdarg.h" -> "typedef int va_list;\n#define va_start(ap,last) ((ap)=__vastart())\n#define va_end(ap) ((ap)=0)\n#define va_arg(ap,T) __vaarg(ap,T)\n";
          case "setjmp.h" -> "typedef int jmp_buf;\n#define setjmp(b) __savejmp(&(b))\n#define longjmp(b,n) __throwjmp(&(b),(n))\n";
          case "signal.h" -> "typedef int sig_atomic_t;\n#define SIGINT 2\n#define SIGABRT 6\n#define SIGTERM 15\n";
          case "time.h" -> "typedef long time_t; typedef long clock_t; struct tm {int tm_sec,tm_min,tm_hour,tm_mday,tm_mon,tm_year,tm_wday,tm_yday,tm_isdst;};\n#define CLOCKS_PER_SEC 1000L\n";
          case "assert.h" -> "#ifdef NDEBUG\n#define assert(x) ((void)0)\n#else\n#define assert(x) ((x)?(void)0:abort())\n#endif\n";
          case "limits.h" -> "#define CHAR_BIT 8\n#define INT_MAX 2147483647\n#define LONG_MAX 2147483647L\n#define UINT_MAX 4294967295U\n#define ULONG_MAX 4294967295UL\n#define INT_MIN (-INT_MAX-1)\n#define LONG_MIN (-LONG_MAX-1L)\n";
          case "float.h" -> "#define FLT_RADIX 16\n#define FLT_MANT_DIG 6\n#define DBL_MANT_DIG 14\n";
          default -> "\n";
        };
      }else{
        out.writeByte(1);send(out,path.substring(0,path.length()-2));body=receive(in);
      }
      return new StringLexerSource(body+"\n",true);
    }
  }

  /** Private worker protocol. The preprocessor always uses the virtual file system. */
  public static void main(String[] args) throws IOException {
    var in=new DataInputStream(System.in);
    var out=new DataOutputStream(System.out);
    StringBuilder b=new StringBuilder();
    try(Preprocessor pp=new Preprocessor(){
      @Override protected void pragma(Token name,List<Token> value) throws IOException,LexerException {
        if(Set.of("amode","rmode","heap").contains(name.getText().toLowerCase(Locale.ROOT))){
          b.append("\n#pragma ").append(name.getText());
          for(Token t:value)b.append(t.getText());
          b.append('\n');
        }else super.pragma(name,value);
      }
    }){
      Map<String,String> aliases=new HashMap<>();
      for(int i=in.readInt();i>0;i--)aliases.put(receive(in),receive(in)+".h");
      for(int i=in.readInt();i>0;i--)pp.addMacro(receive(in),receive(in));
      pp.setFileSystem(new VirtualFileSystem(){
        public VirtualFile getFile(String path){return new Header(aliases.getOrDefault(path,path),in,out);}
        public VirtualFile getFile(String dir,String name){return getFile(name);}
      });
      pp.setSystemIncludePath(List.of("cms"));
      pp.setQuoteIncludePath(List.of("cms"));
      pp.addMacro("__STDC__","1");pp.addMacro("__ESA390__","1");
      pp.addInput(new StringLexerSource(receive(in)+"\n",true));
      for(;;){
        Token t=pp.token();
        if(t.getType()==Token.EOF)break;
        if(b.length()>LIMIT)throw new IOException("Expansion limit");
        b.append(t.getText());
      }
      out.writeByte(0);send(out,b.toString());
    }catch(Exception e){out.writeByte(2);send(out,"C preprocessing: "+e.getMessage());}
  }
}
