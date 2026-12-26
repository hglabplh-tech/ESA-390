/* C-DEVICES.md: bind OUT with FILEDEF or ALLOC before running. */
#include <stdio.h>
#include <string.h>
int main(void)
{
    FILE *f;
    char name[16];
    int value;
    f = fopen("DD:OUT","w+");
    if (!f) return 4;
    if (fprintf(f,"%s %04d\n","DATA",42) != 10) return 8;
    /* Read back the same DD from its first byte. */
    rewind(f);
    if (fscanf(f,"%15s %d",name,&value) != 2) return 12;
    if (fclose(f) != 0) return 16;
    if (strcmp(name,"DATA") || value != 42) return 20;
    return 0;
}
