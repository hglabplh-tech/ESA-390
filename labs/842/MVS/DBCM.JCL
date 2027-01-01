//DBC JOB
//PC EXEC PGM=DSNHPC,PARM='HOST(C)'
//SYSIN DD *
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
//SYSCIN DD DSN=&&SQL,DISP=(NEW,PASS)
//DBRMLIB DD DSN=&&DBRM,DISP=(NEW,PASS)
//COMPILE EXEC PGM=CCNDRVR
//SYSIN DD DSN=&&SQL,DISP=(OLD,DELETE)
//SYSLIN DD DSN=&&OBJ,DISP=(NEW,PASS)
//LKED EXEC PGM=IEWL
//SYSLIN DD DSN=&&OBJ,DISP=(OLD,DELETE)
//SYSLMOD DD DSN=&&DBC,DISP=(NEW,PASS)
//BIND EXEC PGM=IKJEFT01
//DBRMLIB DD DSN=&&DBRM,DISP=(OLD,DELETE)
//SYSTSIN DD *
BIND PACKAGE(LAB) MEMBER(DBC)
/*
//RUN EXEC PGM=DBC
//STEPLIB DD DSN=&&DBC,DISP=(OLD,DELETE)
