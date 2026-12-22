//ASMIX JOB
//BUILD EXEC PGM=CC
//SYSIN DD *
/* C -> assembler: RC is transport status; result is signed R15.
 * R0 = count, R1 = list of fullword pointers (last has bit 31 set),
 * R13 = save area, R14 = return address, R15 = entry address.
 * The helper uses volatile R1 and R15 only; BR 14 returns.
 * The C and assembler arenas are separate: only scalar words cross.
 */
#include <esa390.h>
#include <string.h>
int main(void) {
    int a[2];
    int result = 0;
    int rc;
    char source[256];
    strcpy(source, "ADD2 CSECT\n L 15,0(1)\n L 15,0(15)\n");
    strcat(source, " L 1,4(1)\n A 15,0(1)\n BR 14\n END ADD2\n");
    a[0] = 45;
    a[1] = -3;
    rc = asm_call(source, a, 2, &result);
    if (rc) return rc;
    return result != 42;
}
/*
//RUN EXEC PGM=CRUN
