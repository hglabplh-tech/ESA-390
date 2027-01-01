//CCRUD JOB
//CCRUD EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
int main(void) {
    EXEC SQL INCLUDE SQLCA;
    int key = 3;
    int amount = 0;
    EXEC SQL CONNECT TO LAB;
    if (SQLCODE != 0) return 8;
    EXEC SQL INSERT INTO labrow (id, amount) VALUES (:key, 42);
    if (SQLCODE != 0) return 12;
    EXEC SQL SELECT amount INTO :amount FROM labrow WHERE id = :key;
    if (SQLCODE != 0) return 12;
    printf("BEFORE %d\n", amount);
    EXEC SQL UPDATE labrow SET amount = 57 WHERE id = :key;
    if (SQLCODE != 0) return 12;
    EXEC SQL SELECT amount INTO :amount FROM labrow WHERE id = :key;
    if (SQLCODE != 0) return 12;
    printf("AFTER %d\n", amount);
    EXEC SQL DELETE FROM labrow WHERE id = :key;
    if (SQLCODE != 0) return 12;
    EXEC SQL COMMIT;
    if (SQLCODE != 0) return 12;
    EXEC SQL DISCONNECT;
    if (SQLCODE != 0) return 12;
    return 0;
}
/*
//GO EXEC PGM=CRUN
