/* Two POSIX-style threads must both arrive before the first join. */
#include <pthread.h>
#include <esa390.h>
pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
int ready = 0, go = 0, total = 0;
void *worker(void *data) {
    int i, start = 0;
    if (pthread_mutex_lock(&mutex)) return NULL;
    ready++;
    if (pthread_mutex_unlock(&mutex)) return NULL;
    while (!start) {
        if (pthread_mutex_lock(&mutex)) return NULL;
        start = go;
        if (pthread_mutex_unlock(&mutex)) return NULL;
        if (!start && mvs_sleep(1)) return NULL;
    }
    for (i = 0; i < 100; i++) {
        if (pthread_mutex_lock(&mutex)) return NULL;
        total++;
        if (pthread_mutex_unlock(&mutex)) return NULL;
    }
    return data;
}
int main(void) {
    /* Keep both argument objects alive until the workers have joined. */
    pthread_t a, b;
    int x = 1, y = 2, i, count = 0;
    void *first, *second;
    if (pthread_create(&a, NULL, worker, &x)) return 8;
    if (pthread_create(&b, NULL, worker, &y)) return 9;
    for (i = 0; i < 4000 && count != 2; i++) {
        if (pthread_mutex_lock(&mutex)) return 10;
        count = ready;
        if (count == 2) go = 1;
        if (pthread_mutex_unlock(&mutex)) return 11;
        if (count != 2) mvs_sleep(1);
    }
    if (count != 2) return 12;
    if (pthread_join(a, &first)) return 13;
    if (pthread_join(b, &second)) return 14;
    if (pthread_mutex_destroy(&mutex)) return 15;
    return first != &x || second != &y || total != 200;
}
