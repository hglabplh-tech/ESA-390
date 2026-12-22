// See C-DEVICES.md for address spaces, ownership and allocation limits.
package esa390.c;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Checked big-endian C objects. Addresses are guest offsets, never JVM pointers. */
public final class Heap {
  /**
   * Create an empty address space with identical bounds.
   *
   * @return private child arena
   */
  Heap child() {
    return new Heap(start, limit);
  }

  /** First byte above the 24-bit line. */
  public static final int LINE = 1 << 24;

  /** Gaps in the ordered map are available for first-fit reuse. */
  private final NavigableMap<Integer, byte[]> blocks = new TreeMap<>();

  /** Reserve the loaded image before placing any C objects. */
  private final int start;

  /** Exclusive end of configured storage. */
  private final int limit;

  /** Application-owned blocks, excluding automatic variables and literals. */
  private final Set<Integer> dynamic = new HashSet<>();

  /**
   * Start a private arena.
   *
   * @param start first usable address
   * @param limit exclusive guest storage bound
   */
  public Heap(int start, int limit) {
    this.start = Math.max(4096, (start + 7) & ~7);
    this.limit = limit;
  }

  /**
   * Find an aligned gap in exactly one region. Long arithmetic prevents wrapped sizes.
   *
   * @param n byte count
   * @param above select the upper region
   * @param owned whether free may release the result
   * @return guest address or zero on exhaustion
   */
  public synchronized int allocate(long n, boolean above, boolean owned) {
    if (n <= 0 || n > limit || blocks.size() >= 16384) return 0;
    int first = above ? Math.max(start, LINE) : start, end = above ? limit : Math.min(limit, LINE);
    long p = first;
    if (p + n > end) return 0;
    for (var e : blocks.subMap(first, true, end, false).entrySet()) {
      if (p + n <= e.getKey()) break;
      p = (e.getKey() + (long) e.getValue().length + 7) & ~7L;
    }
    if (p + n > end) return 0;
    blocks.put((int) p, new byte[(int) n]);
    if (owned) dynamic.add((int) p);
    return (int) p;
  }

  /**
   * Release runtime-owned storage when a scope ends.
   *
   * @param p base address
   */
  synchronized void discard(int p) {
    blocks.remove(p);
  }

  /**
   * Reject double frees, interior pointers and non-heap objects.
   *
   * @param p allocation base or NULL
   */
  public synchronized void free(int p) {
    if (p == 0) return;
    if (!dynamic.remove(p)) throw new IllegalArgumentException("Invalid free");
    discard(p);
  }

  /**
   * Preserve both the old contents and the allocation on failure.
   *
   * @param p original address
   * @param n new byte count
   * @param high default region for a null pointer
   * @return replacement address or zero
   */
  synchronized int resize(int p, int n, boolean high) {
    if (p == 0) return allocate(n, high, true);
    if (!dynamic.contains(p)) throw new IllegalArgumentException("Invalid realloc");
    if (n == 0) {
      free(p);
      return 0;
    }
    byte[] old = blocks.get(p);
    var next = blocks.higherKey(p);
    int bound = p < LINE ? Math.min(limit, LINE) : limit;
    if (n > 0 && (long) p + n <= Math.min(bound, next == null ? bound : next)) {
      blocks.put(p, Arrays.copyOf(old, n));
      return p;
    }
    int q = allocate(n, p >= LINE, true);
    if (q != 0) {
      System.arraycopy(old, 0, blocks.get(q), 0, Math.min(n, old.length));
      free(p);
    }
    return q;
  }

  /**
   * Resolve an entire span before accessing any part of it.
   *
   * @param p guest address
   * @param n length
   * @return owning object
   */
  private Map.Entry<Integer, byte[]> span(int p, int n) {
    var e = blocks.floorEntry(p);
    if (e == null || n < 0 || (long) p - e.getKey() + n > e.getValue().length)
      throw new IllegalArgumentException("C storage violation at " + p + " length " + n);
    return e;
  }

  /**
   * Copy guest bytes out of the arena.
   *
   * @param p address
   * @param n number of bytes
   * @return independent byte array
   */
  synchronized byte[] read(int p, int n) {
    var e = span(p, n);
    int i = p - e.getKey();
    return Arrays.copyOfRange(e.getValue(), i, i + n);
  }

  /**
   * Store a byte sequence within a single live allocation.
   *
   * @param p address
   * @param b data to copy
   */
  synchronized void write(int p, byte[] b) {
    var e = span(p, b.length);
    System.arraycopy(b, 0, e.getValue(), p - e.getKey(), b.length);
  }

  /**
   * Decode a bounded null-terminated string.
   *
   * @param p address
   * @return text in the runtime's single-byte encoding
   */
  synchronized String string(int p) {
    var e = span(p, 1);
    int i = p - e.getKey(), j = i;
    byte[] b = e.getValue();
    while (j < b.length && b[j] != 0 && j - i <= 1048576) j++;
    if (j >= b.length || b[j] != 0) throw new IllegalArgumentException("Unterminated C string");
    return new String(b, i, j - i, StandardCharsets.ISO_8859_1);
  }

  /**
   * Store a string including its terminator.
   *
   * @param p destination
   * @param s text
   */
  synchronized void string(int p, String s) {
    write(p, (s + '\0').getBytes(StandardCharsets.ISO_8859_1));
  }

  /**
   * Load a guest scalar.
   *
   * @param p address
   * @param n scalar width
   * @return unsigned byte or signed fullword
   */
  synchronized int get(int p, int n) {
    int v = 0;
    for (byte b : read(p, n)) v = (v << 8) | (b & 255);
    return v;
  }

  /**
   * Store a guest scalar.
   *
   * @param p address
   * @param n width
   * @param v value
   */
  synchronized void put(int p, int n, int v) {
    byte[] b = new byte[n];
    for (int i = n - 1; i >= 0; i--) {
      b[i] = (byte) v;
      v >>>= 8;
    }
    write(p, b);
  }
}
