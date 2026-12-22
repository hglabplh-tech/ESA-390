# ESA/390 0.58.0 · Release and integration guide

The full 0.65.0 source archive includes these interfaces and [the new C/assembler bridge](C-ASSEMBLER.md). The historical mailbox instructions below describe the upgrade through 0.58.0 only; a mailbox is not required for this full archive.

This release targets the source tree inside the esa390 folder of the 0.57.0 distribution. The repository root must contain project.clj. Back up the stopped state directory before upgrading. Keep source comments, examples, Markdown and new documentation in English. German text used as code-page test data is intentional.

## Apply one delivery format

Use the complete ZIP as a fresh checkout, the combined patch on a clean source tree, or the Git mailbox to keep the checkpoints. Applying more than one to the same tree will duplicate changes. The patch excludes the old built JAR and generated checksum manifest. These are distribution artifacts. Rebuild the JAR after applying the patch. The ZIP already includes it.

    git switch -c feature/esa390-0.58
    git apply --check ../ESA390-0.58.0.patch
    git apply --index ../ESA390-0.58.0.patch
    git commit -m "Update ESA390 to 0.58.0"
    sh build.sh --offline

For the alternative checkpoint history, start on the unmodified baseline and run

    git switch -c feature/esa390-series
    git am ../ESA390-0.58.0.mbox
    git log --oneline
    sh build.sh --offline

If git am stops, inspect git status. Resolve and stage the conflicts, then use git am --continue. Use git am --abort to abandon the series. No remote repository is changed by these commands.

## Graphics

IBM's [GDDM-GKS overview](https://www.ibm.com/docs/en/gddm?topic=programs-gddm-gks) describes graphics on CMS and TSO. [IBM 3270 output](https://www.ibm.com/docs/en/cics-ts/6.x?topic=terminals-output-datastream) describes the command, write control character and orders. [Printer capabilities](https://www.ibm.com/docs/en/gddm?topic=gddm-3268-2c-printer) depend on the device. Our graphics commands retain primitives per EXEC, draw them over the terminal in Swing and use a separate graphics payload for remote terminals. This is a project API. It does not interpret binary GDDM, GKS, programmed symbols or GOCA.

Use EXEC GRAPH under CMS or TSO. On an existing CMS installation copy [GRAPH.EXEC](CMS/GRAPH.EXEC) to A as GRAPH EXEC. A new lab already contains it. Reinstalling CMS for an offline account populates missing shared program files without replacing existing macros.

    /* REXX */
    address graphics
    'CLEAR'
    'COLOR CYAN'
    'LINE 20 300 800 300'
    'BOX 45 45 120 90'
    'COLOR #FFB020'
    'FILL 60 60 50 45'
    'ELLIPSE 250 60 120 70'
    'TEXT 20 355 Press a function key'
    'SHOW'
    say graphkey
    exit rc

The origin is the upper left of an 880 by 528 pixel area. LINE takes endpoints. BOX, FILL and ELLIPSE take x, y, width and height. TEXT takes x, baseline y and remaining text. COLOR accepts RED, GREEN, BLUE, YELLOW, CYAN, WHITE, PINK, BLACK or #RRGGBB. SHOW waits for an AID key. GRAPHKEY contains ENTER, PF3 or another received key. CLEAR resets shapes and color. The limit is 512 shapes per drawing. The interpreter reports invalid commands via RC 8.

## Mixed MVS execution

After IPL on the MVS guest try these commands, substituting the job IDs returned by SPAWN.

    SETCPU 2
    SETSLICE 64
    SPAWN PTHREAD 2
    D JOBS
    D JOB 1
    D JOB 2

The existing CP pool schedules independent jobs with private address spaces. SPAWN accepts PTHREAD, SHARED or MULTI and a count of 1–4. S PTHREAD starts one [mixed workload](MVS/PTHREAD.ASSEMBLE). It creates a thread, attaches a classic task, joins the worker and waits for a POST. Each job dispatches up to four virtual CPUs using JVM worker threads. D JOB shows task, pthread and peak CPU counts. CANCEL id requests cancellation.

These [TASK.mac](MVS/TASK.mac) interfaces model selected pthread semantics within the teaching supervisor. They are private guest calls, not IBM SVC assignments, a native POSIX ABI or separate operating-system processes.

| Macro | Service | Contract |
|---|---|---|
| PTCREATE label | 180 | R1 entry address, R0 inherited argument. Parent receives thread ID in R1 |
| PTJOIN register | 181 | Supply ID through the specified register. Block until exit and return the value in R0. R15 reports 3 for unknown ID, 22 for a repeated join or 35 for self-join |
| PTEXIT register | 182 | Return this value to the joiner and terminate the worker |
| PTSELF | 183 | Return the current task ID in R1 |
| PTLOCK key, PTUNLOCK key | 56, 48 | Share the same address-based resource locks as ENQ and DEQ |

Task registers and PSWs are private. Threads in a job share storage. Use a lock around compound updates. The supervisor detects a completely blocked queue. No pthread condition variables, signal model or POSIX fork/exec are provided.

## Controller

Start the host. At the operator console enter

    POWER ON
    IPL 249
    NET3270 START 3270
    NET3270 STATUS

For a fresh lab initialize PASSWORD MAIN locally. In another process run either command

    sh terminal.sh 127.0.0.1 3270
    java -jar ESA390-0.65.0.jar --terminal 127.0.0.1 3270

