/* A semaphore gates work; a condition variable announces completion. */
#include <esa390.h>
#include <pthread.h>
#include <semaphore.h>
sem_t gate;
pthread_mutex_t lock=PTHREAD_MUTEX_INITIALIZER;
pthread_cond_t ready=PTHREAD_COND_INITIALIZER;
int completed=0;
void *worker(void *arg) {
    if (sem_wait(&gate)) return (void*)1;
    if (pthread_mutex_lock(&lock)) return (void*)2;
    completed++;
    pthread_cond_signal(&ready);
    pthread_mutex_unlock(&lock);
    return arg;
}
int main(void) {
    /* Check the protected state after both worker threads finish. */
    pthread_t a,b;
    void *x,*y;
    int count;
    if (sem_init(&gate,0,0)) return 1;
    if (sem_trywait(&gate)!=11) return 2;
    if (pthread_create(&a,0,worker,(void*)0)) return 3;
    if (pthread_create(&b,0,worker,(void*)0)) return 4;
    if (pthread_mutex_lock(&lock)) return 5;
    if (sem_post(&gate) || sem_post(&gate)) return 6;
    while (completed<2) {
        if (pthread_cond_wait(&ready,&lock)) return 7;
    }
    if (pthread_mutex_unlock(&lock)) return 8;
    if (pthread_join(a,&x) || pthread_join(b,&y)) return 9;
    if (x || y || sem_getvalue(&gate,&count) || count) return 10;
    if (sem_destroy(&gate)) return 11;
    if (pthread_cond_destroy(&ready)) return 12;
    return pthread_mutex_destroy(&lock);
}
