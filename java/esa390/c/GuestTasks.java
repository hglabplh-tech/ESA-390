// See MVS-PARALLEL.md. Per-job Java workers and per-address-space guest mutexes.
package esa390.c;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/** Owns every real Java worker of one C invocation, including nested workers. */
final class GuestTasks implements AutoCloseable {
  /** Monotonic handle limit per job. */
  static final int MAX_CREATED = 64;
  /** Maximum outstanding handles. */
  static final int MAX_PENDING = 16;

  /** Guest process controller shared by all interpreters of one address space. */
  static final class ProcessControl {
    /** All entered workers; guarded by this monitor. */
    private final Set<Thread> active = new HashSet<>();
    /** Workers acknowledged at a safe point. */
    private final Set<Thread> parked = new HashSet<>();
    /** Fast-path suspension and termination flags. */
    private volatile boolean suspended, killed;
    /** Completion is committed only after descendant cleanup. */
    private boolean finished;
    /** Abnormal guest exception, distinct from an ordinary exit code. */
    private boolean failed;
    /** Final guest status. */
    private int status;
    /** Create a running process. */
    ProcessControl() {}
    /** Register a worker before guest instructions. */
    synchronized void enter() { active.add(Thread.currentThread()); }
    /** Remove a worker after its cleanup. */
    synchronized void leave() {
      active.remove(Thread.currentThread());
      parked.remove(Thread.currentThread());
      notifyAll();
    }
    /**
     * Acknowledge suspension without holding guest synchronization locks.
     * @param tasks job cancellation state
     * @return nanoseconds parked, excluded from this interpreter's deadline
     */
    long checkpoint(GuestTasks tasks) {
      if (!suspended && !killed) return 0;
      synchronized (this) {
        long start = System.nanoTime();
        Thread thread = Thread.currentThread();
        try {
          while (suspended && !killed && !tasks.cancelled()) {
            parked.add(thread);
            try { wait(50); } catch (InterruptedException ex) { thread.interrupt(); break; }
          }
        } finally { parked.remove(thread); }
        if (killed) throw new Killed();
        return System.nanoTime() - start;
      }
    }
    /**
     * Request suspension, resumption or termination.
     * @param operation command
     * @return zero on acceptance, ESRCH for a terminal process
     */
    synchronized int command(String operation) {
      if (finished || killed) return 3;
      switch (operation) {
        case "mvs_suspend" -> suspended = true;
        case "mvs_resume" -> suspended = false;
        case "mvs_kill" -> {
          killed = true;
          suspended = false;
          for (Thread thread : active) thread.interrupt();
        }
        default -> { return 22; }
      }
      notifyAll();
      return 0;
    }
    /**
     * Snapshot state and final status; 7 means termination is still in progress.
     * @return state and exit code
     */
    synchronized int[] snapshot() {
      int state = finished ? (killed ? 5 : failed ? 6 : 4) : killed ? 7 :
          suspended ? (!active.isEmpty() && parked.containsAll(active) ? 3 : 2) : 1;
      return new int[] {state, finished ? status : 0};
    }
    /**
     * Commit exit after all workers are cleaned up.
     * @param code ordinary result
     * @return final status, including killed status 137
     */
    synchronized int finish(int code) {
      finished = true;
      status = killed ? 137 : code;
      notifyAll();
      return status;
    }
    /**
     * Commit abnormal exit after worker cleanup.
     * @return abnormal or killed status
     */
    synchronized int fail() { failed = true; return finish(8); }
    /**
     * Check whether termination was requested.
     * @return true on guest kill
     */
    boolean killed() { return killed; }
  }

  /** Internal cooperative process termination, never a host process signal. */
  static final class Killed extends RuntimeException {
    /** Serialization identifier. */
    private static final long serialVersionUID = 1L;
    /** Create termination marker. */
    Killed() { super("Guest process killed"); }
  }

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
    /** Process controller for a process handle, otherwise null. */
    final ProcessControl control;

