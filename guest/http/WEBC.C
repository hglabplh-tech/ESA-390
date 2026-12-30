#include <stdio.h>
int main(void) {
    char reply[256];
    int rc = webreq("1.1 GET http://127.0.0.1:17441/", reply, 256);
    if (rc == 0) printf("%s\n", reply);
    return rc;
}
