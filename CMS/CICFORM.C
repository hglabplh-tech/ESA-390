/* CICS-C.md - retrieve the current transaction's bound screen values. */
#include <esa390.h>
#include <stdio.h>
int main(void) {
    char *fields[16];
    int rc = panel("ENTRY", fields, 16);
    if (rc) return rc;
    if (return_count()) printf("Input: %s\n", fields[0]);
    EXEC CICS SYNCPOINT;
    EXEC CICS RETURN;
}
