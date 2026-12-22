// See MVS-PARALLEL.md. Per-job Java workers and per-address-space guest mutexes.
package esa390.c;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/** Owns every real Java worker of one C invocation, including nested workers. */
final class GuestTasks implements AutoCloseable {
  /** Monotonic handle limit per job. */
  static final int MAX_CREATED = 64;
  /** Maximum outstanding handles. */
  static final int MAX_PENDING = 16;

  /** A future and its actual Java thread; completion is separate from task status. */
  static final class Task {
    /** POSIX thread (1), native task (2) or process (3). */
    final int kind;
    /** Creator's task ID. */
    final int owner;
    /** Result future. */
    final FutureTask<Integer> result;
    /** Real host worker. */
    final Thread thread;

    /**
     * Prepare a worker before publishing its handle.
     * @param id monotonic task handle
     * @param kind guest task kind
     * @param owner creator handle
     * @param body worker entry
     */
    Task(int id, int kind, int owner, IntFunction<Integer> body) {
      this.kind = kind;
      this.owner = owner;
      result = new FutureTask<>(() -> body.apply(id));
      thread = new Thread(result, "esa390-c-worker-" + id);
      thread.setDaemon(true);
    }
  }

  /** Outstanding task registry, guarded by this monitor. */
  private final Map<Integer, Task> tasks = new HashMap<>();
  /** External guest job cancellation predicate. */
  private final BooleanSupplier cancelled;
  /** Monotonic serial number. */
  private int serial;
  /** Set before the owning invocation releases its devices. */
  private volatile boolean closed;

  /**
   * Bind cancellation to the owning MVS job.
   * @param cancelled external job cancellation predicate
   */
  GuestTasks(BooleanSupplier cancelled) {
    this.cancelled = cancelled;
  }

  /**
   * Check cancellation from any guest worker.
   * @return true when the job or thread is being stopped
   */
  boolean cancelled() {
    return closed || cancelled.getAsBoolean() || Thread.currentThread().isInterrupted();
  }

  /**
   * Start real work immediately.
   * @param kind task kind
   * @param owner creating task
   * @param body callback entry receiving its assigned handle
   * @return monotonic handle or -1
   */
  synchronized int start(int kind, int owner, IntFunction<Integer> body) {
    if (cancelled() || serial >= MAX_CREATED || tasks.size() >= MAX_PENDING) return -1;
    int id = ++serial;
    Task task = new Task(id, kind, owner, body);
    tasks.put(id, task);
    try {
      task.thread.start();
      return id;
    } catch (RuntimeException | OutOfMemoryError ex) {
      tasks.remove(id);
      return -1;
    }
  }

  /**
   * Look up only the caller's own children.
   * @param handle requested task
   * @param owner creating task
   * @param kind requested kind, or zero for any
   * @return task or null
   */
  synchronized Task find(int handle, int owner, int kind) {
    Task t = tasks.get(handle);
    return t != null && t.owner == owner && (kind == 0 || t.kind == kind) ? t : null;
  }

  /**
   * Consume a completed handle once.
   * @param handle registered handle
   * @param task corresponding task
   */
  synchronized void consume(int handle, Task task) {
    tasks.remove(handle, task);
  }

  /**
   * Stop children whose creator is returning; the owning job may still be active.
   * @param owner returning task ID
   */
  void closeChildren(int owner) {
    List<Task> children;
    synchronized (this) {
      children = tasks.values().stream().filter(t -> t.owner == owner).toList();
    }
    stop(children);
    synchronized (this) {
      tasks.values().removeAll(children);
    }
  }

  /** Cancel/interrupt all outstanding workers and wait for actual thread termination. */
  @Override
  public void close() {
    List<Task> outstanding;
    synchronized (this) {
      closed = true;
      outstanding = new ArrayList<>(tasks.values());
    }
    stop(outstanding);
    synchronized (this) {
      tasks.clear();
    }
  }

