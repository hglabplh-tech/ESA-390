//LAB1 JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
struct Node { int value; struct Node *next; };
int main(void) {
    struct Node a, b;
    a.next = &b;
    b.value = 42;
    printf("NODE %d\n", a.next->value);
    return 0;
}
/*
//GO EXEC PGM=CRUN
