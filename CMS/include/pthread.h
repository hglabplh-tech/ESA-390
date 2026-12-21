/* Cooperative guest subset. See RETURNS.md. */
#ifndef GUEST_PTHREAD_H
#define GUEST_PTHREAD_H
typedef int pthread_t;
int pthread_create(pthread_t *id, const void *attr, void *(*worker)(void *), void *arg);
int pthread_join(pthread_t id, void **status);
#endif
