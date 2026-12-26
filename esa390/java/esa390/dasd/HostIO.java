// See IO-SYSLOG.md in the project root.
package esa390.dasd;

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A FIFO lane per mounted device, plus a shared metadata lane. Every external
 * request gets a fresh virtual thread on Java 21+, or a short-lived daemon on
 * Java 17-20. No physical action may call back into CP, Swing or a device lock.
 */
public final class HostIO implements Closeable {
    /** Completed and failed request counters. */
    private static final AtomicLong done = new AtomicLong(), errors = new AtomicLong();
    /** Sequence counter for request identifiers. */
    private static final AtomicLong issued = new AtomicLong();
    /** Marks the current thread as an I/O worker. */
    private static final ThreadLocal<Boolean> inside = new ThreadLocal<>();
    /** Fair limit on outstanding requests. */
    private static final Semaphore slots = new Semaphore(512, true);
    /** Shared queue for metadata operations. */
    private static final Lane metadata = new Lane();
    /** FIFO queue for this device. */
    private final Lane lane = new Lane();
    /** Virtual thread factory when supported by the runtime. */
    private static final ThreadFactory factory = virtualFactory();

    /**
     * Use the public Java 21 builder interface while keeping the Java 17 ABI.
     * @return virtual thread factory, or null on older runtimes
     */
    private static ThreadFactory virtualFactory() {
        try {
            Object builder = Thread.class.getMethod("ofVirtual").invoke(null);
            return (ThreadFactory) Class.forName("java.lang.Thread$Builder")
                    .getMethod("factory").invoke(builder);
        } catch (ReflectiveOperationException | SecurityException unavailable) {
            return null;
        }
    }

