/* Parallel MVS guest subset. See MVS-PARALLEL.md. */
#ifndef GUEST_PTHREAD_H
#define GUEST_PTHREAD_H
typedef int pthread_t;
typedef int pthread_mutex_t;
#define PTHREAD_MUTEX_INITIALIZER 0
int pthread_create(pthread_t *id, const void *attr, void *(*worker)(void *), void *arg);
int pthread_join(pthread_t id, void **status);
pthread_t pthread_self(void);
int pthread_mutex_init(pthread_mutex_t *mutex, const void *attr);
int pthread_mutex_destroy(pthread_mutex_t *mutex);
int pthread_mutex_lock(pthread_mutex_t *mutex);
int pthread_mutex_trylock(pthread_mutex_t *mutex);
int pthread_mutex_unlock(pthread_mutex_t *mutex);
#endif
