#include "counter.h"

int increment(int amount)
{
    static int value = 0;
    value += amount;
    return value;
}
