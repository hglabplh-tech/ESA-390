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
int rexx_stem(const char *name, const char *stem, char **values, int capacity);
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
int mvs_getpid(void);
int mvs_taskid(void);
int mvs_sleep(int milliseconds);
int mvs_yield(void);
/* Native mutexes use an aligned int initialized to zero. */
int mvs_lock(int *mutex);
int mvs_unlock(int *mutex);
#endif
