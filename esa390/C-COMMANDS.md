# Guest commands from C90

[Command arguments and REXX returns](ARGUMENTS.md)

The built-in foreground C runtime supports these interfaces in CMS and MVS TSO.

~~~c
#include <stdlib.h>
#include <esa390.h>
int system(const char *line);
int guest_command(const char *env, const char *line, char **rows, int capacity);
int return_count(void);
~~~

Use system("CP QUERY USERID") for status only. The guest dispatcher processes
one line. The host operating system shell is never invoked. system(NULL) tests
whether a dispatcher is available. For both status and data, use the example
[CMDDEMO.C](CMS/CMDDEMO.C). Copy it to CMDDEMO C A on an existing CMS disk.

    CC CMDDEMO A
    CRUN CMDDEMO A

| Guest | Environment | Command selection |
|---|---|---|
| CMS | CMS | CMS command table |
| CMS | CP | Current CP session and its permissions |
| CMS | COMMAND | Same routing as the session command line |
| MVS TSO | MVS or TSO | Current TSO command processor |
| MVS TSO | CP | Authorized queries for USERID, SYSTEM, TIME and STORAGE |
| MVS TSO | COMMAND | Normal TSO dispatch including explicit prefixes |

The MVS program below prints the TSO login followed by the guest machine ID.
Store it in WHO.C and issue CC WHO.C WHO.ASM then CRUN WHO.ASM.

~~~c
#include <stdio.h>
#include <esa390.h>
int main(void) {
    char *rows[8];
    int i, n, rc;
    rc = guest_command("MVS", "USERID", rows, 8);
    n = return_count();
    for (i = 0; i < n; ++i) printf("%s\n", rows[i]);
    if (rc != 0) return rc;
    rc = guest_command("CP", "QUERY USERID", rows, 8);
    n = return_count();
    for (i = 0; i < n; ++i) printf("%s\n", rows[i]);
    return rc;
}
~~~

The return value is the guest status. Read return_count() immediately after
the call, including after errors. Diagnostic text can be returned on failure.
Entries start at rows[0]. The runtime owns the strings until program exit.
The count is shared with panel and rexx_stem. Only returned data is captured,
not independent console events. Structured results may appear as printed maps.
Use capacity 0 to discard output. Up to 4096 pointer slots are supported.
Invalid arguments can return 22. Insufficient capacity returns 34 and no rows
after execution. Do not retry a modifying command automatically.
Unknown commands can return -3. Unavailable environments or permission errors
normally return 8. Nested commands are limited to eight levels.

The interface is foreground-only. It grants no cross-guest login, batch or
DOS/VSE console authority. For REXX-only operations such as EXECIO, run a
guest EXEC or use rexx_stem for structured results. See [EXECIO](EXECIO.md).
