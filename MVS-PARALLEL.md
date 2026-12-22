# ESA/390 0.65.0 · Parallel MVS C tasks and processes

[Named IPC between MVS jobs](MVS-NAMED-IPC.md) · [Private MVS IPC](MVS-IPC.md) · [Documentation](DOCUMENTATION.md) · [MVS guest](MVS/README.md) · [C compiler](C90.md) · [C services](RETURNS.md)

The checked C interpreter now schedules each successful create/attach/spawn on a real Java platform thread immediately. Work is not deferred until a wait. The host can execute these threads concurrently on available processor cores; execution order is not guaranteed. Each interpreter has a private call stack, expression state, instruction budget and wall-clock deadline.

This is an ESA/390 guest runtime, not an implementation of IBM LE pthread libraries, a native z/OS address-space launcher, or a host OS process API. The MVS assembler supervisor's own TCB scheduler remains independent. C workers run within the C-runtime SVC invocation of the owning MVS job. Its configured virtual CPU count is not a limit on the number of these host worker threads.

## Compile and submit

Use the packaged [POSIX.C](MVS/POSIX.C), [NATIVE.C](MVS/NATIVE.C) and [PROCESS.C](MVS/PROCESS.C) with their matching JCL decks. On CMS run PANELDEMO to install missing samples. For an existing lab, replace the previous sample decks explicitly or upload the new decks under new names; PANELDEMO intentionally preserves existing names. With a configured running MVS guest MVSG:

    SUBMIT POSIX JCL A TO MVSG
    SUBMIT NATIVE JCL A TO MVSG
    SUBMIT PROCESS JCL A TO MVSG

Inspect each job from the MVS console with D JOB followed by the returned job ID. Expected RC 0 for each. The same checked library is available in private TSO C programs through CC and CRUN. Use the built-in compiler, not the optional external GNU native assembly output.

## POSIX-style threads

The [pthread.h](CMS/include/pthread.h) interface uses scalar guest handles and ordinary guest pointers. Two workers share global variables, the heap, FILE table and mutex namespace with their creator. Each has a separate stack. A thread may read a creator's passed automatic object while that object is still live; join before the creator leaves its scope.

```c
#include <pthread.h>
pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
int total = 0;
void *worker(void *arg) {
    pthread_mutex_lock(&lock);
    total++;
    pthread_mutex_unlock(&lock);
    return arg;
}
int main(void) {
    pthread_t a, b;
    int x = 1, y = 2;
    void *first, *second;
    if (pthread_create(&a, NULL, worker, &x)) return 8;
    if (pthread_create(&b, NULL, worker, &y)) return 9;
    if (pthread_join(a, &first)) return 10;
    if (pthread_join(b, &second)) return 11;
    return total != 2 || first != &x || second != &y;
}
```

[POSIX.JCL](MVS/POSIX.JCL) contains a stronger test: both workers arrive at a mutex-protected barrier **before either join**. The parent releases them and both increment the shared count to 200.

| Function | Contract |
|---|---|
| pthread_create(&tid, NULL, worker, arg) | Start a pointer-to-pointer worker, assign tid, return 0 or an error. Only NULL attributes are implemented. |
| pthread_join(tid, &result) | Wait for that creator's thread; result receives the worker's pointer value. A NULL result slot discards the value. |
| pthread_self() | Current guest task ID; root is 0. |
| pthread_mutex_init(&m, NULL) | Initialize a fullword mutex. |
| pthread_mutex_lock(&m) | Wait interruptibly for ownership. |
| pthread_mutex_trylock(&m) | Attempt immediately; 16 if owned by another task. |
| pthread_mutex_unlock(&m) | Only the owner may unlock. |
| pthread_mutex_destroy(&m) | Destroy an unlocked mutex with no waiters. |

Static initialization uses PTHREAD_MUTEX_INITIALIZER (zero). The simple mutex is non-recursive and has no attributes, detach, or signal cancellation APIs.

## Native MVS-style tasks

These are emulator APIs, not callable IBM operating-system macros. The [esa390.h](CMS/include/esa390.h) contract uses signed fullword arguments and results.

```c
#include <esa390.h>
int worker(int value) { return value * 2; }
int main(void) {
    int a = mvs_attach(worker, 21);
    int b = mvs_attach(worker, 11);
    int first, second;
    if (a < 0 || b < 0) return 8;
    if (mvs_wait(a, &first) || mvs_wait(b, &second)) return 12;
    return first != 42 || second != 22;
}
```

[NATIVE.JCL](MVS/NATIVE.JCL) verifies a two-worker barrier and a shared count of 300. Use mvs_lock and mvs_unlock on an aligned zero-initialized int for native mutual exclusion; these use the same lock implementation as the POSIX mutex operations.

## Parallel guest processes

