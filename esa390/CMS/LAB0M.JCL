//LAB0 JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
typedef union { int number; unsigned char bytes[4]; } Word;
int main(void) {
    Word w;
    Word copy;
    w.number = 42;
    copy = w;
    if (sizeof(Word) != 4) return 1;
    printf("UNION %d\n", copy.number);
    return 0;
}
/*
//GO EXEC PGM=CRUN
