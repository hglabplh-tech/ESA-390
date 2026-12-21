//NATIVE JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
/* A guest task updates a shared global. */
#include <esa390.h>
int total = 1;
int worker(int n) {
    total += n;
    return total;
}
/* Wait for completion before reading the shared variable. */
int main(void) {
    int status;
    int tid = mvs_attach(worker, 41);
    if (mvs_wait(tid, &status)) return 8;
    return total != 42 || status != 42;
}
/*
//RUN EXEC PGM=CRUN
