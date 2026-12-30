// TCPIP.md — bounded outbound TCP device, disabled unless configured by the VM operator.
package esa390.c;

import java.io.IOException;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.Semaphore;

/** An owned, nonblocking socket with bounded operations. No host socket IDs escape to the guest. */
public final class TcpConnection implements AutoCloseable {
  /** Connection concurrency limit. */
  private static final Semaphore SLOTS = new Semaphore(64);
  /** Maximum transfer per connection. */
  private static final int MAX_CHUNK = 65536, MAX_TOTAL = 4 * 1024 * 1024;
  /** Socket wait limit. */
  private static final long TIMEOUT = 3000000000L;
  /** Channel for TcpConnection. */
  private final SocketChannel channel;
  /** Selector for TcpConnection. */
  private final Selector selector;
  /** Output closed for TcpConnection. */
  private boolean closed, eof, outputClosed;
  /** Received for TcpConnection. */
  private int sent, received;

  /** Initialize the TcpConnection instance from its supplied state.
   * @param channel channel for TcpConnection
   * @param selector selector for TcpConnection
   */
  private TcpConnection(SocketChannel channel, Selector selector) {
    this.channel = channel;
    this.selector = selector;
  }

  /** Open an explicitly allowed IPv4 endpoint. No DNS or wildcard rules.
   * @param endpoint endpoint for open
   * @return result of open
   * @throws IOException if the device operation fails
   */
  public static TcpConnection open(String endpoint) throws IOException {
    byte[] ip = authorize(endpoint);
    int port = Integer.parseInt(endpoint.split(":")[1]);
    return connect(ip, port);
  }

  /** Validate one canonical address against the operator policy. */
  static byte[] authorize(String endpoint) throws IOException {
    if (endpoint == null || !endpoint.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}:[0-9]{1,5}"))
      throw new IOException("TCPIP requires numeric IPv4:port");
    String[] pair = endpoint.split(":");
    String[] octets = pair[0].split("\\.");
    byte[] ip = new byte[4];
    for (int i = 0; i < 4; i++) {
      int n = Integer.parseInt(octets[i]);
      if (n > 255 || !octets[i].equals(Integer.toString(n))) throw new IOException("Invalid IPv4 address");
      ip[i] = (byte)n;
    }
    int port = Integer.parseInt(pair[1]);
    if (port < 1 || port > 65535 || !pair[1].equals(Integer.toString(port))) throw new IOException("Invalid TCP port");
    String allow = System.getProperty("esa390.tcpip.allow", System.getenv().getOrDefault("ESA390_TCPIP_ALLOWED", ""));
    if (Arrays.stream(allow.split(",")).map(String::trim).noneMatch(endpoint::equals))
      throw new IOException("TCPIP endpoint not enabled by operator");
    return ip;
  }

  /** Allocate the socket only after admission. */
  private static TcpConnection connect(byte[] ip, int port) throws IOException {
    if (!SLOTS.tryAcquire()) throw new IOException("TCPIP connection limit");
    SocketChannel ch = null; Selector sel = null;
    try {
      ch = SocketChannel.open();
      ch.configureBlocking(false);
      sel = Selector.open();
      ch.register(sel, SelectionKey.OP_CONNECT);
      TcpConnection result = new TcpConnection(ch, sel);
      if (!ch.connect(new InetSocketAddress(InetAddress.getByAddress(ip), port))) {
        long until = System.nanoTime() + TIMEOUT;
        while (!ch.finishConnect()) result.await(SelectionKey.OP_CONNECT, until);
      }
      return result;
    } catch (IOException | RuntimeException e) {
      if (ch != null) try { ch.close(); } catch(IOException ignored) {}
      if (sel != null) try { sel.close(); } catch(IOException ignored) {}
      SLOTS.release();
      throw e;
    }
  }

  /** Wait for the requested socket operation within the connection timeout.
   * @param op op for await
   * @param until until for await
   * @throws IOException if the device operation fails
   */
  private void await(int op, long until) throws IOException {
    channel.keyFor(selector).interestOps(op);
    long remaining;
    while ((remaining = until - System.nanoTime()) > 0) {
      if (Thread.currentThread().isInterrupted()) throw new IOException("TCPIP interrupted");
      int n = selector.select(Math.max(1, (remaining + 999999) / 1000000));
      selector.selectedKeys().clear();
      if (n > 0) return;
    }
    throw new SocketTimeoutException("TCPIP timeout");
  }

  /** Check whether the channel can progress without blocking.
   * @throws IOException if the device operation fails
   */
  private void ready() throws IOException {
    if (closed) throw new IOException("TCPIP connection closed");
  }

  /** Send all requested bytes or fail; every operation has a deadline.
   * @param data record buffer
   * @return computed integer or guest status
   * @throws IOException if the device operation fails
   */
  public synchronized int send(byte[] data) throws IOException {
    ready();
    if (outputClosed || data.length > MAX_CHUNK || sent + data.length > MAX_TOTAL) throw new IOException("TCPIP send quota or shutdown");
    ByteBuffer b = ByteBuffer.wrap(data);
    long until = System.nanoTime() + TIMEOUT;
    try {
      while (b.hasRemaining()) {
        int n = channel.write(b);
        sent += n;
        if (n == 0) await(SelectionKey.OP_WRITE, until);
        if (System.nanoTime() > until && b.hasRemaining()) throw new SocketTimeoutException("TCPIP send timeout");
      }
      return data.length;
    } catch (IOException e) { close(); throw e; }
  }

  /** Read available bytes, waiting until at least one arrives or the remote side closes.
   * @param count count for receive
   * @return encoded byte sequence
   * @throws IOException if the device operation fails
   */
  public synchronized byte[] receive(int count) throws IOException {
    ready();
    if (count < 1 || count > MAX_CHUNK) throw new IOException("TCPIP receive count 1..65536");
    if (eof) return new byte[0];
    ByteBuffer b = ByteBuffer.allocate(Math.min(count, MAX_TOTAL - received + 1));
    long until = System.nanoTime() + TIMEOUT;
    while (true) {
      int n = channel.read(b);
      if (n < 0) { eof = true; return new byte[0]; }
      if (n > 0) {
        received += n;
        if (received > MAX_TOTAL) { close(); throw new IOException("TCPIP receive quota"); }
        return Arrays.copyOf(b.array(), n);
      }
      await(SelectionKey.OP_READ, until);
    }
  }

  /** Return true only after a remote EOF was actually read.
   * @return whether the condition holds
   */
  public synchronized boolean eof() { return eof; }

  /** Half-close the outbound direction while still permitting reads.
   * @throws IOException if the device operation fails
   */
  public synchronized void shutdownOutput() throws IOException {
    ready();
    if (!outputClosed) { channel.shutdownOutput(); outputClosed = true; }
  }

  /** Release the connection exactly once, including on exceptional guest exit. */
  @Override public synchronized void close() {
    if (closed) return;
    closed = true;
    try { channel.close(); } catch(IOException ignored) {}
    try { selector.close(); } catch(IOException ignored) {}
    SLOTS.release();
  }
}
