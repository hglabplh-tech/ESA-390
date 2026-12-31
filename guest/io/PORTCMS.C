/* Read an existing CMS text member without changing it. */
#include "io.h"
int main(void) {
    int ch;
    if (io_open(1,"PORTCMS C A","r")) return 1;
    ch = inp(1);
    if (io_close(1) || ch != '/') return 2;
    puts("CMS READ OK");
    return 0;
}
