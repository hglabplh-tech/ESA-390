/* CMS: Install IOQUERY EXEC A before running this example.
   The EXEC runs EXECIO CP and returns its REPLY. stem to C. */
#include <stdio.h>
#include <esa390.h>
int main(void) {
    char *values[16];
    int i, n, rc;
    rc = rexx_stem("IOQUERY", "REPLY.", values, 16);
    n = return_count();
    /* The EXEC owns the transfer. Never retry a failed write here. */
    if (rc != 0) return rc;
    for (i = 0; i < n; i++) printf("%s\n", values[i]);
    return 0;
}