Each successful mvs_spawn starts a real worker thread with an independent C interpreter, fresh globals initialized from source, a new checked Heap, private FILE table, separate lock namespace and positive guest process ID. This is spawn, not fork: parent modifications do not initialize the child. Only a copied signed integer enters; pointers into the parent are not valid child pointers. The child may create its own threads, but a spawned process cannot spawn another process in this subset.

```c
#include <esa390.h>
int total = 1;
int child(int n) { total += n; return total; }
int main(void) {
    int a, b, first, second;
    total = 100;
    a = mvs_spawn(child, 41);
    b = mvs_spawn(child, 20);
    if (a < 0 || b < 0) return 8;
    if (mvs_waitpid(a, &first)) return 9;
    if (mvs_waitpid(b, &second)) return 10;
    return total != 100 || first != 42 || second != 21;
}
```

[PROCESS.JCL](MVS/PROCESS.JCL) also waits for both completion flags through polling before it invokes either waitpid. It asserts private heap usage and independent initial globals.

| Function | Contract |
|---|---|
| mvs_attach(worker, arg) | Immediate native thread; return positive ID or -1. |
| mvs_wait(id, &status) | Return API RC and copy the signed result separately. |
| mvs_spawn(entry, arg) | Immediate new guest address space; positive PID or -1. |
| mvs_waitpid(pid, &status) | Consume a completed child process and its signed result. |
| mvs_poll(id, &done) | Nonblocking check of a child of any kind; 0 running, 1 completed. Does not consume the handle. |
| mvs_getpid() | Root process 0, positive ID in a spawned process; its threads share that PID. |
| mvs_taskid() | Current task handle, root 0. |
| mvs_sleep(ms) | Interruptible pause, 0 to 1000 ms, zero yields. |
| mvs_yield() | Yield the current real Java worker. |

Wait consumes a handle once. The result word may be negative; API RC and result are distinct. A poll completion may represent a failed worker; wait determines the outcome. Invalid kind, wrong creator or already consumed handle gives 3. Recursive/self wait gives 35. Invalid arguments give 22; capacity exhaustion gives 11 for pthread_create and -1 for native create/spawn. Worker execution failure gives wait RC 8 without modifying the supplied result; cancellation/interruption gives 4; deadline expiry gives 110. A mutex owner that terminates without unlocking poisons that mutex: a later lock returns 130 without acquiring ownership. Unlock by a non-owner gives 1; busy destroy gives 16.

## Lifetime, isolation and synchronization

- Per job: 16 outstanding handles at once, 64 successful handle allocations over the invocation, and 1024 mutex objects per guest address space. The limits bound resource use regardless of the number of nested workers.
- A worker has 500,000 interpreted steps, 30 seconds wall-clock guard, independent stack and result bookkeeping. Wait and mutex waits check cancellation periodically. The scheduler uses Java platform threads, not a spin on the parent interpreter.
- Heap scalar loads/stores and allocator operations are synchronized; compound C operations such as total++ are **not atomic**. Protect shared reads, writes and compound operations with a guest mutex. A successful join establishes completion and visibility. Access to shared automatic or allocated storage must respect that object's lifetime.
- Children may only be waited or polled by their creator. Join/await them before leaving the scope or exiting. On worker return, or when the root finishes, outstanding children are interrupted and their actual Java threads joined before the corresponding runtime releases its devices. A cancelled job uses the same cleanup. No guest worker survives job completion.
- Threads share the FILE table with their process and serialize individual FILE calls. Processes have separate FILE tables but share the configured guest devices; device transfers serialize. Coordinate multiple writes to the same dataset explicitly. Foreground-only interactive console input, panels and nested REXX are not available in C workers; buffered output and assigned DD operations remain available. No host files, host shell or real OS processes are exposed.
- MVS only. The thread/process calls fail in CMS and VSE. Existing programs that previously used cooperative joins now must lock shared data and join before using results. No change to the on-disk VM format.

## Regression tests

[extensions_test.clj](test/esa390/extensions_test.clj) includes the three JCL samples, two-worker barrier checks with a real Java CountDownLatch (distinct worker threads have to enter it concurrently before either can finish), private process memory, pointer results, invalid and repeated waits, mutex ownership, poisoning, nested threads, worker failure, resource limits, cancellation and thread cleanup. These tests fail an implementation that executes a worker only when a wait is issued. See [BUILD.md](BUILD.md) for running the entire suite.

## Process management (0.61.0)

The creator of a direct child created by mvs_spawn can control that process.
Threads created inside it share the same process control. Native task handles,
POSIX handles, the root process and processes owned by another task are rejected.
These API calls affect only guest interpreters, never host OS processes.

