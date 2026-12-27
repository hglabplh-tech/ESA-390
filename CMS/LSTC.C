#include <stdio.h>
#include <esa390.h>
int main(void) {
    char value[80];
    int rc;
    rc = lstopen("LSTGUEST");
    if (rc != 0) return rc;
    if (lstget("AID", value, 80)) return 8;
    printf("%s\n", value);
    if (lstget("SELECTED.CUSTOMER", value, 80)) return 8;
    printf("%s\n", value);
    return 0;
}
