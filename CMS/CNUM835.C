#include <stdio.h>
#include <limits.h>
#include <float.h>
/* Inspect guest storage directly, independent of the host JVM layout. */
union Single { float value; unsigned long bits; };
union Wide { double value; unsigned long words[2]; };
struct Layout { char tag; double d; int id; };
double scale(double x, float factor) { return x * factor; }
int main(void) {
    union Single a;
    union Wide b;
    unsigned long high = 0x80000000UL;
    short neg = -1;
    printf("%d %d %d %d %d\n", sizeof(int), sizeof(long),
           sizeof(float), sizeof(double), sizeof(void *));
    if (sizeof(short)!=2 || neg >= 0 || FLT_RADIX != 16) return 1;
    if (sizeof(struct Layout)!=24 || INT_MAX!=2147483647) return 2;
    if ((high >> 31)!=1 || high < 1U) return 3;
    a.value = 1.0f;
    if (a.bits != 0x41100000UL) return 4;
    b.value = -1.0;
    if (b.words[0]!=0xc1100000UL || b.words[1]!=0) return 5;
    a.value = .125f;
    b.value = scale(10.0, a.value);
    if (b.value!=1.25 || !a.value) return 6;
    printf("%.3f %.4f\n", a.value, b.value);
    return 0;
}
