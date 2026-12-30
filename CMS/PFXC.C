/* Compile with CC PFXC A. The panel owns command dispatch. */
#include <stdio.h>
#include <esa390.h>
int main(void) {
    char value[128];
    int rc;
    rc = lstopen("PFXFILES");
    if (rc != 0) return rc;
    if (lstget("AID", value, 128)) return 8;
    printf("%s\n", value);
    if (lstget("LISTCMD.1", value, 128)) return 8;
    if (value[0]) printf("%s\n", value);
    return 0;
}
