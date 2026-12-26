/* FIFO messages retain boundaries and embedded zero bytes. */
#include <mvsipc.h>
int sender(int q) {
    char a[3], b[2];
    a[0]='X'; a[1]=0; a[2]='Y'; b[0]='Z'; b[1]='W';
    if (mvs_mq_send(q,a,3,0)!=3) return 1;
    if (mvs_mq_send(q,b,2,0)!=2) return 2;
    return 0;
}
int main(void) {
    /* A one-message queue forces the producer to wait for a reader. */
    char buf[8];
    int q,pid,status;
    q=mvs_mq_create(1,8);
    if (q<0) return 1;
    if (mvs_mq_receive(q,buf,8,MVS_IPC_NOWAIT)!=-11) return 2;
    pid=mvs_spawn(sender,q);
    if (pid<0) return 3;
    if (mvs_mq_receive(q,buf,8,0)!=3) return 4;
    if (buf[0]!='X'||buf[1]||buf[2]!='Y') return 5;
    if (mvs_mq_receive(q,buf,8,0)!=2) return 6;
    if (buf[0]!='Z'||buf[1]!='W') return 7;
    if (mvs_waitpid(pid,&status)||status) return 8;
    return mvs_mq_destroy(q);
}
