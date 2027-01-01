//KEYC JOB
//KEYC EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
#include <string.h>
int main(void) {
    int VSAMRC;
    char k[4] = "103";
    char row[41];
    strcpy(row,"A103BBFIRST");
    EXEC VSAM WRITE F FROM :row;
    if (VSAMRC != 0) return VSAMRC;
    strcpy(row,"A103BBNEXT");
    EXEC VSAM UPDATE F FROM :row;
    if (VSAMRC != 0) return VSAMRC;
    row[0] = 0;
    EXEC VSAM READ F KEY :k INTO :row;
    if (VSAMRC != 0) return VSAMRC;
    printf("%s", row);
    EXEC VSAM DELETE F KEY :k;
    return VSAMRC;
}
/*
//GO EXEC PGM=CRUN
//F DD DSN=LAB.KEY,DISP=OLD
