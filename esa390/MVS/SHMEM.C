/* True shared storage mapped independently in two guest address spaces. */
#include <mvsipc.h>
int worker(int id) {
    int *p = mvs_shm_attach(id);
    int i, old, rc;
    if (!p || p[1] != 7) return 1;
    for (i=0; i<100; i++) {
        rc=0;
        while (!rc) {
            old = p[0];
            rc = mvs_shm_cas(id,0,old,old+1);
            if (rc < 0) return 2;
        }
    }
    return mvs_shm_detach(id);
}
int main(void) {
    /* Share the segment identifier across processes, not a local pointer. */
    int id, a,b,ra,rb;
    int *p;
    id = mvs_shm_create(8);
    if (id < 0) return 1;
    p = mvs_shm_attach(id);
    if (!p || p[0] || p[1]) return 2;
    p[1] = 7;
    a=mvs_spawn(worker,id);
    b=mvs_spawn(worker,id);
    if (a<0 || b<0) return 3;
    if (mvs_waitpid(a,&ra) || mvs_waitpid(b,&rb)) return 4;
    if (ra || rb || p[0]!=200) return 5;
    if (mvs_shm_destroy(id) || mvs_shm_attach(id)) return 6;
    if (p[0]!=200) return 7;
    return mvs_shm_detach(id);
}
