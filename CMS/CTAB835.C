#include <stdio.h>
/* An indexed table of callbacks with an explicit argument type. */
static int plus(int x) { return x + 1; }
static int twice(int x) { return 2 * x; }
static int (*steps[])(int) = { plus, twice };
int main(void) {
    int i, j, n = 0;
    signed char minus = -1;
    if (minus >= 0) return 7;
    for (i = 0, j = 1; i < 3; i++, j++)
        n += steps[i % 2](j);
    printf("%d\n", n);
    return n == 10 ? 0 : 1;
}
