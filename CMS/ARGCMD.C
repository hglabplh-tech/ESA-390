/* CRUN ARGCMD A -cp -n "QUERY USERID" */
#include <stdio.h>
#include <string.h>
#include <esa390.h>
int main(int argc, char **argv) {
    char *env = "COMMAND";
    char *rows[128];
    int i, rc, count, numbered = 0, verbose = 0, quiet = 0;
    /* The final argument is one complete command, including its spaces. */
    if (argc < 2 || argv[argc] != 0) return 8;
    if (strcmp(argv[1], "-h") == 0) {
        puts("[-cp|-cms|-mvs] [-n] [-v] [-q] command");
        return 0;
    }
    for (i = 1; i < argc - 1; i++) {
        if (strcmp(argv[i], "-cp") == 0) env = "CP";
        else if (strcmp(argv[i], "-cms") == 0) env = "CMS";
        else if (strcmp(argv[i], "-mvs") == 0) env = "MVS";
        else if (strcmp(argv[i], "-n") == 0) numbered = 1;
        else if (strcmp(argv[i], "-v") == 0) verbose = 1;
        else if (strcmp(argv[i], "-q") == 0) quiet = 1;
        else return 8;
    }
    if (argv[i][0] == '-' || argv[i][0] == 0) return 8;
    rc = guest_command(env, argv[i], rows, 128);
    count = return_count();
    /* RC 34 means the command ran but the buffer was too small. */
    if (quiet || rc == 34) return rc;
    for (i = 0; i < count; i++) {
        if (numbered) printf("%d: ", i + 1);
        printf("%s\n", rows[i]);
    }
    if (verbose) printf("%s RC=%d COUNT=%d\n", env, rc, count);
    return rc;
}
