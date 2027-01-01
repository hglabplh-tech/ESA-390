//SQLTX JOB
//SQLTX EXEC PGM=CICS
//SYSIN DD *
int main(void) {
    EXEC SQL INCLUDE SQLCA;
    EXEC SQL CONNECT TO LAB;
    if(SQLCODE != 0) return 8;
    EXEC SQL UPDATE demo SET amount = amount + 1 WHERE id = 1;
    if(SQLCODE != 0) return 12;
    EXEC CICS SYNCPOINT;
    EXEC SQL UPDATE demo SET amount = amount + 10 WHERE id = 1;
    if(SQLCODE != 0) return 12;
    EXEC CICS SYNCPOINT ROLLBACK;
    EXEC CICS RETURN;
}
/*
