/* Display data even when the EXEC returns a warning. */
#include <esa390.h>
#include <stdio.h>
int main(void) {
    char *items[8];
    int i;
    int rc = rexx_stem("RETVAL", "ITEMS.", items, 8);
    /* The warning status and the returned data are independent. */
    for (i = 0; i < return_count(); i++)
        printf("%s\n", items[i]);
    return rc;
}
