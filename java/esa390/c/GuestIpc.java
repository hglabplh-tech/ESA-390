// See MVS-IPC.md. Bounded job-local IPC; no host file descriptors or OS IPC.
package esa390.c;

import java.util.*;
import java.util.function.IntSupplier;

/** One IPC namespace for an MVS C invocation, shared by its guest address spaces. */
final class GuestIpc {
  /** Maximum live objects per job, including removed but mapped segments. */
  static final int MAX_OBJECTS = 32;
  /** Maximum total reserved IPC bytes per job. */
  static final int MAX_BYTES = 4 * 1024 * 1024;
  /** Never reuse handles during an invocation. */
  static final int MAX_CREATED = 256;
  /** Maximum shared segment size. */
  static final int MAX_SEGMENT = 1024 * 1024;
  /** Maximum pipe capacity and transfer size. */
  static final int MAX_PIPE = 65536;
  /** Maximum messages in one queue. */
  static final int MAX_MESSAGES = 64;
  /** Maximum bytes per message. */
  static final int MAX_MESSAGE = 4096;
  /** Pipe read/write rights and nonblocking operation flag. */
  static final int READ = 1, WRITE = 2, NOWAIT = 1;
  /** Named handle space is disjoint from job-local handles and task IDs. */
  static final int NAMED_BASE = 100000;

  /**
   * Mapping record ties an address to the actual process heap.
   * @param heap attached heap
   * @param address local mapping base
   */
  private record Mapping(Heap heap, int address) {}

  /** Common object accounting. */
  private abstract static class Resource {
    /** Creator process and reserved byte count. */
    final int owner, bytes;
    /** Published name key, null for private or unlinked objects. */
    String nameKey;
    /** Address spaces which explicitly opened a named segment or queue. */
    final Set<Integer> opened = new HashSet<>();
    /**
     * Account for the new object.
     * @param owner creator process
     * @param bytes reserved memory
     */
    Resource(int owner, int bytes) { this.owner = owner; this.bytes = bytes; }
  }

  /** Shared byte storage mapped directly in participating heaps. */
  private static final class Segment extends Resource {
    /** Shared backing data, guarded by its own monitor for loads and stores. */
    final byte[] data;
    /** One mapping per address space. */
    final Map<Integer, Mapping> mappings = new HashMap<>();
    /** Removed segments survive until the final detach. */
    boolean removed;
    /**
     * Create zero-initialized shared bytes.
     * @param owner creator process
     * @param bytes segment size
     */
    Segment(int owner, int bytes) { super(owner, bytes); data = new byte[bytes]; }
  }

  /** Byte-stream ring buffer with per-address-space endpoint rights. */
  private static final class Pipe extends Resource {
    /** Circular byte storage. */
    final byte[] data;
    /** Process endpoint masks. */
    final Map<Integer, Integer> ends = new HashMap<>();
    /** Read cursor and queued byte count. */
    int head, size;
    /**
     * New pipe; creator initially owns both ends.
     * @param pid creator process
     * @param capacity buffer size
     */
    Pipe(int pid, int capacity) {
      super(pid, capacity);
      data = new byte[capacity];
      ends.put(pid, READ | WRITE);
    }
    /**
     * Check for any live endpoint of one type.
     * @param direction required right
     * @return true if a process owns that right
     */
    boolean has(int direction) {
      for (int mask : ends.values()) if ((mask & direction) != 0) return true;
      return false;
    }
  }

  /** FIFO of independent binary messages; no implicit string conversion. */
  private static final class Queue extends Resource {
    /** Maximum queued records and record size. */
    final int count, length;
    /** Message boundaries are preserved. */
    final ArrayDeque<byte[]> messages = new ArrayDeque<>();
    /**
     * Reserve a bounded queue.
     * @param owner creator process
     * @param count maximum messages
     * @param length maximum message bytes
     */
    Queue(int owner, int count, int length) {
      super(owner, count * length);
      this.count = count;
      this.length = length;
    }
  }

  /** Monotonic handles and live-object accounting, guarded by this monitor. */
  private final Map<Integer, Resource> objects = new HashMap<>();
  /** Lifetime allocation count and reserved bytes. */
  private int serial, reserved;
  /** True for the station-wide namespace, false for a private job. */
  private final boolean named;
  /** Name index for this IPL generation, guarded by this monitor. */
  private final Map<String, Integer> names = new HashMap<>();
  /** Permanently set at termination of this namespace. */
  private boolean closed;

