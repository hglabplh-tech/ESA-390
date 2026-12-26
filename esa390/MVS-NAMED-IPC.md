# ESA/390 0.65.0 — Named IPC between independent MVS jobs and TSO sessions

[Private MVS IPC](MVS-IPC.md) · [Parallel MVS C API](MVS-PARALLEL.md) ·
[MVS guest](MVS/README.md) · [Documentation](DOCUMENTATION.md) ·
[Release 0.63.0](RELEASE-0.63.0.md)

## Architecture and scope

The named namespace belongs to one active MVS guest IPL. Independent batch
jobs and authenticated foreground TSO C programs submitted to that guest use independent C heaps and root address-space
identities internally; they can locate the same shared object by its logical
name. mvs_getpid retains its original invocation-local process ID contract;
use the CP job ID to identify a submitted job.
The original unnamed 0.62 APIs remain private to the root C invocation and
its spawned processes. Separate MVS guests, new IPLs and separate CP instances
do not share named objects. The implementation uses bounded Java memory,
not host operating-system IPC, file paths or an IBM LE ABI.

A named object is volatile but survives the exit of the creating job until
explicit unlink or guest shutdown. Job exit, cancellation and process kill
release that process's mappings, handles and pipe ends. Shutdown invalidates
the entire generation and notifies waiters.

This is a trusted teaching guest: every admitted batch job and authenticated TSO C program in the same IPL
can open or unlink a published name. Names are not secrets, passwords or
per-user access control. Explicit open is required; passing a raw numeric
handle to another independent address space does not grant access.
Threads within a process share its rights; spawned processes inherit the
current rights, but must attach shared memory separately.

The named APIs are available in **disk-free MVS batch CRUN steps** (in-stream
DD, SYSOUT and DUMMY are permitted). SYSRES dataset DDs remain serialized
and a CRUN step with a disk-backed DD returns error 38 from the named APIs.
Split a workload into disk input/preparation, disk-free communicating CRUN
and disk postprocessing steps. The CC step may read a disk dataset.
**Since 0.65.0, authenticated TSO CC/CRUN programs have the same namespace,
including TSO-to-TSO and TSO-to-batch communication.** TSO reads the load
member under a short volume lock, releases the lock for execution, and
mounts private data sets for individual stream operations. Thus an IPC wait
does not retain the CP monitor or a DASD volume lock. Dataset/DD accesses
remain private to each TSO account. An IPL reset, TSO logoff or profile
revocation cancels the affected running C invocation; normal TSO CRUN exit
releases its handles. TSO ASM (including optional VSAM handle) uses its
original locked execution and does not expose named IPC. CMS, DOS/VSE and
standalone C execution without a station namespace do not expose it. The CP pool has four worker threads and
the existing 16-outstanding-job limit; leave a free worker for a job needed
to unblock another job.

## C API

Include [mvsipc.h](CMS/include/mvsipc.h). All names are 1–32 ASCII characters,
starting with an alphabetic letter, followed by letters, digits, dot,
underscore or hyphen. Names are case-insensitive, and the same spelling
can identify a segment, pipe and queue independently. Create is exclusive;
open never creates or resizes an object. Open is idempotent for a process;
there is no per-call reference count. Pipe open adds the requested ends
to the process mask.

| Function | Contract |
|---|---|
| mvs_shm_named_create(name,bytes) | Publish zero-filled 1..1,048,576 bytes; open for caller. |
| mvs_shm_named_open(name) | Open existing segment without mapping it. |
| mvs_shm_unlink(name) | Remove name, prevent new mappings; retain existing mappings until detached/closed. |
| mvs_pipe_named_create(name,capacity,ends) | Publish pipe of 1..65,536 bytes; open designated ends. |
| mvs_pipe_named_open(name,ends) | Open designated ends on existing pipe. |
| mvs_pipe_unlink(name) | Remove name; retain existing endpoints until final close. |
| mvs_mq_named_create(name,count,max_message) | Publish FIFO of 1..64 records, 1..4096 bytes each; open for caller. |
| mvs_mq_named_open(name) | Open existing FIFO. |
| mvs_mq_unlink(name) | Immediately discard messages and wake blocked callers with -43. |
| mvs_named_close(handle) | Close a segment or queue for current process; also detach a segment mapping. |

