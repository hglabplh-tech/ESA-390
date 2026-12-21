//PROCESS JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
/* The child sees its own copy of the initial global. */
#include <esa390.h>
int total = 1;
int worker(int n) {
    total += n;
    return total;
}
/* The parent receives status but keeps its own global. */
int main(void) {
    int status;
    int tid = mvs_spawn(worker, 41);
    if (mvs_waitpid(tid, &status)) return 8;
    return total != 1 || status != 42;
}
/*
//RUN EXEC PGM=CRUN