  /** Empty namespace, created for one job. */
  GuestIpc() { this(false); }

  /**
   * Create a namespace with explicit publishing/opening semantics.
   * @param named true for a station-wide namespace
   */
  GuestIpc(boolean named) { this.named = named; }

  /**
   * Normalize only bounded logical names, never host paths.
   * @param kind segment, pipe or queue
   * @param name guest-supplied logical name
   * @return canonical type-qualified key or null
   */
  private static String key(String kind, String name) {
    return name != null && name.matches("[A-Za-z][A-Za-z0-9._-]{0,31}")
        ? kind + ":" + name.toUpperCase(Locale.ROOT) : null;
  }

  /**
   * Test the named open right; private job handles keep their prior contract.
   * @param object requested resource
   * @param pid address-space identity
   * @return whether the caller can use the resource
   */
  private boolean allowed(Resource object, int pid) { return !named || object.opened.contains(pid); }

  /**
   * Create or open a named resource. Named pipes open selected ends immediately.
   * @param pid address space
   * @param kind SHM, PIPE or MQ
   * @param name logical name
   * @param creating true for exclusive creation
   * @param first byte size or queue count
   * @param second pipe endpoint mask or message size
   * @return handle or negative error
   */
  synchronized int namedOpen(int pid, String kind, String name, boolean creating, int first, int second) {
    String k = key(kind, name);
    if (!named || k == null) return -22;
    if (closed) return -43;
    int mask = creating ? second : first;
    if (kind.equals("PIPE") && (mask <= 0 || (mask & ~3) != 0)) return -22;
    Integer existing = names.get(k);
    if (creating) {
      if (existing != null) return -17;
      int id = switch (kind) {
        case "SHM" -> shmCreate(pid, first);
        case "PIPE" -> pipeCreate(pid, first);
        case "MQ" -> mqCreate(pid, first, second);
        default -> -22;
      };
      if (id < 0) return id;
      Resource object = objects.get(id);
      object.nameKey = k;
      names.put(k, id);
      if (object instanceof Pipe pipe) pipe.ends.put(pid, mask);
      else object.opened.add(pid);
      notifyAll();
      return id;
    }
    if (existing == null) return -2;
    Resource object = objects.get(existing);
    if (object instanceof Pipe pipe) pipe.ends.merge(pid, mask, (a, b) -> a | b);
    else object.opened.add(pid);
    notifyAll();
    return existing;
  }

  /**
   * Remove a published name. Segments retain mappings; pipes retain open ends;
   * queues are immediately removed and wake waiting transfers.
   * @param kind resource type
   * @param name logical name
   * @return zero or positive error
   */
  synchronized int namedUnlink(String kind, String name) {
    String k = key(kind, name);
    if (!named || k == null) return 22;
    if (closed) return 43;
    Integer id = names.remove(k);
    if (id == null) return 2;
    Resource object = objects.get(id);
    object.nameKey = null;
    if (object instanceof Segment segment) {
      segment.removed = true;
      if (segment.mappings.isEmpty()) remove(id);
    } else if (object instanceof Pipe pipe) {
      if (pipe.ends.isEmpty()) remove(id);
    } else remove(id);
    notifyAll();
    return 0;
  }

  /**
   * Close a named shared-memory or queue handle for this process.
   * @param pid address space
   * @param id open handle
   * @return zero or positive error
   */
  synchronized int namedClose(int pid, int id) {
    Resource object = objects.get(id);
    if (!named || object == null || object instanceof Pipe || !object.opened.remove(pid)) return 9;
    if (object instanceof Segment segment) {
      Mapping m = segment.mappings.remove(pid);
      if (m != null) m.heap().unmapShared(m.address(), segment.data);
      if (segment.removed && segment.mappings.isEmpty()) remove(id);
    }
    notifyAll();
    return 0;
  }

