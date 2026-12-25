/* CRUN READCMD A -cp, then type QUERY USERID on the console. */
#include <stdio.h>
#include <string.h>
#include <esa390.h>
int main(int argc, char **argv) {
    char line[256];
    char *env = "COMMAND";
    char *rows[64];
    int n, i, rc;
    if (argc > 2) return 8;
    if (argc == 2) {
        if (strcmp(argv[1], "-cp") == 0) env = "CP";
        else if (strcmp(argv[1], "-cms") == 0) env = "CMS";
        else if (strcmp(argv[1], "-mvs") == 0) env = "MVS";
        else return 8;
    }
    puts("Enter one guest command:");
    if (!fgets(line, 256, stdin)) return 8;
    n = strlen(line);
    /* Refuse incomplete lines before executing a potentially partial verb. */
    if (n == 255 && line[n-1] != '\n') return 8;
    while (n > 0 && (line[n-1] == '\n' || line[n-1] == '\r')) {
        n--;
        line[n] = 0;
    }
    if (n == 0) return 8;
    rc = guest_command(env, line, rows, 64);
    n = return_count();
    if (rc == 34) return rc;
    for (i = 0; i < n; i++) printf("%s\n", rows[i]);
    return rc;
}
