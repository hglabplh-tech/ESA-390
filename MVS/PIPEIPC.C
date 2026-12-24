/* Bounded binary byte stream with inherited process endpoints and EOF. */
#include <mvsipc.h>
int writer(int pipe) {
    char buf[5];
    buf[0]='A'; buf[1]=0; buf[2]='B'; buf[3]='C'; buf[4]='D';
    if (mvs_pipe_close(pipe,MVS_PIPE_READ)) return 1;
    if (mvs_pipe_write(pipe,buf,3,0)!=3) return 2;
    if (mvs_pipe_write(pipe,buf+3,2,0)!=2) return 3;
    return mvs_pipe_close(pipe,MVS_PIPE_WRITE);
}
int main(void) {
    /* Five bytes must cross a four-byte buffer in multiple transfers. */
    char buf[5], extra;
    int pipe, pid, status, n=0, rc;
    pipe=mvs_pipe_create(4);
    if (pipe<0) return 1;
    pid=mvs_spawn(writer,pipe);
    if (pid<0 || mvs_pipe_close(pipe,MVS_PIPE_WRITE)) return 2;
    while (n<5) {
        rc=mvs_pipe_read(pipe,buf+n,5-n,0);
        if (rc<=0) return 3;
        n+=rc;
    }
    if (mvs_pipe_read(pipe,&extra,1,0)!=0) return 4;
    if (mvs_waitpid(pid,&status) || status) return 5;
    if (buf[0]!='A'||buf[1]||buf[2]!='B') return 6;
    if (buf[3]!='C'||buf[4]!='D') return 7;
    return mvs_pipe_close(pipe,MVS_PIPE_READ);
}
