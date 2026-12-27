#include <stdio.h>
/* Guest extension. For strict C90 see RAWDEMO. */
int main(void) {
    char data[4];
    void *raw;
    raw = data;
    raw = raw + 1;
    if (raw != &data[1]) return 1;
    printf("VOID OK\n");
    return 0;
}
