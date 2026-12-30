#include "cfun835.h"
static int bias = 1;
int total = 0;
int apply(Transform fn, int x) {
    total += bias;
    return (*fn)(STEP(x));
}
