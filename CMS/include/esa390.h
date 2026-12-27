/* Region selection is strict. A failed upper allocation returns NULL. */
#ifndef ESA390_H
#define ESA390_H
#include <stddef.h>
#define ABOVE 31
#define BELOW 24
void *malloc24(size_t size);
void *malloc31(size_t size);
void *getmain(size_t size, int region);
void freemain(void *ptr);
/* Caller supplies pointer slots. Strings live until program exit. */
int panel(const char *name, char **values, int capacity);
/* CMS list control. Supply a writable buffer including space for NUL. */
/* Stage one cell for the next open, for example "1.ID", "A01". */
int lstput(const char *key, const char *value);
int lstopen(const char *panel);
int lstget(const char *key, char *buffer, int capacity);
/* Pass "EXECNAME optional text". Read return_count() immediately. */
int rexx_stem(const char *name, const char *stem, char **values, int capacity);
int guest_command(const char *env, const char *line, char **rows, int capacity);
int return_count(void);
int rexx(const char *name);
int svc(int code, int r0, int r1);
/* Isolated assembler helper: copied signed words, result separate from RC. */
int asm_call(const char *source, const int *args, int count, int *result);
/* Parallel MVS guest services. See MVS-PARALLEL.md. */
int mvs_attach(int (*worker)(int), int arg);
int mvs_wait(int task, int *status);
int mvs_spawn(int (*entry)(int), int arg);
int mvs_waitpid(int pid, int *status);
int mvs_poll(int handle, int *done);
#define MVS_RUNNING 1
#define MVS_SUSPEND_PENDING 2
#define MVS_SUSPENDED 3
#define MVS_EXITED 4
#define MVS_KILLED 5
#define MVS_FAILED 6
#define MVS_KILL_PENDING 7
#define MVS_KILL_STATUS 137
int mvs_kill(int pid);
int mvs_suspend(int pid);
int mvs_resume(int pid);
int mvs_status(int pid, int *state, int *status);
int mvs_getpid(void);
int mvs_taskid(void);
int mvs_sleep(int milliseconds);
int mvs_yield(void);
/* Native mutexes use an aligned int initialized to zero. */
int mvs_lock(int *mutex);
int mvs_unlock(int *mutex);
/* For interprocess communication also include <mvsipc.h>. */
#endif
