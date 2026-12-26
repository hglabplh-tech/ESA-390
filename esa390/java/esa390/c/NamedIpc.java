// See MVS-NAMED-IPC.md. One bounded namespace per IPL, never static or host-global.
package esa390.c;

/** Station-owned named IPC registry. Its object identity is an IPL generation. */
public final class NamedIpc implements AutoCloseable {
  /** The shared registry behind all admitted batch C invocations. */
  final GuestIpc registry = new GuestIpc(true);
  /** Monotonic invocation group counter; reserve IDs for up to 64 descendant tasks. */
  private int serial;
  /** True after system shutdown. */
  private boolean closed;

  /** Create an empty, isolated station namespace. */
  public NamedIpc() {}

  /**
   * Allocate globally unique address-space IDs for one C invocation.
   * @return base identity or zero after shutdown/exhaustion
   */
  synchronized int newGroup() {
    return closed || serial >= Integer.MAX_VALUE / 128 - 1 ? 0 : ++serial * 128;
  }

  /** Invalidate this generation and wake all blocked transfers. */
  @Override
  public synchronized void close() {
    closed = true;
    registry.close();
  }
}
