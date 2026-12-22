//NATIVE JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
/* Two native guest tasks, sharing globals and a native mutex. */
#include <esa390.h>
int mutex = 0, ready = 0, go = 0, total = 0;
int worker(int n) {
    int start = 0, i;
    if (mvs_lock(&mutex)) return -1;
    ready++;
    if (mvs_unlock(&mutex)) return -1;
    while (!start) {
        if (mvs_lock(&mutex)) return -1;
        start = go;
        if (mvs_unlock(&mutex)) return -1;
        if (!start && mvs_sleep(1)) return -1;
    }
    for (i = 0; i < 100; i++) {
        if (mvs_lock(&mutex)) return -1;
        total += n;
        if (mvs_unlock(&mutex)) return -1;
    }
    return n + 40;
}
int main(void) {
    int a, b, first, second, i, count = 0;
    a = mvs_attach(worker, 1);
    b = mvs_attach(worker, 2);
    if (a < 0 || b < 0) return 8;
    for (i = 0; i < 4000 && count != 2; i++) {
        if (mvs_lock(&mutex)) return 9;
        count = ready;
        if (count == 2) go = 1;
        if (mvs_unlock(&mutex)) return 10;
        if (count != 2) mvs_sleep(1);
    }
    if (count != 2) return 11;
    if (mvs_wait(a, &first) || mvs_wait(b, &second)) return 12;
    return first != 41 || second != 42 || total != 300;
}
/*
//RUN EXEC PGM=CRUN
