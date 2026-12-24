/* C-DEVICES.md: copy complete 80-byte EBCDIC cards without transcoding. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
int main(void)
{
    FILE *reader;
    FILE *punch;
    FILE *printer;
    char *card;
    int count = 0;
    /* Use a byte count because a card may contain zero bytes. */
    card = memalloc(80);
    if (!card) return 4;
    punch = fopen("/dev/pun","wb");
    printer = fopen("PRT","w");
    reader = fopen("RDR","rb");
    if (!reader || !punch || !printer) return 8;
    memset(card,0,80);
    while (fread(card,1,80,reader) == 80) {
        if (fwrite(card,1,80,punch) != 80) return 12;
        count++;
    }
    if (ferror(reader)) return 16;
    fprintf(printer,"Cards copied: %04d\n",count);
    free(card);
    if (fclose(reader) || fclose(punch) || fclose(printer)) return 20;
    printf("Copied %d cards\n",count);
    return 0;
}
