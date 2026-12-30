#ifndef CFUN835_H
#define CFUN835_H
#define STEP(x) ((x)+1)
#define FACTOR 3
#if FACTOR > 2
typedef int (*Transform)(int);
extern int total;
int apply(Transform, int);
#endif
#endif
