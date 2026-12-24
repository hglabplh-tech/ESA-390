/* Optional cleanup after failed/cancelled demo jobs. Stop them first. */
#include <mvsipc.h>
int main(void) {
    /* Unlink each name separately so a partial setup can be removed. */
    int a,b,c;
    a=mvs_shm_unlink("ESA63.DEMO.SHM");
    b=mvs_pipe_unlink("ESA63.DEMO.PIPE");
    c=mvs_mq_unlink("ESA63.DEMO.MQ");
    if((a&&a!=2)||(b&&b!=2)||(c&&c!=2))return 1;
    return 0;
}
