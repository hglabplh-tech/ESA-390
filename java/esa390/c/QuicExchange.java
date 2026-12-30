// HTTP.md
package esa390.c;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import tech.kwik.core.QuicClientConnection;

/** Single-stream QUIC exchange with a caller-provided application protocol. */
final class QuicExchange {
  private QuicExchange() {}

  /** Send a single message followed by FIN and read a bounded reply through FIN. */
  static String send(String[] p) throws Exception {
    if(p.length!=4 || !p[1].matches("[a-zA-Z0-9._/-]{1,64}"))return "ERROR REQUEST";
    TcpConnection.authorize(p[2]);
    if(!WebRequest.quicAllowed(p[2]))return "ERROR QUIC DENIED";
    String[] address=p[2].split(":");
    boolean hex=p[0].equals("QUICHEX");
    if(p[3].length()>(hex?131072:65536))return "ERROR LIMIT";
    byte[] data=hex?HexFormat.of().parseHex(p[3]):p[3].getBytes(StandardCharsets.UTF_8);
    if(data.length>65536)return "ERROR LIMIT";
    QuicClientConnection connection=QuicClientConnection.newBuilder()
      .host(address[0]).port(Integer.parseInt(address[1])).preferIPv4()
      .applicationProtocol(p[1]).connectTimeout(Duration.ofSeconds(3))
      .maxIdleTimeout(Duration.ofSeconds(8)).build();
    try {
      connection.connect();
      var stream=connection.createStream(true);
      try(var output=stream.getOutputStream()){output.write(data);}
      try(var input=stream.getInputStream()){
        byte[] response=input.readNBytes(65537);
        if(response.length>65536)return "ERROR LIMIT";
        String value=hex?HexFormat.of().formatHex(response):
          StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(response)).toString();
        return value.indexOf(0)>=0?"ERROR BINARY":"QUIC OK\n"+value;
      }
    } finally {connection.close();}
  }
}
