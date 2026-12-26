# C90 command arguments and REXX returns · 0.81.2

## Start with the argument vector

Copy each required CMS file to disk A. For example, store CMS/ARGSHOW.C as
ARGSHOW C A. A new executable does not replace existing disk files.
Use a scratch disk or choose unused names. CC replaces the ASSEMBLE member.

    CC ARGSHOW A
    CRUN ARGSHOW A "New York" "" 0007

Expected output:

    0=[ARGSHOW]
    1=[New York]
    2=[]
    3=[0007]

The program name occupies slot zero. CMS consumes the mode A before
tokenization. TSO uses the load member as slot zero, for example
CRUN ARGS.ASM Hello. Double quotes group spaces and preserve an empty
argument. Quotes are removed. A missing closing quote stops the launch.
There is no shell expansion or escape syntax. Terminal CAPS can change
case before CRUN sees the line.

GuestC allocates a four-byte pointer per entry, a final null pointer and
writable, zero-terminated strings. The pointer after the last string is
argv[argc]. Both char **argv and char *argv[] work. A main(void) program
ignores the supplied words. Assembler calls retain their scalar argument ABI.
This change covers foreground CMS and TSO CRUN. DOS/VSE phases and batch
job parameters do not acquire a command vector.

## Choose a command source

| CMS source | Compile and try | What to observe |
|---|---|---|
| ARGSHOW.C | CC ARGSHOW A then CRUN ARGSHOW A | Only slot zero is printed. |
| ARGCMD.C | CC ARGCMD A then CRUN ARGCMD A -cp -v -n "QUERY USERID" | The quoted command is one argument. Options precede it. |
| READCMD.C | CC READCMD A then CRUN READCMD A -cp | Type QUERY USERID when prompted. fgets reads one console line. |
| ARGCMD.EXEC | EXEC ARGCMD -cp QUERY USERID | PARSE ARG keeps the command tail together. |
| IOQUERY.EXEC | EXEC IOQUERY | EXECIO captures CP lines in REPLY. |
| IOQUERY.C | CC IOQUERY A then CRUN IOQUERY A | Install IOQUERY EXEC A too. C reads the captured reply. |
| RXSUM.EXEC | EXEC RXSUM 7 5 | Internal CALL sets RESULT to 12. |

Use lowercase options. The C command examples accept -mvs inside TSO.
A failed command may still return diagnostics. RC 34 means the result
did not fit after execution. Retrying can repeat a state change.

## Pass data both ways

Install RXCALL C A and RXPAIR EXEC A together.

    CC RXCALL A
    CRUN RXCALL A 0007 "New York"

    RC=0 COUNT=2
    0007
    New York

RXCALL joins the first field and the remaining text into one REXX
argument. RXPAIR splits it with PARSE ARG. Use a single word for the
first field. REXX variables contain strings, so 0007 retains its zeroes.
ITEMS.0 is a count. ITEMS.1 maps to items[0] in C. Save return_count()
immediately because the next panel, command or stem call can replace it.
EXIT supplies the status independently. Compare STEMCALL.C and RETVAL.EXEC
for an intentional warning with valid data. With one missing argument
RXCALL returns 8 before invoking REXX.

For the implementation follow command-words and service in cdevices.clj,
runCommand and commandArguments in GuestC.java, and run-script in cp.clj.
The guest-command-c integration test executes these lessons in a temporary
guest installation. See C-COMMANDS.md and EXECIO.md for transfer limits.

[Documentation index](DOCUMENTATION.md) · [Build guide](BUILD.md)
