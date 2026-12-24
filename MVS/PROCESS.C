/* Processes run asynchronously with fresh globals and private heaps. */
#include <esa390.h>
#include <stdlib.h>
int total = 1;
int worker(int n) {
    int *p = malloc24(4);
    if (!p || mvs_getpid() <= 0) return -1;
    *p = n;
    mvs_sleep(25);
    total += *p;
    free(p);
    return total;
}
int main(void) {
    /* The parent and its children each own a separate global total. */
    int a, b, first, second, doneA = 0, doneB = 0, i;
    if (mvs_getpid() != 0) return 8;
    total = 100;
    a = mvs_spawn(worker, 41);
    b = mvs_spawn(worker, 20);
    if (a < 0 || b < 0 || a == b) return 9;
    for (i = 0; i < 4000 && (!doneA || !doneB); i++) {
        if (mvs_poll(a, &doneA) || mvs_poll(b, &doneB)) return 10;
        if (!doneA || !doneB) mvs_sleep(1);
    }
    if (!doneA || !doneB) return 11;
    if (mvs_waitpid(a, &first) || mvs_waitpid(b, &second)) return 12;
    return total != 100 || first != 42 || second != 21;
}
