/* CRUN ARGSHOW A "New York" "" 0007
   The empty argument is a real string. Only the final pointer is NULL. */
#include <stdio.h>
int main(int argc, char *argv[]) {
    int i;
    for (i = 0; i < argc; i++)
        printf("%d=[%s]\n", i, argv[i]);
    if (argv[argc] != 0) return 8;
    return 0;
}