  /**
   * Check accounting before allocation.
   * @param bytes requested reservation
   * @return whether allocation fits
   */
  private boolean fits(int bytes) {
    return !closed && serial < (named ? 65536 : MAX_CREATED) && objects.size() < (named ? 64 : MAX_OBJECTS)
        && bytes <= (named ? 16 * 1024 * 1024 : MAX_BYTES) - reserved;
  }

  /**
   * Publish an object after validation.
   * @param object freshly allocated resource
   * @return positive handle disjoint from task IDs
   */
  private int add(Resource object) {
    int id = (named ? NAMED_BASE : 1000) + ++serial;
    objects.put(id, object);
    reserved += object.bytes;
    return id;
  }

  /**
   * Remove an object once and wake blocked callers.
   * @param id matching handle
   */
  private void remove(int id) {
    Resource object = objects.remove(id);
    if (object != null) {
      reserved -= object.bytes;
      if (object.nameKey != null) names.remove(object.nameKey, id);
    }
    notifyAll();
  }

  /**
   * Create a zero-filled shared-memory segment.
   * @param pid creating address space
   * @param bytes size
   * @return handle or negative error
   */
  synchronized int shmCreate(int pid, int bytes) {
    if (bytes < 1 || bytes > MAX_SEGMENT) return -22;
    return fits(bytes) ? add(new Segment(pid, bytes)) : -28;
  }

  /**
   * Map shared bytes into a particular process, independently of other virtual addresses.
   * @param pid attaching process
   * @param heap private process heap
   * @param id segment handle
   * @param high upper-region placement preference
   * @return local address, or zero on failure
   */
  synchronized int shmAttach(int pid, Heap heap, int id, boolean high) {
    if (!(objects.get(id) instanceof Segment segment) || segment.removed || !allowed(segment, pid)) return 0;
    Mapping existing = segment.mappings.get(pid);
    if (existing != null) return existing.address();
    int address = heap.mapShared(segment.data, high);
    if (address != 0) segment.mappings.put(pid, new Mapping(heap, address));
    return address;
  }

  /**
   * Detach one address space and release a removed segment after its last attachment.
   * @param pid detaching process
   * @param id segment handle
   * @return zero or positive error
   */
  synchronized int shmDetach(int pid, int id) {
    if (!(objects.get(id) instanceof Segment segment) || !allowed(segment, pid)) return 9;
    Mapping mapping = segment.mappings.remove(pid);
    if (mapping == null) return 22;
    mapping.heap().unmapShared(mapping.address(), segment.data);
    if (segment.removed && segment.mappings.isEmpty()) remove(id);
    return 0;
  }

  /**
   * Prevent further attaches; existing mappings remain usable.
   * @param pid requesting process
   * @param id segment handle
   * @return zero or positive error
   */
  synchronized int shmDestroy(int pid, int id) {
    if (named) return 22;
    if (!(objects.get(id) instanceof Segment segment) || segment.removed) return 9;
    if (pid != segment.owner) return 1;
    segment.removed = true;
    if (segment.mappings.isEmpty()) remove(id);
    return 0;
  }

  /**
   * Atomic compare-and-swap of one aligned big-endian word in shared storage.
   * @param pid attached process
   * @param id shared segment
   * @param offset byte offset
   * @param expected expected word
   * @param replacement replacement word
   * @return one on exchange, zero on mismatch, negative error
   */
  synchronized int shmCas(int pid, int id, int offset, int expected, int replacement) {
    if (!(objects.get(id) instanceof Segment segment)) return -9;
    if (!segment.mappings.containsKey(pid)) return -1;
    byte[] data = segment.data;
    if (offset < 0 || (offset & 3) != 0 || offset > data.length - 4) return -22;
    synchronized (data) {
      int old = 0;
      for (int i = 0; i < 4; i++) old = (old << 8) | (data[offset + i] & 255);
      if (old != expected) return 0;
      for (int i = 3; i >= 0; i--) {
        data[offset + i] = (byte) replacement;
        replacement >>>= 8;
      }
      return 1;
    }
  }

  /**
   * Create a bounded byte pipe with both ends open.
   * @param pid creating process
   * @param capacity byte capacity
   * @return handle or negative error
   */
  synchronized int pipeCreate(int pid, int capacity) {
    if (capacity < 1 || capacity > MAX_PIPE) return -22;
    return fits(capacity) ? add(new Pipe(pid, capacity)) : -28;
  }

