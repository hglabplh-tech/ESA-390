// HTTP.md
package esa390.c;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Shared bounded text client. No shell, redirects, cookies or HTTP proxies. */
public final class WebRequest {
  private WebRequest() {}
  private static final ExecutorService workers = new ThreadPoolExecutor(0,8,30,TimeUnit.SECONDS,
      new SynchronousQueue<>(),r->{Thread t=new Thread(r,"guest-web");t.setDaemon(true);return t;});
  private static final HttpClient tcp = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY)
      .connectTimeout(Duration.ofSeconds(3)).build();
  private static volatile HttpClient quic;

  /** Load the separately replaceable HTTP/3 provider only on demand. */
  private static synchronized HttpClient provider() throws Exception {
    if(quic==null) {
      HttpClient.Builder builder=(HttpClient.Builder)Class.forName("tech.kwik.flupke.Http3Client")
          .getMethod("newBuilder").invoke(null);
      quic=builder.connectTimeout(Duration.ofSeconds(3)).build();
    }
    return quic;
  }

  /** Run one request with a hard caller deadline.
   * @param request version, method, absolute numeric URL and optional UTF-8 data
   * @return version and status line followed by UTF-8 response text or ERROR
   */
  public static String call(String request) {
    Future<String> task=null;
    try {
      task=workers.submit(()->send(request));
      return task.get(12,TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt(); return "ERROR INTERRUPTED";
    } catch (TimeoutException e) {return "ERROR TIMEOUT";}
      catch (RejectedExecutionException e) {return "ERROR BUSY";}
      catch (Exception e) {return "ERROR TRANSPORT";}
    finally {if(task!=null && !task.isDone())task.cancel(true);}
  }

  /** Require explicit operator admission for UDP in addition to TCP. */
  static boolean quicAllowed(String endpoint) {
    return Arrays.stream(System.getProperty("esa390.quic.allow",
      System.getenv().getOrDefault("ESA390_QUIC_ALLOWED","")).split(","))
      .map(String::trim).anyMatch(endpoint::equals);
  }

  /** Use the TCP device admission rules and an additional QUIC endpoint grant. */
  private static String send(String request) throws Exception {
    String[] p=request.strip().split("\\s+",4);
    if(p[0].equals("QUIC") || p[0].equals("QUICHEX"))return QuicExchange.send(p);
    if(p.length<3 || !p[1].matches("GET|HEAD|POST|PUT|DELETE|OPTIONS|PATCH") || p[2].length()>4096)
      return "ERROR REQUEST";
    URI uri=URI.create(p[2]);
    boolean tls="https".equals(uri.getScheme());
    if((!tls && !"http".equals(uri.getScheme())) || uri.getRawUserInfo()!=null ||
       uri.getFragment()!=null || uri.getHost()==null || !uri.getHost().matches("[0-9.]+"))
      return "ERROR URL";
    int port=uri.getPort()<0?(tls?443:80):uri.getPort();
    String endpoint=uri.getHost()+":"+port;
    if(!uri.getRawAuthority().equals(uri.getHost()+(uri.getPort()<0?"":":"+port)))
      return "ERROR URL";
    TcpConnection.authorize(endpoint);
    boolean h3=p[0].matches("3([.]0)?");
    if(!h3 && !p[0].matches("1[.]1|2([.]0)?")) return "ERROR VERSION";
    if(h3 && (!tls || !quicAllowed(endpoint))) return "ERROR QUIC DENIED";
    byte[] data=p.length==4?p[3].getBytes(StandardCharsets.UTF_8):new byte[0];
    if(data.length>65536) return "ERROR LIMIT";
    HttpRequest.Builder b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
      .method(p[1],data.length==0?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofByteArray(data));
    HttpClient.Version wanted=p[0].equals("1.1")?HttpClient.Version.HTTP_1_1:HttpClient.Version.HTTP_2;
    if(!h3)b.version(wanted);
    var result=(h3?provider():tcp).send(b.build(),HttpResponse.BodyHandlers.ofInputStream());
    try(var stream=result.body()) {
      if(!h3 && result.version()!=wanted)return "ERROR VERSION";
      byte[] raw=stream.readNBytes(65537);
      if(raw.length>65536)return "ERROR LIMIT";
      String text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();
      if(text.indexOf(0)>=0)return "ERROR BINARY";
      return "HTTP/"+(h3?"3":p[0].equals("1.1")?"1.1":"2")+" "+result.statusCode()+"\n"+text;
    }
  }
}
