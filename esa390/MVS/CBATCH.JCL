//CBATCH JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
int main(void) { return rexx("CMSG"); }
/*
//SYSLIN DD SYSOUT=*
//RUN EXEC PGM=CRUN
//CMSG DD *
/* REXX */
say 'REXX called from C'
exit 0
/*