    /**
     * Prepare a worker before publishing its handle.
     * @param id monotonic task handle
     * @param kind guest task kind
     * @param owner creator handle
     * @param control process controller or null
     * @param body worker entry
     * @param cleanup fallback process exit cleanup
     */
    Task(int id, int kind, int owner, ProcessControl control, IntFunction<Integer> body, Runnable cleanup) {
      this.kind = kind;
      this.owner = owner;
      this.control = control;
      result = new FutureTask<>(() -> body.apply(id));
      thread = new Thread(() -> {
        try { result.run(); } finally { cleanup.run(); }
      }, "esa390-c-worker-" + id);
      thread.setDaemon(true);
    }
  }

  /** Outstanding task registry, guarded by this monitor. */
  private final Map<Integer, Task> tasks = new HashMap<>();
  /** Guest IPC namespace scoped to this job and all its processes. */
  final GuestIpc ipc = new GuestIpc();
  /** Optional station registry, never a global static field. */
  final GuestIpc named;
  /** Unique group of address-space identities within this IPL. */
  final int namedBase;
  /** External guest job cancellation predicate. */
  private final BooleanSupplier cancelled;
  /** Monotonic serial number. */
  private int serial;
  /** Set before the owning invocation releases its devices. */
  private volatile boolean closed;

  /**
   * Bind cancellation to the owning MVS job.
   * @param cancelled external job cancellation predicate
   * @param namespace admitted station namespace or null
   */
  GuestTasks(BooleanSupplier cancelled, NamedIpc namespace) {
    this.cancelled = cancelled;
    namedBase = namespace == null ? 0 : namespace.newGroup();
    named = namedBase == 0 ? null : namespace.registry;
  }

  /**
   * Resolve a private or named IPC handle without mixing namespaces.
   * @param handle guest handle
   * @return registry or null if named IPC is unavailable
   */
  GuestIpc ipcFor(int handle) { return handle >= GuestIpc.NAMED_BASE ? named : ipc; }

  /**
   * Translate a local process ID into the named namespace when appropriate.
   * @param handle guest handle
   * @param pid local process ID
   * @return registry-specific process ID
   */
  int ipcPid(int handle, int pid) { return handle >= GuestIpc.NAMED_BASE ? namedBase + pid : pid; }

  /**
   * Release local and named resources after a spawned process ends.
   * @param pid local process ID
   */
  void closeProcess(int pid) {
    ipc.closeProcess(pid);
    if (named != null) named.closeProcess(namedBase + pid);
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
   * @param control process controller or null
   * @param body callback entry receiving its assigned handle
   * @return monotonic handle or -1
   */
  synchronized int start(int kind, int owner, ProcessControl control, IntFunction<Integer> body) {
    if (cancelled() || serial >= MAX_CREATED || tasks.size() >= MAX_PENDING) return -1;
    int id = ++serial;
    Task task = new Task(id, kind, owner, control, body, () -> { if (kind == 3) closeProcess(id); });
    tasks.put(id, task);
    try {
      if (kind == 3) {
        ipc.inherit(0, id); // spawned address spaces originate in root
        if (named != null) named.inherit(namedBase, namedBase + id);
      }
      task.thread.start();
      return id;
    } catch (RuntimeException | OutOfMemoryError ex) {
      if (kind == 3) closeProcess(id);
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
  void consume(int handle, Task task) {
    // FutureTask publishes its result before the thread runs its finally block.
    // Cleanup can acquire this registry, so join outside the monitor.
    awaitExit(task);
    synchronized (this) {
      tasks.remove(handle, task);
    }
  }

  /**
   * Wait for final cleanup without losing a cancellation signal on the caller.
   * @param task a completed or cancelled child
   */
  private static void awaitExit(Task task) {
    boolean interrupted = false;
    while (task.thread.isAlive()) {
      try {
        task.thread.join();
      } catch (InterruptedException ex) {
        interrupted = true;
      }
    }
    if (interrupted) Thread.currentThread().interrupt();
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
    ipc.close();
    if (named != null) named.closeProcess(namedBase);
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
    for (Task task : outstanding) task.thread.interrupt();
    for (Task task : outstanding) awaitExit(task);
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
      if (semaphores.containsKey(addr) || conditions.containsKey(addr)) return 16;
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
     * Lock, trylock or unlock. Call the safe-point check outside this monitor.
     * @param heap guest memory
     * @param addr mutex address
     * @param operation lock, trylock or unlock
     * @param check safe point and deadline check
     * @return API status
     */
    int change(Heap heap, int addr, String operation, IntSupplier check) {
      Mutex m;
      Thread current = Thread.currentThread();
      synchronized (this) {
        if (addr <= 0 || (addr & 3) != 0 || heap.get(addr, 4) != 0) return 22;
        if (semaphores.containsKey(addr) || conditions.containsKey(addr)) return 16;
        m = objects.get(addr);
        if (m == null) {
          if (objects.size() >= LIMIT) return 11;
          m = new Mutex();
          objects.put(addr, m);
        }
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
      }
      try {
        while (true) {
          int rc = check.getAsInt();
          if (rc != 0) return rc;
          synchronized (this) {
            if (m.poisoned) return 130;
            if (m.owner == null) { m.owner = current; return 0; }
            if (operation.equals("trylock")) return 16;
            if (!waitStep()) return 4;
          }
        }
      } finally { synchronized (this) { m.waiters--; } }
    }

    /** Semaphore state, local to an address space. */
    private static final class Semaphore {
      /** Available permits and outstanding wait calls. */
      int value, waiters;
      /**
       * Create counting semaphore.
       * @param value initial count
       */
      Semaphore(int value) { this.value = value; }
    }

    /** Condition queue; one token per waiter prevents lost signals. */
    private static final class Condition {
      /** Registered waiters in arrival order. */
      final List<Waiter> waiters = new ArrayList<>();
      /** Create empty condition queue. */
      Condition() {}
    }

    /** Condition wait token. */
    private static final class Waiter {
      /** Set once by a signal or broadcast. */
      boolean signalled;
      /** Create unsignalled token. */
      Waiter() {}
    }

    /** Semaphore registry. */
    private final Map<Integer, Semaphore> semaphores = new HashMap<>();
    /** Condition registry. */
    private final Map<Integer, Condition> conditions = new HashMap<>();

    /**
     * Wait for at most 50 ms, releasing the registry monitor.
     * @return false when interrupted
     */
    private boolean waitStep() {
      try { wait(50); return true; }
      catch (InterruptedException ex) { Thread.currentThread().interrupt(); return false; }
    }

    /**
     * Semaphore operations on a checked aligned fullword.
     * @param heap guest heap
     * @param addr semaphore address
     * @param op function name
     * @param arg output pointer for getvalue, sharing mode for init
     * @param value initial permit count
     * @param check interruption, deadline and safe point
     * @return API status
     */
    int semaphore(Heap heap, int addr, String op, int arg, int value, IntSupplier check) {
      Semaphore sem;
      synchronized (this) {
        if (addr <= 0 || (addr & 3) != 0) return 22;
        heap.read(addr, 4);
        sem = semaphores.get(addr);
        if (op.equals("sem_init")) {
          if (arg != 0 || value < 0) return 22;
          if (sem != null || objects.containsKey(addr) || conditions.containsKey(addr)) return 16;
          if (semaphores.size() >= LIMIT) return 11;
          heap.put(addr, 4, 0);
          semaphores.put(addr, new Semaphore(value));
          return 0;
        }
        if (sem == null) return 22;
        switch (op) {
          case "sem_destroy":
            if (sem.waiters != 0) return 16;
            semaphores.remove(addr); heap.put(addr, 4, -1); return 0;
          case "sem_getvalue":
            if (arg <= 0 || (arg & 3) != 0 || arg == addr) return 22;
            heap.put(arg, 4, sem.value); return 0;
          case "sem_post":
            if (sem.value == Integer.MAX_VALUE) return 75;
            sem.value++; notifyAll(); return 0;
          case "sem_trywait":
            if (sem.value == 0) return 11;
            sem.value--; return 0;
          default:
            sem.waiters++;
        }
      }
      try {
        while (true) {
          int rc = check.getAsInt();
          if (rc != 0) return rc;
          synchronized (this) {
            if (sem.value > 0) { sem.value--; return 0; }
            if (!waitStep()) return 4;
          }
        }
      } finally { synchronized (this) { sem.waiters--; } }
    }

    /**
     * Condition variable operations; release and queue atomically, reacquire before return.
     * @param heap guest heap
     * @param addr condition address
     * @param op function name
     * @param arg mutex address or init attributes
     * @param check safe point and deadline
     * @return API status
     */
    int condition(Heap heap, int addr, String op, int arg, IntSupplier check) {
      Condition c;
      Mutex m;
      Waiter waiter = new Waiter();
      Thread current = Thread.currentThread();
      synchronized (this) {
        if (addr <= 0 || (addr & 3) != 0) return 22;
        if (!op.equals("pthread_cond_init") && heap.get(addr, 4) != 0) return 22;
        heap.read(addr, 4);
        if (objects.containsKey(addr) || semaphores.containsKey(addr)) return 16;
        c = conditions.get(addr);
        if (op.equals("pthread_cond_init")) {
          if (arg != 0) return 22;
          if (c != null) return 16;
          if (conditions.size() >= LIMIT) return 11;
          heap.put(addr, 4, 0); conditions.put(addr, new Condition()); return 0;
        }
        if (op.equals("pthread_cond_destroy")) {
          if (c != null && !c.waiters.isEmpty()) return 16;
          conditions.remove(addr); heap.put(addr, 4, -1); return 0;
        }
        if (c == null) {
          if (conditions.size() >= LIMIT) return 11;
          c = new Condition(); conditions.put(addr, c);
        }
        if (!op.equals("pthread_cond_wait")) {
          for (Waiter w : c.waiters) {
            if (!w.signalled) {
              w.signalled = true;
              if (op.equals("pthread_cond_signal")) break;
            }
          }
          notifyAll(); return 0;
        }
        m = objects.get(arg);
        if (m == null || m.owner != current) return 1;
        c.waiters.add(waiter);
        m.waiters++;
        m.owner = null;
        notifyAll();
      }
      try {
        // Keep the token registered until the mutex is reacquired.
        while (true) {
          int rc = check.getAsInt();
          if (rc != 0) return rc;
          synchronized (this) {
            if (m.poisoned) return 130;
            if (waiter.signalled && m.owner == null) { m.owner = current; return 0; }
            if (!waitStep()) return 4;
          }
        }
      } finally {
        synchronized (this) { c.waiters.remove(waiter); m.waiters--; }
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
