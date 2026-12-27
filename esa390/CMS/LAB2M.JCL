//LAB2 JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
int main(void) {
    int a[4];
    int *p;
    a[2] = 42;
    p = 1 + a;
    ++p;
    if (p - a != 2) return 1;
    printf("TYPED %d\n", *p);
    return 0;
}
/*
//GO EXEC PGM=CRUN
