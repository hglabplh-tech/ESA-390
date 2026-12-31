# Automatic Scheme 48 sessions for ESA/390 0.83.8

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

Install the full package into a new directory, or overlay the GuestIO patch onto a clean extracted Retro 0.83.8 copy. Keep your disks and state outside the installation. Do not copy over uncommitted changes. The schema and minidisk formats are unchanged. The older verification/ESA837.txt covers the original baseline. The prior automatic-session checks are in verification/S48-AUTO.txt. See verification/ESA838.txt for the latest run.

## Host preparation

Start at the project root. Use JDK 21, Python 3 and a matching host build. If you already built Scheme 48, set S48_HOME to the absolute directory containing scheme48vm and scheme48.image. Otherwise run sh scheme48/build-host.sh once. The default is s48ref under this installation. The existing workshop image can be selected with S48_IMAGE. An old target JAR takes priority over the packaged JAR, so rebuild after applying the patch to an existing checkout.

    sh build.sh --offline
    export S48_HOME="$PWD/s48ref"
    sh start.sh --state-dir "/absolute/path/to/state"

Stop any earlier VM using that state first. No manual helper or key is needed. The launchers start.sh, start-recovered.sh and start.cmd add the legacy loopback endpoint 127.0.0.1:7048 to ESA390_TCPIP_ALLOWED while retaining existing destinations. An explicit Java esa390.tcpip.allow setting still takes precedence. Ordinary TCP/IP access remains destination restricted. The automatic sessions have a separate private loopback channel and do not require port 7048. Direct java -jar users on POSIX should first source the environment in the project root.

    . ./scheme48/auto-env.sh

## One shared CMS copy

On MAIN confirm that C is your writable shared disk and check for other copies. Use the actual absolute path on the host.

    FILELIST SCHEME48 EXEC *
    UPLOAD SCHEME48 EXEC C UTF8 "/absolute/project/scheme48/deck/SCHEME48.EXEC"

If a previous EXEC is present, first save that one under a new host filename. Only after a successful backup and verification use the replacement command.

    DOWNLOAD SCHEME48 EXEC C UTF8 "/absolute/backup/SCHEME48-before-auto.EXEC"
    UPLOAD SCHEME48 EXEC C UTF8 REPLACE "/absolute/project/scheme48/deck/SCHEME48.EXEC"

On HGLABPLH check TYPE SCHEME48 EXEC P. The first line should mention SCHEME48 and the optional filename. The test layout has MAIN 193 C linked read-only to HGLABPLH 195 P. If the link is already defined and not accessed, issue ACCESS 195 P. Never format an existing disk. Check for an older private EXEC on A or B before using the shared copy. No GENMOD is needed for the bare command.

    SCHEME48
    (define x 40)
    (+ x 2)
    ;quit

## Trust and lifetime

MAIN and HGLABPLH are the default authorized identities in the launchers. Explicit account grants and denials take precedence. To change the defaults set ESA390_S48_USERS before starting the emulator, for example export ESA390_S48_USERS=MAIN. Authorization applies to the host capability ADDRESS S48LOCAL, including calls from other EXECs. Only run trusted EXECs under those identities. Scheme has the permissions of the host account. Separate interpreters do not provide filesystem isolation. Use a dedicated low-privilege OS account. The automatic helper requires a POSIX host with Python support for select on pipes.

OPEN creates a new host process with a one-use 256-bit secret over a private pipe. The helper connects back to a temporary IPv4 loopback listener. The launcher checks the secret and closes the listener. EVAL exchanges one expression and result at a time. CLOSE and the EXEC cleanup path release the worker. There is no idle input timer. Use one expression at a time. Ordinary multiline lists and strings show a continuation marker. Use the native host REPL for comma commands. The legacy session.py listener is unnecessary. The native guest VM port remains incomplete.

## Tests

From the project directory with a working s48ref, use the shipped JAR and disposable states.

    . ./scheme48/auto-env.sh
    java -cp 'ESA390-0.83.8.jar:test:CICS/test' clojure.main scheme48/parallel.clj
    sh regression837.sh tape "$PWD/s48ref"

For source-level development see [the Scheme 48 workshop](SCHEME48-DEVELOPMENT.md).

## Interactive or file execution

File mode is included in the 0.83.8 GuestIO distribution. Rebuild if you have an older target JAR. Update SCHEME48 EXEC on MAIN C as described above. An existing CMS disk is never updated by extracting this ZIP. No disk migration or GENMOD is required.

| Command | Action |
|---|---|
| SCHEME48 | Start an interactive interpreter. Enter ;quit on its own line to return to CMS. |
| SCHEME48 HELLO48 | Look up HELLO48 S48 in accessed disk order. |
| SCHEME48 HELLO48 S48 | Use an explicit filetype and search accessed modes. |
| SCHEME48 HELLO48 S48 C | MAIN runs the source from C. |
| SCHEME48 HELLO48 S48 P | HGLABPLH runs the same shared source through P. |
| SCHEME48 HELLO48 S48 * | Search all accessed disks, as with an omitted mode. |

The command accepts a CMS file identifier with up to three space-separated words. A filename or filetype has up to eight CMS characters. Keep filenames separate from their filetypes. A mode may include the 1 suffix. No host paths or shell arguments are accepted. To run your own code privately keep SCHEME48 EXEC on C/P and put your program on A.

To install the included [HELLO48.S48](scheme48/deck/HELLO48.S48) example from MAIN use a new filename if one already exists.

    UPLOAD HELLO48 S48 C UTF8 "/absolute/project/scheme48/deck/HELLO48.S48"
    SCHEME48 HELLO48 S48 C

The two output records are CMS Scheme 48 and 42. File mode loads the entire member through Scheme 48's own reader, so comments, strings and multiline definitions work as in a source file. Use display and newline to print results. A successful load returns RC 0 immediately. No prompt or ;quit is required. A missing file, unavailable disk, Scheme exception or invalid command returns RC 8. The runtime reads the member with the caller's CMS access rights and passes its contents to a temporary private file on the host. A nested Scheme load uses the host filesystem. This is a trusted host interpreter, not a sandbox. File limits are 4 MiB UTF-8 input, 256 KiB output including diagnostics, and 120 seconds per run.

Interactive definitions remain available across prompts. Enter ;quit even if a form is incomplete. The continuation marker ... means more input is expected. For complex reader syntax, multiple expressions or semicolon comments within nested forms prefer file execution. The interactive worker has an 8 KiB line limit, a 64 KiB accumulated form limit and a seven-second result timeout. There is no five-minute idle disconnect. An interpreter crash, transport failure, oversized response or evaluation timeout can close the session. A normal Scheme error returns to the prompt.

To rerun the Scheme tests with a matching host build, use sh regression837.sh scheme48 "$PWD/s48ref". This optional stage needs a working Scheme 48 build, both trusted IDs and the standard image. It checks concurrent sessions, the shared C/P member, file execution, error handling and HET installation. See [the test report](verification/SCHEME48-RUN.txt).