Use the same transfer/attach/CAS functions as the [private IPC guide](MVS-IPC.md):
mvs_shm_attach, mvs_shm_detach, mvs_shm_cas, mvs_pipe_read, mvs_pipe_write,
mvs_pipe_close, mvs_mq_send, mvs_mq_receive. Use unlink by name rather than
mvs_shm_destroy / mvs_mq_destroy for named handles (destroy returns 22).
Named IDs start at 100001 and are never reused in a generation. Recreating
an unlinked name gets a distinct handle and storage, even if an old segment
mapping or pipe end remains alive. The same guest permits at most 64 live
named objects, 16 MiB reserved storage and 65,536 lifetime named creations.
Objects still retained after unlink count against the limits.

Create/open return a positive handle or negative error. Unlink/close/detach
return zero or positive error. Transfers return byte count or negative error.
Attach returns a local pointer or NULL; CAS returns 1 (exchanged), 0
(comparison failed) or negative error. Existing IPC status values still apply.

| Error magnitude | Additional named IPC meaning |
|---:|---|
| 2 | Name not found |
| 9 | Invalid handle, closed handle/endpoint, or not opened by caller |
| 14 | Invalid string pointer or I/O buffer |
| 17 | Name already exists for this object type |
| 22 | Invalid name, arguments, or destroy used on named object |
| 28 | Storage/object/creation budget exhausted |
| 38 | Station namespace unavailable to this invocation |
| 43 | Queue removed while waiting or active namespace closed |

## Shared memory

Use a name agreed between jobs; the pointer returned by attach is local
to each C address space. Use CAS or a message protocol for synchronization;
do not pass raw pointers between jobs.

Publisher:
```c
#include <mvsipc.h>
int main(void) {
    int sh=mvs_shm_named_create("APP.PAGE",4);
    int *p;
    if(sh<0)return 8;
    p=mvs_shm_attach(sh);
    if(!p)return 9;
    *p=42;
    return mvs_named_close(sh);
}
```

Later independent job (after publisher completes):
```c
#include <mvsipc.h>
int main(void) {
    int sh=mvs_shm_named_open("app.page");
    int *p;
    if(sh<0)return 8;
    p=mvs_shm_attach(sh);
    if(!p||mvs_shm_cas(sh,0,42,84)!=1)return 9;
    if(mvs_shm_unlink("APP.PAGE"))return 10;
    return mvs_named_close(sh);
}
```

## Named pipes

Open does not wait for a peer. MVS_PIPE_READ=1, MVS_PIPE_WRITE=2,
MVS_PIPE_BOTH=3. Writes are atomic up to capacity; reads may be partial.
If no writer is currently open and buffered data is exhausted, a positive
read request returns EOF (0), even if some writer might open later. Writes
with no readers return -32. Keep a writer open or synchronize readiness
with a separate queue. The final close discards unread buffered bytes,
but the name remains until unlink. A later open starts an empty pipe.
MVS_IPC_NOWAIT=1 returns -11 instead of waiting for data/space.

```c
int fd=mvs_pipe_named_open("APP.DATA",MVS_PIPE_WRITE);
if(fd<0)return 8;
if(mvs_pipe_write(fd,"OK",2,0)!=2)return 9;
return mvs_pipe_close(fd,MVS_PIPE_WRITE);
```

## Named message queues

Messages are binary FIFO records, not strings. Unlink discards all pending
records; otherwise they survive the creator's exit and closing its handle.
A short receive buffer returns -90 without consuming the record. An empty
queue blocks (or returns -11 in NOWAIT); there is no EOF.

```c
int q=mvs_mq_named_open("APP.ACK");
int value=123;
if(q<0)return 8;
if(mvs_mq_send(q,&value,4,0)!=4)return 9;
return mvs_named_close(q);
```

## Run the complete two-job example

