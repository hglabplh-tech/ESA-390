# ESA/390 — Private MVS interprocess communication (since 0.62.0)

[Named IPC between independent MVS jobs (0.63.0)](MVS-NAMED-IPC.md) · [Parallel MVS C API](MVS-PARALLEL.md) · [MVS guest](MVS/README.md) ·
[Documentation](DOCUMENTATION.md) · [Build and verification](BUILD.md)

## Scope and design

The guest C runtime now supports three IPC mechanisms for independent address
spaces created with `mvs_spawn`: directly mapped shared memory, byte-stream
pipes and binary FIFO message queues. These are emulator services, not host
operating-system IPC or IBM LE/SysV/POSIX ABI implementations. Separate MVS
jobs and separate root C invocations have independent IPC namespaces.
They cannot access each other's **private** objects. Version 0.63.0 additionally provides a separate station-wide named IPC registry, described in the linked named IPC guide. Threads in the same process share
its pipe endpoint rights and shared-memory mappings. IPC handles are positive
job-local integers starting at 1001, distinct from task/process handles. No
host pointers, file descriptors, file paths or OS IPC names are exposed.

Use [mvsipc.h](CMS/include/mvsipc.h) in C sources. The guest compiler recognizes
it as a virtual header; it supplies the constants directly. The header includes
[esa390.h](CMS/include/esa390.h), which supplies process functions. Use the
built-in MVS CC and CRUN commands, not a native host compiler.

### Return conventions

Create returns a positive handle or negative error. Pipe/queue transfers return
the number of bytes processed or negative error. Shared-memory attach returns
a local pointer or NULL, CAS returns 1 (successful exchange), 0 (comparison
failed) or negative error. Close, detach and destroy return 0 or a positive
error. API status is separate from the process exit status returned by waitpid.
These are explicit ESA390 conventions, not host errno semantics.

| Error magnitude | Meaning |
|---:|---|
| 1 | Operation not permitted (owner-only removal or CAS without mapping) |
| 4 | Interrupted/cancelled wait; a killed process terminates at the next safe point |
| 9 | Invalid handle, wrong object kind, or endpoint not owned by caller |
| 11 | Would block with MVS_IPC_NOWAIT |
| 14 | Invalid transfer buffer |
| 22 | Invalid count, flag, offset, or mode |
| 28 | Resource limit / capacity exhausted |
| 32 | Pipe has no readers (broken pipe) |
| 43 | Queue removed while a transfer was waiting |
| 90 | Record/write exceeds capacity or receive buffer is too small |
| 110 | Guest execution deadline exceeded |

IPC calls are MVS-only. A non-MVS call receives the appropriate invalid-argument
return value (22, -22 or NULL). Transfer flags are 0 (blocking) or
MVS_IPC_NOWAIT (1). Bounds: 32 live IPC objects, 256 lifetime object creations
and a 4 MiB reserved-storage budget per root C invocation. IDs are not reused.
Destroyed but still mapped segments count against these limits. All three
mechanisms work with binary data including embedded zero bytes.

## Shared memory

| Function | Contract |
|---|---|
| mvs_shm_create(bytes) | Zero-filled segment of 1..1,048,576 bytes; returns ID. |
| mvs_shm_attach(id) | Map the same backing bytes into caller's heap and return local address. Repeated attach in the same process returns its existing address until destruction. |
| mvs_shm_detach(id) | Unmap from the current address space. All its threads lose the mapping. |
| mvs_shm_destroy(id) | Creator-only: prevents new attachments, retains existing mapped data until final detach. |
| mvs_shm_cas(id,offset,expected,replacement) | Atomic compare-and-exchange of an aligned 4-byte big-endian word. Requires current attachment; offset is in bytes. |

The ordinary C pointer dereferences read and write the shared backing array
directly. The address may differ from one process to another. Spawned processes
do not inherit mappings or the parent's global pointers; pass the integer
segment handle, then attach independently. Attach follows the interpreter's
heap placement preference (below/above the 24-bit line). Local addresses must
never be sent as cross-process pointers. A mapping is not malloc storage:
use detach, not free or realloc. Do not retain or use pointers after detach,
including in another thread of that address space.

Scalar loads/stores and byte copies synchronize on the shared backing storage.
Compound expressions such as `p[0]++` are **not atomic** across processes.
Use CAS for single-word atomic read-modify-write, or coordinate more complex
data with a message/pipe protocol. The process-local pthread mutex and
semaphore registries are not interprocess locks.

```c
#include <mvsipc.h>
int worker(int id) {
    int *p = mvs_shm_attach(id);
    int old, rc=0;
    if (!p) return 8;
    while (!rc) {
        old = *p;
        rc = mvs_shm_cas(id,0,old,old+1);
        if (rc < 0) return 9;
    }
    return mvs_shm_detach(id);
}
```

[SHMEM.C](MVS/SHMEM.C) and [SHMEM.JCL](MVS/SHMEM.JCL) start two real parallel
workers, each atomically increments a shared word 100 times, and check that
the result is 200. Existing mappings remain usable after destroy.

## Pipes

