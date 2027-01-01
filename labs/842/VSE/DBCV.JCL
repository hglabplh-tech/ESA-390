// JOB DBC
// EXEC PGM=ARIPRPB,SIZE=AUTO,PARM='PREP=DBC'
#include <stdio.h>
int main(void) {
    EXEC SQL INCLUDE SQLCA;
    int key = 3;
    int amount = 0;
    EXEC SQL CONNECT TO LAB;
    if (SQLCODE != 0) return 8;
    EXEC SQL UPDATE txlab SET amount = 42 WHERE id = :key;
    if (SQLCODE != 0) return 12;
    EXEC SQL COMMIT;
    if (SQLCODE != 0) return 12;
    EXEC SQL SELECT amount INTO :amount FROM txlab WHERE id = :key;
    if (SQLCODE != 0) return 12;
    printf("BEFORE %d\n", amount);
    EXEC SQL UPDATE txlab SET amount = 57 WHERE id = :key;
    if (SQLCODE != 0) return 12;
    EXEC SQL ROLLBACK;
    if (SQLCODE != 0) return 12;
    EXEC SQL SELECT amount INTO :amount FROM txlab WHERE id = :key;
    if (SQLCODE != 0) return 12;
    printf("AFTER %d\n", amount);
    EXEC SQL COMMIT;
    if (SQLCODE != 0) return 12;
    EXEC SQL DISCONNECT;
    if (SQLCODE != 0) return 12;
    return 0;
}
/*
// EXEC CC
// EXEC LNKEDT,PHASE=DBC
// EXEC DBC
/&
