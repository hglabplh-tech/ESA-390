//CIO JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
int main(void) {
    FILE *f;
    char text[32];
    int n;
    if (scanf("%31s %d", text, &n) != 2) return 8;
    f = fopen("DD:SYSPRINT","w");
    if (!f) return 12;
    fprintf(f,"%s %04d\n",text,n);
    return fclose(f);
}
/*
//RUN EXEC PGM=CRUN
//SYSIN DD *
GUEST 42
/*
//SYSPRINT DD SYSOUT=*
