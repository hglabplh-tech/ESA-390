#include <stdio.h>
#include "counter.h"

int main(void)
{
    int first = increment(40);
    int second = increment(2);
    printf("%d %d\n", first, second);
    return second == 42 ? 0 : 1;
}
