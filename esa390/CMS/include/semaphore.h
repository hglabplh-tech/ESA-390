/* ESA390 MVS unnamed semaphore subset. Direct errno-style return codes. */
#ifndef GUEST_SEMAPHORE_H
#define GUEST_SEMAPHORE_H
typedef int sem_t;
int sem_init(sem_t *sem, int pshared, unsigned value);
int sem_destroy(sem_t *sem);
int sem_wait(sem_t *sem);
int sem_trywait(sem_t *sem);
int sem_post(sem_t *sem);
int sem_getvalue(sem_t *sem, int *value);
#endif
