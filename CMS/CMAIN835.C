#include <stdio.h>
#include "cfun835.h"
#include "cfun835.h"
static int bias = 2;
int triple(int x) { return x * FACTOR; }
int main(void) {
    Transform p = &triple;
    int i = 0, sum = 0;
    do {
        i++;
        switch (i) {
        case 1: continue;
        case 2: sum = apply(p, i); break;
        case 3: sum += bias;
        default: sum++;
        }
        if (i == 3) goto complete;
    } while (i < 9);
    return 7;
complete:
    printf("%d %d\n", sum, total);
    return sum == 12 && total == 1 ? 0 : 8;
}
