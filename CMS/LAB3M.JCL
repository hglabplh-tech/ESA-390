//LAB3 JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
int main(void) {
    unsigned char data[4];
    void *raw;
    unsigned char *p;
    raw = data;
    p = (unsigned char *)raw + 1;
    *p = 42;
    printf("BYTE %d\n", data[1]);
    return 0;
}
/*
//GO EXEC PGM=CRUN