| Function | Contract |
|---|---|
| mvs_pipe_create(capacity) | Create byte pipe of 1..65,536 bytes; creator initially owns read and write ends. |
| mvs_pipe_read(id,buffer,count,flags) | Return up to count available bytes; may return fewer bytes than requested. Zero is EOF after buffered bytes drain and all writers close. |
| mvs_pipe_write(id,buffer,count,flags) | Atomically enqueue all count bytes (count must not exceed capacity); block until enough space, or return -11 in NOWAIT. Returns -32 if no readers remain. |
| mvs_pipe_close(id,ends) | Close MVS_PIPE_READ (1), MVS_PIPE_WRITE (2) or MVS_PIPE_BOTH (3) for this process only. |

Spawn inherits the parent's currently open pipe endpoint rights **before**
the child starts. Closing an endpoint in one process does not close it in
another. Close unused ends in both parent and child to avoid preventing EOF.
For private pipes, no arbitrary open of another process's endpoints and no
separate file-descriptor namespace are provided. A pipe created after a process
has spawned is not inherited retroactively. Pipes created in children are
local to those children in the present spawn model. A zero-byte transfer
returns zero for a valid owned endpoint. Use a positive read count to detect
EOF. Reads and writes are independent of text encoding; messages are not
preserved as records in the byte stream.

```c
#include <mvsipc.h>
int writer(int pipe) {
    char text[3]="OK";
    if (mvs_pipe_close(pipe,MVS_PIPE_READ)) return 8;
    if (mvs_pipe_write(pipe,text,2,0)!=2) return 9;
    return mvs_pipe_close(pipe,MVS_PIPE_WRITE);
}
```

[PIPEIPC.C](MVS/PIPEIPC.C) / [PIPEIPC.JCL](MVS/PIPEIPC.JCL) create a four-byte
pipe and transmit five binary bytes through it, forcing the caller to handle
partial reads, backpressure and EOF. A process exit automatically closes its
inherited ends; the last close releases the pipe.

## Message queues

| Function | Contract |
|---|---|
| mvs_mq_create(count,max_message) | Create FIFO for 1..64 messages each 1..4096 bytes. |
| mvs_mq_send(id,buffer,length,flags) | Copy one complete binary message; block on full queue or return -11 in NOWAIT. |
| mvs_mq_receive(id,buffer,capacity,flags) | Receive exactly one oldest message; return its byte length. A too-small buffer returns -90 without consuming the record. |
| mvs_mq_destroy(id) | Creator-only deletion; discard pending records and wake blocked callers with -43. |

Private queue messages preserve record boundaries, but are not typed or prioritized.
The send operation copies its input bytes; receiving copies to the supplied
private guest buffer. There is no implicit terminator, EOF or auto-truncation
for message queues. Use an application-level termination message if desired.
The creator's exit deletes its queue. Other processes in the same job with
the supplied handle may send and receive.

```c
#include <mvsipc.h>
int producer(int queue) {
    char msg[4]="ABC";
    if (mvs_mq_send(queue,msg,3,0)!=3) return 8;
    return 0;
}
```

[MSGQUE.C](MVS/MSGQUE.C) / [MSGQUE.JCL](MVS/MSGQUE.JCL) validate FIFO ordering,
separate record lengths and embedded zero bytes with a one-message queue.

## Process control, blocking and cleanup

Wait loops release the IPC registry lock, poll cancellation and execution
deadlines at most every 50 ms, and reach the process controller's cooperative
safe points. Therefore suspended IPC waiters can acknowledge suspension
without freezing other processes. Resume continues the pending operation;
kill wakes blocked workers, terminates them and closes their resources.
A process exit removes its queue objects, marks its own shared segments
removed, detaches its mappings and closes inherited pipe ends, after its
member threads have stopped and before the process exit status is committed.
Existing external segment attachments remain valid until they detach.
Failed/cancelled startup also releases inherited pipe rights. Job termination
clears the entire namespace. No host files or OS IPC persist.

Suspension is not a transaction rollback. Transfers that have already
completed stay completed. The guest interpreter instruction budget and job
deadline remain applicable. See [process control](MVS-PARALLEL.md#process-management-0610).
Use independent buffers or synchronize buffer lifetime across threads; do not
free or detach a buffer concurrently with another thread using it.

## Compile, examples and tests

After booting the MVS guest MVSG, run PANELDEMO in CMS to install missing
sample JCL members (existing files are preserved):

```text
SUBMIT SHMEM JCL A TO MVSG
SUBMIT PIPEIPC JCL A TO MVSG
SUBMIT MSGQUE JCL A TO MVSG
```

Each example should finish with RC 0; D JOB followed by the returned job ID
reports the result. The sample sources are also included in the executable
JAR and can be uploaded for private TSO programming.

[extensions_test.clj](test/esa390/extensions_test.clj) adds regression coverage
for the three real guest JCL jobs and compiled C samples, concurrent shared
word updates, different mappings, removal lifetime, ring wrap, binary
transfers, nonblocking/full/empty conditions, short message buffers, EOF,
broken pipes, ownership, namespace isolation, bounds, automatic cleanup,
and suspend/resume/kill while blocked in all four IPC transfer paths.
