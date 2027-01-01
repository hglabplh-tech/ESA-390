#include <stdio.h>
int main(void) {
    FILE *f;
    char row[41];
    f = fopen("DD:F", "r");
    if (f == NULL) return 8;
    if (fgets(row, 41, f) == NULL) return 12;
    printf("%s", row);
    fclose(f);
    return 0;
}