  /**
   * Snapshot inherited pipe rights before the new worker can run.
   * @param parent spawning process
   * @param child new process ID
   */
  synchronized void inherit(int parent, int child) {
    for (Resource object : objects.values()) {
      if (object instanceof Pipe pipe) {
        int mask = pipe.ends.getOrDefault(parent, 0);
        if (mask != 0) pipe.ends.put(child, mask);
      } else if (named && object.opened.contains(parent)) object.opened.add(child);
    }
  }

  /**
   * Close selected ends in this process only.
   * @param pid process
   * @param id pipe handle
   * @param mask read, write or both
   * @return zero or positive error
   */
  synchronized int pipeClose(int pid, int id, int mask) {
    if (mask <= 0 || (mask & ~3) != 0) return 22;
    if (!(objects.get(id) instanceof Pipe pipe)) return 9;
    int rights = pipe.ends.getOrDefault(pid, 0);
    if ((rights & mask) != mask) return 9;
    int remaining = rights & ~mask;
    if (remaining == 0) pipe.ends.remove(pid); else pipe.ends.put(pid, remaining);
    if (pipe.ends.isEmpty()) {
      if (pipe.nameKey == null) remove(id);
      else { pipe.head = 0; pipe.size = 0; }
    }
    notifyAll();
    return 0;
  }

  /**
   * Create a queue with fixed count and message-size bounds.
   * @param pid creating process
   * @param count number of messages
   * @param length maximum message size
   * @return handle or negative error
   */
  synchronized int mqCreate(int pid, int count, int length) {
    if (count < 1 || count > MAX_MESSAGES || length < 1 || length > MAX_MESSAGE) return -22;
    return fits(count * length) ? add(new Queue(pid, count, length)) : -28;
  }

  /**
   * Delete a queue and wake senders/receivers; pending messages are discarded.
   * @param pid requesting process
   * @param id queue handle
   * @return zero or positive error
   */
  synchronized int mqDestroy(int pid, int id) {
    if (named) return 22;
    if (!(objects.get(id) instanceof Queue queue)) return 9;
    if (pid != queue.owner) return 1;
    remove(id);
    return 0;
  }

  /**
   * Bound blocking waits, releasing the monitor. Safe-point checks run outside it.
   * @return false on interruption
   */
  private boolean waitStep() {
    try { wait(50); return true; }
    catch (InterruptedException ex) { Thread.currentThread().interrupt(); return false; }
  }

  /**
   * Validate a full transfer buffer without retaining an alias into guest memory.
   * @param heap caller heap
   * @param address guest buffer
   * @param count bytes
   * @return true for a live span
   */
  private static boolean valid(Heap heap, int address, int count) {
    try { if (count != 0) heap.read(address, count); return true; }
    catch (IllegalArgumentException ex) { return false; }
  }

  /**
   * Transfer bytes through a pipe. Writes are all-or-nothing up to the capacity;
   * reads may return fewer bytes and return zero at EOF.
   * @param pid requesting address space
   * @param heap private heap
   * @param id pipe handle
   * @param address guest buffer
   * @param count byte count
   * @param flags zero or NOWAIT
   * @param writing true for write
   * @param check safe point and deadline
   * @return transferred byte count or negative error
   */
  int pipeTransfer(int pid, Heap heap, int id, int address, int count, int flags,
                   boolean writing, IntSupplier check) {
    if (count < 0 || count > MAX_PIPE || (flags & ~NOWAIT) != 0) return -22;
    Pipe pipe;
    int right = writing ? WRITE : READ;
    synchronized (this) {
      if (!(objects.get(id) instanceof Pipe p) || (p.ends.getOrDefault(pid, 0) & right) == 0) return -9;
      pipe = p;
      if (writing && count > p.data.length) return -90;
    }
    byte[] payload = null;
    if (!valid(heap, address, count)) return -14;
    if (writing && count > 0) {
      try { payload = heap.read(address, count); } catch (IllegalArgumentException ex) { return -14; }
    }
    while (true) {
      int rc = check.getAsInt();
      if (rc != 0) return -rc;
      synchronized (this) {
        if (objects.get(id) != pipe || (pipe.ends.getOrDefault(pid, 0) & right) == 0) return -9;
        if (count == 0) return 0;
        if (writing) {
          if (!pipe.has(READ)) return -32;
          if (pipe.data.length - pipe.size >= count) {
            for (int i = 0; i < count; i++) pipe.data[(pipe.head + pipe.size + i) % pipe.data.length] = payload[i];
            pipe.size += count;
            notifyAll();
            return count;
          }
        } else {
          if (pipe.size > 0) {
            int n = Math.min(count, pipe.size);
            byte[] result = new byte[n];
            for (int i = 0; i < n; i++) result[i] = pipe.data[(pipe.head + i) % pipe.data.length];
            try { heap.write(address, result); } catch (IllegalArgumentException ex) { return -14; }
            pipe.head = (pipe.head + n) % pipe.data.length;
            pipe.size -= n;
            notifyAll();
            return n;
          }
          if (!pipe.has(WRITE)) return 0;
        }
        if ((flags & NOWAIT) != 0) return -11;
        if (!waitStep()) return -4;
      }
    }
  }

