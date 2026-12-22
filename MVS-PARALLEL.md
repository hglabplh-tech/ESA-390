# ESA/390 0.60.0 · Parallel MVS C tasks and processes

[Documentation](DOCUMENTATION.md) · [MVS guest](MVS/README.md) · [C compiler](C90.md) · [C services](RETURNS.md)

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

Static initialization uses PTHREAD_MUTEX_INITIALIZER (zero). The simple mutex is non-recursive and has no attributes, condition variables, detach, or signal cancellation APIs.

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