| Function | Contract |
|---|---|
| mvs_suspend(pid) | Request cooperative suspension. A successful request is not yet a suspension acknowledgement. |
| mvs_resume(pid) | Clear a pending or acknowledged suspension and wake parked workers. |
| mvs_kill(pid) | Request termination, wake suspended workers, interrupt sleep/waits and terminate descendants. |
| mvs_status(pid,&state,&status) | Return a consistent state/status snapshot without consuming the handle. Both aligned distinct fullword pointers required. |
| mvs_waitpid(pid,&status) | Wait and consume the completion handle once; killed process returns status 137 and API RC 0. |

States in [esa390.h](CMS/include/esa390.h):

| Constant | Value | Meaning |
|---|---:|---|
| MVS_RUNNING | 1 | Not suspended; may be waiting on a guest resource. |
| MVS_SUSPEND_PENDING | 2 | Suspension requested; at least one member has not acknowledged it. |
| MVS_SUSPENDED | 3 | All entered member interpreters are parked at safe points. |
| MVS_EXITED | 4 | Normal termination; status is the worker return value. |
| MVS_KILLED | 5 | Termination complete; status is MVS_KILL_STATUS (137). |
| MVS_FAILED | 6 | Interpreter failure; status 8, waitpid returns RC 8 without changing its output slot. |
| MVS_KILL_PENDING | 7 | Kill accepted, cleanup still running. |

Status is zero in nonterminal states, not an exit code. The handle is retained
until waitpid; a second wait or subsequent status returns 3. Commands on
terminal or kill-pending processes return 3. Suspend/resume are idempotent on a
live process. Suspension is cooperative at interpreter statements, library
entries and bounded safe-point waits; a host device callback already running
must return before acknowledgement. No unsafe Java Thread.suspend/stop/resume
methods are used. A process holding a guest mutex may suspend while owning
it; its address-space peers suspend too. A suspended interpreter's parked time
is excluded from its own execution deadline, but parent/job deadlines still run.
Kill does not roll back completed device operations or file writes.

See [PROCCTL.C](MVS/PROCCTL.C) / [PROCCTL.JCL](MVS/PROCCTL.JCL).
Submit with `SUBMIT PROCCTL JCL A TO MVSG` after PANELDEMO. The example
requests suspension, polls for acknowledgement, resumes, kills and reaps.

## POSIX-style unnamed semaphores

Include [semaphore.h](CMS/include/semaphore.h). In this guest subset
all sem_* functions return **0 or a positive errno-style code directly**
(like the guest pthread API), not the host POSIX -1/errno convention.
Only pshared=0 is supported (threads within one address space).
The semaphore object must be an aligned fullword, initialized before use.

| Function | Contract |
|---|---|
| sem_init(&s,0,n) | Initialize count n, from 0 to 2147483647. |
| sem_wait(&s) | Wait interruptibly until count > 0, then atomically decrement it. |
| sem_trywait(&s) | Same operation without blocking; 11 if count is zero. |
| sem_post(&s) | Increment count and wake waiting workers. RC 75 on overflow. |
| sem_getvalue(&s,&n) | Snapshot available permits (never negative). |
| sem_destroy(&s) | Destroy only with no waiters; RC 16 otherwise. |

## Condition variables

Include [pthread.h](CMS/include/pthread.h). Static initialization:
`pthread_cond_t ready=PTHREAD_COND_INITIALIZER;`
or call pthread_cond_init with NULL attributes. Signal wakes one queued
waiter; broadcast signals all current waiters. Signals are not saved for
future waiters. Always protect the predicate by the same mutex and recheck
it in a while loop. Wait registers its token and releases the mutex
atomically, then reacquires it before returning successfully.

```c
pthread_mutex_lock(&lock);
while (!ready_flag) {
    if (pthread_cond_wait(&ready, &lock)) return 8;
}
pthread_mutex_unlock(&lock);
```

On cancellation or guest execution deadline the interpreter may leave a
wait without reacquiring the mutex; treat such errors as fatal to that
worker. No timedwait, named semaphores, process-shared objects or POSIX
attribute objects are provided. Destroy returns 16 while waiters remain.
The registry is bounded to 1024 live objects of each kind per address space.
Use distinct live memory addresses for the objects; destroy before freeing
or leaving the object's scope. Conditions and semaphores share the address
space only with native/POSIX threads, not spawned processes.

[SYNC.C](MVS/SYNC.C) / [SYNC.JCL](MVS/SYNC.JCL) uses two real workers gated
by a counting semaphore, and a condition predicate to wait for their
completion. `SUBMIT SYNC JCL A TO MVSG` should finish RC 0.
The regression suite additionally verifies broadcast, condition mutex
reacquisition, process control across a process and its own thread,
suspension acknowledgement and cessation of progress, resumption,
kill, exit/status/handle ownership, semaphore limits and cleanup.