  /**
   * Cancellation is not enough: join the actual worker before releasing devices.
   * @param outstanding tasks to interrupt and join
   */
  private static void stop(List<Task> outstanding) {
    for (Task task : outstanding) task.result.cancel(true);
    boolean interrupted = Thread.interrupted();
    for (Task task : outstanding) {
      task.thread.interrupt();
      while (task.thread.isAlive()) {
        try {
          task.thread.join();
        } catch (InterruptedException ex) {
          interrupted = true;
        }
      }
    }
    if (interrupted) Thread.currentThread().interrupt();
  }

  /** A lock namespace belongs to one guest address space, not to the whole VM. */
  static final class Mutexes {
    /** Bound mutex storage per guest address space. */
    private static final int LIMIT = 1024;
    /** State of one nonrecursive mutex. */
    private static final class Mutex {
      /** Real thread holding the mutex. */
      Thread owner;
      /** Number of blocked lock requests. */
      int waiters;
      /** Owner exited without unlock. */
      boolean poisoned;
      /** Create unlocked mutex. */
      Mutex() {}
    }

    /** Mutex objects indexed by aligned guest addresses. */
    private final Map<Integer, Mutex> objects = new HashMap<>();

    /** Create an empty address-space lock namespace. */
    Mutexes() {}

    /**
     * Initialize or destroy a mutex at an aligned guest fullword address.
     * @param heap guest address space
     * @param addr mutex address
     * @param init true to initialize, false to destroy
     * @return API status
     */
    synchronized int configure(Heap heap, int addr, boolean init) {
      if (addr <= 0 || (addr & 3) != 0) return 22;
      heap.read(addr, 4);
      Mutex m = objects.get(addr);
      if (m != null && (m.owner != null || m.waiters != 0)) return 16;
      if (init) {
        if (m != null) return 16;
        if (objects.size() >= LIMIT) return 11;
        heap.put(addr, 4, 0);
        objects.put(addr, new Mutex());
      } else {
        if (m == null && heap.get(addr, 4) != 0) return 22;
        objects.remove(addr);
        heap.put(addr, 4, -1);
      }
      return 0;
    }

    /**
     * Lock, trylock or unlock without blocking all guest memory operations.
     * @param heap guest memory
     * @param addr mutex address
     * @param operation lock, trylock or unlock
     * @param deadline execution deadline in nanoseconds
     * @param tasks job cancellation state
     * @return API status
     */
    synchronized int change(Heap heap, int addr, String operation, long deadline, GuestTasks tasks) {
      if (addr <= 0 || (addr & 3) != 0 || heap.get(addr, 4) != 0) return 22;
      Mutex m = objects.get(addr);
      if (m == null) {
        if (objects.size() >= LIMIT) return 11;
        m = new Mutex();
        objects.put(addr, m);
      }
      Thread current = Thread.currentThread();
      if (operation.equals("unlock")) {
        if (m.owner != current) return 1;
        m.owner = null;
        notifyAll();
        return 0;
      }
      if (m.owner == current) return 35;
      if (m.poisoned) return 130;
      if (operation.equals("trylock") && m.owner != null) return 16;
      m.waiters++;
      try {
        while (m.owner != null) {
          if (tasks.cancelled()) return 4;
          long left = deadline - System.nanoTime();
          if (left <= 0) return 110;
          try {
            wait(Math.max(1, Math.min(50, TimeUnit.NANOSECONDS.toMillis(left))));
          } catch (InterruptedException ex) {
            current.interrupt();
            return 4;
          }
        }
        if (tasks.cancelled()) return 4;
        if (m.poisoned) return 130;
        m.owner = current;
        return 0;
      } finally {
        m.waiters--;
      }
    }

    /** Never leave waiters blocked on a worker that exited with a held mutex. */
    synchronized void abandon() {
      Thread current = Thread.currentThread();
      for (Mutex m : objects.values()) {
        if (m.owner == current) {
          m.owner = null;
          m.poisoned = true;
        }
      }
      notifyAll();
    }
  }
}
