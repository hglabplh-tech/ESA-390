/* Job 1: publish three named IPC objects and wait for Job 2. */
#include <mvsipc.h>
int main(void) {
    /* Keep resources named until the client acknowledges the transfer. */
    int sh,pipe,q,ack,rc,n=0;
    int *p;
    char data[4], extra;
    sh=mvs_shm_named_create("ESA63.DEMO.SHM",8);
    if(sh<0)return 1;
    p=mvs_shm_attach(sh);
    if(!p)return 2;
    p[0]=42; p[1]=0;
    pipe=mvs_pipe_named_create("ESA63.DEMO.PIPE",4,MVS_PIPE_BOTH);
    if(pipe<0)return 3;
    q=mvs_mq_named_create("ESA63.DEMO.MQ",2,4);
    if(q<0)return 4;
    puts("NAMED IPC SERVER READY");
    if(mvs_mq_receive(q,&ack,4,0)!=4||ack!=123)return 5;
    if(mvs_pipe_close(pipe,MVS_PIPE_WRITE))return 6;
    while(n<4) {
        rc=mvs_pipe_read(pipe,data+n,4-n,0);
        if(rc<=0)return 7;
        n+=rc;
    }
    if(mvs_pipe_read(pipe,&extra,1,0)!=0)return 8;
    if(data[0]!='A'||data[1]||data[2]!='B'||data[3]!='C')return 9;
    if(p[0]!=84||p[1]!=7)return 10;
    if(mvs_shm_unlink("ESA63.DEMO.SHM"))return 11;
    if(p[0]!=84||mvs_named_close(sh))return 12;
    if(mvs_pipe_unlink("ESA63.DEMO.PIPE"))return 13;
    if(mvs_pipe_close(pipe,MVS_PIPE_READ))return 14;
    if(mvs_mq_unlink("ESA63.DEMO.MQ"))return 15;
    puts("NAMED IPC SERVER OK");
    return 0;
}
