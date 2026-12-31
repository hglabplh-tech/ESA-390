/* Use a scratch PORTDATA assignment. Mode wb replaces its contents. */
#include "io.h"
#include <string.h>
int main(void) {
    char row[80], result[80];
    int p;
    p = 7;
    memset(row,0,80);
    if (io_open(-1,"DD:PORTDATA","wb") != -1) return 1;
    if (io_open(IO_PORTS,"DD:PORTDATA","wb") != -1) return 2;
    if (io_open(p,"DD:PORTDATA","wb")) return 3;
    if (io_open(p,"DD:PORTDATA","wb") != -1) return 4;
    if (outw(0xc1c2,p) != 0xc1c2) return 5;
    if (outb(0xc3,p) < 0) return 6;
    if (io_write(p,row,77) != 77 || io_tell(p) != 80) return 7;
    if (io_flush(p) || io_close(p)) return 8;
    if (io_close(p) != -1) return 9;
    if (io_open(p,"DD:PORTDATA","rb")) return 10;
    if (inw(p) != 0xc1c2 || inb(p) != 0xc3) return 11;
    if (io_seek(p,0,SEEK_SET) != 0) return 12;
    if (io_read(p,result,80) != 80) return 13;
    if (memcmp(result+3,row,77)) return 14;
    if (inp(p) != -1 || io_status(p) != IO_EOF) return 15;
    if (io_close(p)) return 16;
    puts("PORT OK");
    return 0;
}
