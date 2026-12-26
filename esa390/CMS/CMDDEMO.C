/* Compile with CC CMDDEMO A and run with CRUN CMDDEMO A. */
#include <stdio.h>
#include <stdlib.h>
#include <esa390.h>
int main(void) {
    char *rows[32];
    int i, n, rc;
    rc = guest_command("CMS", "USERID", rows, 32);
    /* Save the count before the next guest call replaces it. */
    n = return_count();
    printf("CMS RC=%d lines=%d\n", rc, n);
    for (i = 0; i < n; ++i) printf("%s\n", rows[i]);
    if (rc != 0) return rc;
    rc = guest_command("CP", "QUERY USERID", rows, 32);
    n = return_count();
    printf("CP RC=%d lines=%d\n", rc, n);
    for (i = 0; i < n; ++i) printf("%s\n", rows[i]);
    return rc;
}
