/* Job 2: open Job 1's named IPC resources, exchange binary data. */
#include <mvsipc.h>
int main(void) {
    /* Wait for the server to publish the queue before exchanging data. */
    int sh,pipe,q=-2,ack=123,i;
    int *p;
    char data[4];
    for(i=0;i<10000;i++) {
        q=mvs_mq_named_open("esa63.demo.mq");
        if(q>0)break;
        if(q != -2)return 1;
        mvs_sleep(1);
    }
    if(q<0)return 2;
    sh=mvs_shm_named_open("ESA63.DEMO.SHM");
    pipe=mvs_pipe_named_open("ESA63.DEMO.PIPE",MVS_PIPE_WRITE);
    if(sh<0||pipe<0)return 3;
    p=mvs_shm_attach(sh);
    if(!p||mvs_shm_cas(sh,0,42,84)!=1)return 4;
    p[1]=7;
    data[0]='A'; data[1]=0; data[2]='B'; data[3]='C';
    if(mvs_pipe_write(pipe,data,4,0)!=4)return 5;
    if(mvs_pipe_close(pipe,MVS_PIPE_WRITE))return 6;
    if(mvs_named_close(sh))return 7;
    if(mvs_mq_send(q,&ack,4,0)!=4)return 8;
    /* Server may unlink immediately after receiving. */
    mvs_named_close(q);
    puts("NAMED IPC CLIENT OK");
    return 0;
}
