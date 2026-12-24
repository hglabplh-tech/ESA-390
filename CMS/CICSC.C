/* CICS-C.md - round trip a 32-byte queue record through the kernel. */
#include <stdio.h>
int main(void) {
    char message[32] = "Hello from CICS";
    char copy[33];
    int rc;
    EXEC CICS WRITEQ TS QUEUE("MESSAGE")
        FROM(message) LENGTH(32) RESP(rc);
    if (rc) return rc;
    EXEC CICS SYNCPOINT;
    EXEC CICS READQ TS QUEUE("MESSAGE")
        INTO(copy) LENGTH(32) RESP(rc);
    if (rc) return rc;
    /* Terminate the fixed-width record before printing it as text. */
    copy[32] = 0;
    printf("%s\n", copy);
    EXEC CICS RETURN;
}
