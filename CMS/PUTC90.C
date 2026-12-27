#include <stdio.h>
#include <esa390.h>
int main(void) {
    char value[80];
    int rc;
    rc = lstput("1.ID", "A01");
    if (rc != 0) return rc;
    rc = lstput("1.CUSTOMER", "Ada Lovelace");
    if (rc != 0) return rc;
    rc = lstput("2.ID", "B02");
    if (rc != 0) return rc;
    rc = lstput("2.CUSTOMER", "Grace Hopper");
    if (rc != 0) return rc;
    rc = lstopen("PUTLIST");
    if (rc != 0) return rc;
    if (lstget("AID", value, 80)) return 8;
    printf("%s\n", value);
    if (lstget("SELECTED.CUSTOMER", value, 80)) return 8;
    printf("%s\n", value);
    return 0;
}