    /** Link completions, not blocking threads. An unsuccessful job still advances its lane. */
    private static final class Lane {
        /** Create an instance with no per-instance configuration. */
        private Lane() {}
        /** Completion signal of the last queued job. */
        private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);
        /**
         * Chain a request after the last operation on this lane.
         * @param job request to run after the current tail
         */
        synchronized void enqueue(Job<?> job) {
            CompletableFuture<Void> previous = tail;
            tail = new CompletableFuture<>();
            CompletableFuture<Void> next = tail;
            previous.thenRun(() -> job.start(next));
        }
    }

    /**
     * Cancelling a queued operation consumes its turn without interrupting an active channel.
     * @param <T> result type of the operation
     */
    private static final class Job<T> extends FutureTask<T> {
        /** Monotonic identifier assigned at submission. */
        final long id = issued.incrementAndGet();
        /**
         * Wrap an operation with completion and failure accounting.
         * @param action operation to execute
         */
        Job(Callable<T> action) {
            super(() -> {
                try { return action.call(); }
                catch (Exception ex) { errors.incrementAndGet(); throw ex; }
                finally { done.incrementAndGet(); }
            });
        }
        /**
         * Cancel a pending operation without interrupting an active channel.
         * @param interrupt ignored to preserve the shared device channel
         * @return true if this call cancelled the task
         */
        @Override public boolean cancel(boolean interrupt) { return super.cancel(false); }
        /**
         * Starts exactly one request thread and releases the successor on every exit path.
         * @param next completion signal for the successor
         */
        void start(CompletableFuture<Void> next) {
            Runnable body = () -> {
                inside.set(true);
                try { run(); }
                finally {
                    inside.remove();
                    if (next != null) { slots.release(); next.complete(null); }
                }
            };
            try {
                Thread thread = factory == null ? new Thread(body) : factory.newThread(body);
                thread.setName("ESA390-IO-" + id);
                if (factory == null) thread.setDaemon(true);
                thread.start();
            } catch (Throwable ex) {
                errors.incrementAndGet();
                setException(ex);
                if (next != null) { slots.release(); next.complete(null); }
            }
        }
    }

    /**
     * Nested physical work belongs to the active operation and must not await its own FIFO.
     * @param <T> result type of the operation
     * @param lane serialization queue for the operation
     * @param action operation to execute
     * @return future representing the queued request
     */
    private static <T> Future<T> submit(Lane lane, Callable<T> action) {
        Job<T> job = new Job<>(action);
        if (Boolean.TRUE.equals(inside.get())) job.start(null);
        else { slots.acquireUninterruptibly(); lane.enqueue(job); }
        return job;
    }

    /**
     * The default lane serializes metadata, spool snapshots and other compound host operations.
     * @param <T> result type of the operation
     * @param action operation to execute
     * @return future representing the queued request
     */
    public static <T> Future<T> submit(Callable<T> action) { return submit(metadata, action); }

    /**
     * Retain borrowed buffers until completion even if the submitting guest is interrupted.
     * @param <T> result type of the operation
     * @param action operation to execute
     * @return result of the metadata operation
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static <T> T call(Callable<T> action) throws IOException { return await(submit(action)); }

    /**
     * Schedules a physical request on this handle and waits for completion.
     * @param <T> result type of the operation
     * @param action operation to execute
     * @return result of the serialized device operation
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private <T> T device(Callable<T> action) throws IOException { return await(submit(lane, action)); }

    /**
     * Restores interrupt status after safely returning ownership of the buffer.
     * @param <T> result type of the operation
     * @param f submitted request
     * @return completed request result
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    private static <T> T await(Future<T> f) throws IOException {
        boolean interrupted = false;
        try {
            for (;;) {
                try { return f.get(); }
                catch (InterruptedException e) { interrupted = true; }
                catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof IOException x) throw x;
                    if (cause instanceof RuntimeException x) throw x;
                    if (cause instanceof Error x) throw x;
                    throw new IOException(cause);
                }
            }
        } finally { if (interrupted) Thread.currentThread().interrupt(); }
    }

    /**
     * Counts completed physical requests, including failures.
     * @return number of finished requests
     */
    public static long completed() { return done.get(); }
    /**
     * Counts exceptions reported by physical requests.
     * @return number of failed requests
     */
    public static long failures() { return errors.get(); }
    /**
     * Counts admitted outer operations, including the ones currently running.
     * @return number of occupied request slots
     */
    public static int pending() { return 512 - slots.availablePermits(); }
    /**
     * Reports whether this runtime supplies virtual-thread support.
     * @return true when the runtime provides a virtual thread factory
     */
    public static boolean virtualThreads() { return factory != null; }

    /** Backing file handle. */
    private final FileChannel file;
    /** Path used for change notifications. */
    private final Path path;
    /** Whether writes need to be flushed. */
    private boolean dirty;
    /** Change counters indexed by watched root. */
    private static final ConcurrentMap<Path,AtomicLong> roots = new ConcurrentHashMap<>();
    /**
     * Register a dirty-close counter only while CP owns the state directory lock.
     * @param root directory whose changes are counted
     * @param counter change counter for the watched root
     */
    public static void watch(Path root, AtomicLong counter) {
        Path key = root.toAbsolutePath().normalize();
        if (counter == null) roots.remove(key); else roots.put(key, counter);
    }
    /**
     * Associate an open channel with its watched path.
     * @param file backing I/O channel
     * @param path path of the backing file
     */
    private HostIO(FileChannel file, Path path) {
        this.file = file;
        this.path = path.toAbsolutePath().normalize();
    }
    /**
     * Opens a device on the metadata lane with explicit file access modes.
     * @param path path of the backing file
     * @param opts file open options
     * @return open channel with a dedicated queue
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static HostIO open(Path path, OpenOption... opts) throws IOException {
        return open(path, Set.of(opts));
    }
    /**
     * Creates the underlying channel before publishing the device handle.
     * @param path path of the backing file
     * @param opts file open options
     * @return open channel with a dedicated queue
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public static HostIO open(Path path, Set<? extends OpenOption> opts) throws IOException {
        return call(() -> new HostIO(FileChannel.open(path,opts), path));
    }
    /**
     * Reads the local handle state without physical I/O.
     * @return true while the backing channel remains open
     */
    public boolean isOpen() { return file.isOpen(); }
    /**
     * Reads the file length in device order.
     * @return current file length in bytes
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public long size() throws IOException { return device(file::size); }
    /**
     * Reads at the absolute position and advances the caller buffer.
     * @param b buffer at the transfer position
     * @param pos absolute byte position
     * @return bytes transferred, or -1 at end of file
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public int read(ByteBuffer b, long pos) throws IOException { return device(() -> file.read(b,pos)); }
    /**
     * Writes from the borrowed buffer at the absolute device position.
     * @param b buffer at the transfer position
     * @param pos absolute byte position
     * @return bytes written
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public int write(ByteBuffer b, long pos) throws IOException { return device(() -> { int n=file.write(b,pos); dirty |= n>0; return n; }); }
    /**
     * Requests an exclusive lock covering the whole image.
     * @return acquired lock, or null if another process holds it
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public FileLock tryLock() throws IOException { return tryLock(0,Long.MAX_VALUE,false); }
    /**
     * Attempts a range lock on the device lane without blocking on other owners.
     * @param pos absolute byte position
     * @param size length of the range in bytes
     * @param shared true to request a shared lock
     * @return acquired lock, or null if another process holds it
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public FileLock tryLock(long pos,long size,boolean shared) throws IOException {
        return device(() -> file.tryLock(pos,size,shared));
    }
    /**
     * Flushes prior writes and optionally filesystem metadata.
     * @param metadata true to flush file metadata as well as data
     * @throws IOException if the backing operation fails or the stored data is invalid
     */
    public void force(boolean metadata) throws IOException { device(() -> { file.force(metadata); return null; }); }
    /** Closes the image after earlier requests on this lane. */
    @Override public void close() throws IOException { device(() -> {
        if (!file.isOpen()) return null;
        try { if (dirty) file.force(true); }
        finally { file.close(); }
        if (dirty) roots.forEach((root,tick) -> { if (path.startsWith(root)) tick.incrementAndGet(); });
        return null;
    }); }
}
