//SQLC JOB
//SQLC EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
int main(void) {
    EXEC SQL INCLUDE SQLCA;
    int key = 1;
    int amount = 0;
    EXEC SQL CONNECT TO LAB;
    if (SQLCODE != 0) return 8;
    EXEC SQL SELECT amount INTO :amount FROM demo WHERE id = :key;
    if (SQLCODE != 0) return 12;
    printf("AMOUNT %d\n", amount);
    EXEC SQL COMMIT;
    return SQLCODE;
}
/*
//GO EXEC PGM=CRUN