Only the JAR and Java 17+ are required on the terminal computer. The client opens no CP directory. The listener is off by default. NET3270 STOP closes all attached network sessions. Each connection receives a dedicated port. See RELEASE-0.51.md for the server range and session lifecycle. The client polls every 100 ms while idle. The server times out stalled input after 15 seconds. The client handles one guest window per process. Login, the command line, direct messages, panels and XEDIT share the server-side guest grid. Operator controls, host file selection and tape mounting belong on the trusted machine.

### Private LAN

Use trusted computers and accounts on a private network. The emulator assumes trusted guest programs and does not provide hostile multi-tenant isolation. Do not expose it on the public Internet. Use a dedicated host account and protect the state directory. Restrict the firewall to the terminal hosts. Plain TCP is limited to loopback. Off-loopback connections require mutual TLS and a second CP sign-on. Use different PKCS12 identities on the two machines, with each trust store restricted to the intended peer or a dedicated CA. The server certificate must include the exact DNS name or IP used by the terminal in its subject alternative names.

Configure standard JSSE settings in a private Java argument file on each computer. Use the local identity, trust store and passwords for that computer. Protect the file with chmod 600. Never distribute private keys with the JAR.

    -Djavax.net.ssl.keyStore=/private/identity.p12
    -Djavax.net.ssl.keyStorePassword=REPLACE_LOCALLY
    -Djavax.net.ssl.trustStore=/private/peers.p12
    -Djavax.net.ssl.trustStorePassword=REPLACE_LOCALLY

On the host run `java @host.args -jar ESA390-0.65.0.jar`, then POWER ON, IPL 249 and `NET3270 START 3270 192.168.1.20` using the host's actual interface address. From the client run `java @terminal.args -jar ESA390-0.65.0.jar --terminal 192.168.1.20 3270`. Set -Desa390.tls=true at both ends to require TLS on loopback too. Run `sh tools/test-tls.sh` to test that mode with a disposable test identity.

### Wire and printer contracts

This custom transport requires the included client. Standard TN3270 clients do not speak this protocol. The broker sends a port number and a Java writeUTF ticket. The client dials that port and returns the ticket using writeUTF before polling. Integers are signed 32-bit big endian. A poll sends -1. A key event sends a Java key code, UTF-16 code unit and two one-byte flags for Shift and Alt. Code 0 indicates typed text. The server returns zero for no change. Otherwise it sends the byte length and 3270 Erase/Write record, insert-mode byte, UTF-8 byte length and EDN vector of graphics commands or nil. Only display data crosses the output channel. Non-display cells are cleared before serialization.

PRINT3270 copies the text presentation space to PRT. QUERY PRT lists jobs. READ PRT retrieves a page. For assembler use the private CMS SVC 253 with R0 record length and R1 buffer address. It accepts a 3270 Write or Erase/Write, preserves the session printer buffer across writes and creates one 24 by 80 text page per call. R15 is zero on success. Graphics and colors do not appear in text output.

    PRINTME CSECT
            USING PRINTME,12
            LHI 0,7
            LA 1,DATA
            SVC 253
            SVC 246
    DATA    DC X'F5C2C8C5D3D3D6'
            END PRINTME

## ANSI C and GCC

[GCCMVS](https://gccmvs.sourceforge.net/) targets mainframe operating systems and depends on facilities such as PDPCLIB. The present guest does not provide that runtime. This release uses a host-installed GNU System/390 cross-compiler. It was tested with Debian s390x-linux-gnu-gcc-14 version 14.2. The compiler and its runtime are not bundled. On a Mac the executable must run on macOS, or the whole host can run in a Linux VM with the compiler installed. The Swing terminal can connect from the Mac.

    java -Desa390.cc=/usr/bin/s390x-linux-gnu-gcc-14 -jar ESA390-0.65.0.jar

The optional host cross-compiler is disabled by default. The built-in integer compiler works immediately. See [C on all three systems](C90.md). Enable it only for trusted source and accounts. It runs under the host account with a 15 second time limit. There is no shell command supplied by the guest. CC reads a CMS file of type C and replaces its generated output on the same disk. Keep separate copies of manually edited assembler. Source is limited to 65536 characters and preprocessing directives are disabled.

| CMS command | Result |
|---|---|
| CC SIMPLE A (GNU | GCC emits 31-bit System/390 GNU assembly as SIMPLE GNUASM A using C90, -m31, -march=z900 and IBM1047 string literals. This output is for an external GNU toolchain |
| CC CDEMO A | Compile using the built-in parser or a checked subset of GCC textual GIMPLE and validate the generated CDEMO ASSEMBLE A with the project assembler |
| CRUN CDEMO A | Assemble and execute CDEMO ASSEMBLE A. Return R15 as RC and the last guest response |

New labs include [CDEMO.C](CMS/CDEMO.C) on MAIN A. Existing users can transfer the sample as text. It sums 0 through 4 and calls DIAGDEMO. The expected RC is 10. For GNU output use a self-contained source such as `int main(void) { return 7; }`.

Guest output handles one int main(void), signed integer assignments, simple arithmetic, bit operations, comparisons, branches, loops and returns. The adapter injects declarations for two intrinsics. `rexx("DIAGDEMO")` generates an eight-byte-token CMS parameter list and SVC 202. `svc(246,0,0)` loads R0 and R1 and issues a literal supervisor call. Existing guest authorization still applies. These intrinsics do not constitute a complete libc. Arrays, pointers, additional functions, floating point, general headers and arbitrary GNU assembly are outside the executable guest subset. GCC's internal dump format can change between versions. Review generated assembly before using a new compiler version.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
