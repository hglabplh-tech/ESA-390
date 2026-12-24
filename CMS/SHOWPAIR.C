/* Print the populated fields in screen order. See RETURNS.md. */
#include <esa390.h>
#include <stdio.h>
int main(void) {
    char *fields[3];
    int i;
    int rc = panel("PAIR", fields, 3);
    /* Panel fields use zero-based C indexes in display order. */
    for (i = 0; i < return_count(); i++)
        printf("%s\n", fields[i]);
    return rc;
}