  /**
   * Send or receive one complete binary message. An undersized receiver leaves the message queued.
   * @param pid requesting address space
   * @param heap caller heap
   * @param id queue handle
   * @param address guest buffer
   * @param count length or destination capacity
   * @param flags zero or NOWAIT
   * @param sending true for send
   * @param check safe point and deadline
   * @return transferred byte count or negative error
   */
  int mqTransfer(int pid, Heap heap, int id, int address, int count, int flags,
                 boolean sending, IntSupplier check) {
    if (count < 1 || count > MAX_MESSAGE || (flags & ~NOWAIT) != 0) return -22;
    Queue queue;
    synchronized (this) {
      if (!(objects.get(id) instanceof Queue q) || !allowed(q, pid)) return -9;
      queue = q;
      if (sending && count > q.length) return -90;
    }
    if (!valid(heap, address, count)) return -14;
    byte[] payload = null;
    if (sending) {
      try { payload = heap.read(address, count); } catch (IllegalArgumentException ex) { return -14; }
    }
    while (true) {
      int rc = check.getAsInt();
      if (rc != 0) return -rc;
      synchronized (this) {
        if (objects.get(id) != queue) return -43;
        if (!allowed(queue, pid)) return -9;
        if (sending && queue.messages.size() < queue.count) {
          queue.messages.addLast(payload);
          notifyAll();
          return count;
        }
        if (!sending && !queue.messages.isEmpty()) {
          byte[] message = queue.messages.peekFirst();
          if (message.length > count) return -90;
          try { heap.write(address, message); } catch (IllegalArgumentException ex) { return -14; }
          queue.messages.removeFirst();
          notifyAll();
          return message.length;
        }
        if ((flags & NOWAIT) != 0) return -11;
        if (!waitStep()) return -4;
      }
    }
  }

  /**
   * Cleanup after all member threads have terminated. Safe to repeat on failed startup.
   * @param pid exiting process
   */
  synchronized void closeProcess(int pid) {
    for (int id : new ArrayList<>(objects.keySet())) {
      Resource object = objects.get(id);
      object.opened.remove(pid);
      if (object instanceof Pipe pipe) {
        pipe.ends.remove(pid);
        if (pipe.ends.isEmpty()) {
          if (pipe.nameKey == null) remove(id);
          else { pipe.head = 0; pipe.size = 0; }
        }
      } else if (!named && object instanceof Queue queue && queue.owner == pid) remove(id);
      else if (object instanceof Segment segment) {
        if (!named && segment.owner == pid) segment.removed = true;
        Mapping mapping = segment.mappings.remove(pid);
        if (mapping != null) mapping.heap().unmapShared(mapping.address(), segment.data);
        if (segment.removed && segment.mappings.isEmpty()) remove(id);
      }
    }
    notifyAll();
  }

  /** Clear all remaining resources after job termination. */
  synchronized void close() {
    for (Resource object : objects.values()) if (object instanceof Segment segment)
      for (Mapping mapping : segment.mappings.values())
        mapping.heap().unmapShared(mapping.address(), segment.data);
    closed = true;
    objects.clear();
    names.clear();
    reserved = 0;
    notifyAll();
  }
}