The two C programs and their self-contained JCL members exercise all three
mechanisms. The server publishes the names and waits for an ACK message.
The client opens them, atomically changes shared bytes, sends a binary pipe
record (including zero), and sends the ACK. The server checks the data and
EOF, then unlinks all objects. The client polls for publication, so it can
be submitted before the server as well.

| C source | JCL | Role |
|---|---|---|
| [NIPCSRV.C](MVS/NIPCSRV.C) | [NIPCSRV.JCL](MVS/NIPCSRV.JCL) | Publisher and receiver |
| [NIPCCLI.C](MVS/NIPCCLI.C) | [NIPCCLI.JCL](MVS/NIPCCLI.JCL) | Independent sender |
| [NIPCCLR.C](MVS/NIPCCLR.C) | [NIPCCLR.JCL](MVS/NIPCCLR.JCL) | Optional cleanup after failed tests |

With a running MVS guest MVSG and authorized CMS user MAIN, execute from CMS:

```text
PANELDEMO
SUBMIT NIPCSRV JCL A TO MVSG
SUBMIT NIPCCLI JCL A TO MVSG
```

Use the two returned job IDs with D JOB id on the MVS console or
RECEIVE MVS MVSG id in CMS. Both jobs must end with RC 0 and respectively
NAMED IPC SERVER OK / NAMED IPC CLIENT OK. Do not wait for the first job
to finish before submitting the other; the server deliberately waits for
the client. If a failure leaves names published, cancel the waiting jobs,
then submit NIPCCLR before retrying. Do not run multiple simultaneous pairs
with the same demo names. Existing CMS members are preserved by PANELDEMO.

## Verification

The integration test submits two separate jobs through CP, checks distinct
job IDs and successful output, then repeats with reversed submission order.
Additional guest C tests cover persistence across independent invocations,
case folding, wrong name, duplicate create, numeric handle isolation,
separate namespace, atomic shared memory, unlink/recreate, queue data,
pipe endpoint/EOF and generation closure. A separate blocked-receiver test
checks cross-job unlink notification. A batch integration test cancels a real
waiting job, then verifies object persistence until Z EOD and re-IPL.

Run the suite from the source directory following [BUILD.md](BUILD.md).
The tests are in [extensions_test.clj](test/esa390/extensions_test.clj).

## TSO and batch interoperability (0.65.0)

Use [NIPCSRV.C](MVS/NIPCSRV.C) and [NIPCCLI.C](MVS/NIPCCLI.C) in two
authenticated TSO windows, or one TSO window and the matching batch JCL.
The C sources exchange an integer through named shared memory, four bytes
including a NUL through a named pipe, and an acknowledgment through a queue.

At the first TSO window, create a private source data set and paste the
server source (use WRITE for its first line and APPEND for each subsequent
line, or use ISPF option 2):

    ALLOC SERVER.C
    EDIT SERVER.C
    CC SERVER.C SERVER.ASM

Save the source with PF12. Start `CRUN SERVER.ASM`; it waits for the client.
At a second TSO window:

    ALLOC CLIENT.C
    EDIT CLIENT.C
    CC CLIENT.C CLIENT.ASM
    CRUN CLIENT.ASM

Or from the authorized CMS submitter:

    SUBMIT NIPCCLI JCL A TO MVSG

Alternatively use `SUBMIT NIPCSRV JCL A TO MVSG` and run the TSO client.
Both success messages are required. No handle is shared by numeric value;
open the published names. Do not mix independent demos using the same
names concurrently. Use NIPCCLR.JCL after an interrupted demo.

The integration tests also check that logoff wakes a blocked TSO receiver
and that a newly IPLed guest cannot reopen the old name. See
[release65_test.clj](test/esa390/release65_test.clj).

From a TSO REXX EXEC, `EXEC TSOIPC CLIENT.ASM` runs the client and
captures all CRUN output in a caller-chosen stem, independently of RC.
The supplied [TSOIPC.EXEC](MVS/samples/TSOIPC.EXEC) shows
`ADDRESS TSO 'CRUN' member WITH OUTPUT STEM result.`.
