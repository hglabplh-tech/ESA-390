//POSIX JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
/* Double a shared integer and join the cooperative worker. */
#include <pthread.h>
void *worker(void *data) {
    int *p = data;
    *p = *p + *p;
    return data;
}
/* Verify both the result pointer and the change to shared storage. */
int main(void) {
    pthread_t tid;
    int n = 21;
    void *result;
    if (pthread_create(&tid, NULL, worker, &n)) return 8;
    if (pthread_join(tid, &result)) return 12;
    return result != &n || n != 42;
}
/*
//RUN EXEC PGM=CRUN
