//CLOCK JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
/* Use the integer compiler to request the MVS clock. Return R15. */
int main(void) {
    return svc(11, 0, 0);
}
/*
//RUN EXEC PGM=CRUN
