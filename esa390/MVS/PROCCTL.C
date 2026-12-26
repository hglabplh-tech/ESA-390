/* Suspend, resume, inspect and terminate one isolated guest process. */
#include <esa390.h>
int worker(int n) {
    while (1) mvs_sleep(10);
    return n;
}
int main(void) {
    /* Check the process identifier before changing the worker state. */
    int pid, state, status, i;
    pid = mvs_spawn(worker, 0);
    if (pid <= 0 || mvs_suspend(pid)) return 1;
    for (i=0; i<2000; i++) {
        if (mvs_status(pid,&state,&status)) return 2;
        if (state==MVS_SUSPENDED) break;
        mvs_sleep(1);
    }
    if (state!=MVS_SUSPENDED) return 3;
    if (mvs_resume(pid) || mvs_status(pid,&state,&status)) return 4;
    if (state!=MVS_RUNNING) return 5;
    if (mvs_kill(pid) || mvs_waitpid(pid,&status)) return 6;
    if (status!=MVS_KILL_STATUS) return 7;
    return mvs_status(pid,&state,&status)!=3;
}
