/* Install RXPAIR EXEC A first. Run CRUN RXCALL A 0007 Berlin. */
#include <stdio.h>
#include <string.h>
#include <esa390.h>
int main(int argc, char *argv[]) {
    char line[128];
    char *items[2];
    int i, count, rc;
    /* REXX receives one string. The first field must be a single word. */
    if (argc != 3 || strlen(argv[1]) + strlen(argv[2]) > 119)
        return 8;
    strcpy(line, "RXPAIR ");
    strcat(line, argv[1]);
    strcat(line, " ");
    strcat(line, argv[2]);
    rc = rexx_stem(line, "ITEMS.", items, 2);
    /* Save the count before another call can replace it. */
    count = return_count();
    printf("RC=%d COUNT=%d\n", rc, count);
    for (i = 0; i < count; i++)
        printf("%s\n", items[i]);
    return rc;
}
