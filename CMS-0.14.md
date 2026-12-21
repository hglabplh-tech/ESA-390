# CMS 0.14 · REXX and load modules

## A new lab in three commands

Use JDK 17 or newer and Clojure CLI in the extracted esa390 folder. The lab creator refuses existing directories. It creates a new CP directory and an FBA disk assigned to MAIN at 191. The CP directory records an absolute path, so create the lab in its intended location.

```sh
sh build-java.sh
clojure -M examples/cms_lab.clj cms-lab
sh start.sh cms-lab
```

Append --text for terminal operation. Start the machine and set an initial password of 12 to 512 characters at the hidden prompt. Omit PASSWORD on subsequent visits.

```text
POWER ON
IPL 249
PASSWORD MAIN
LOGIN MAIN
QUERY PROFILE
FILELIST A
EXEC HELLO
EXEC TOTAL 2 3 4
REXX COUNT 5
EXEC TEMPLATE
EXEC RECORDS
LOAD ANSWER
START *
GENMOD ANSWER
LOGOFF
LOGIN MAIN
ANSWER
ASSEMBLE DOT
LOAD DOT (START
```

HELLO prompts for a name. TOTAL returns 9 and COUNT returns 15. RECORDS writes two sample records starting at record 1 of SAMPLE DATA A. Use the fresh lab to avoid overwriting an existing file. ANSWER computes 42 in R2 and returns RC 0. DOT computes 10 in FPR0. See START.md for the processor console and CICS examples.

## Startup and language selection

Each successful CMS logon tries to access the user's own CPFS minidisk 191 as A. Blank, unformatted, unassigned and linked disks are never automatically formatted or used to start a profile. If available, PROFILE EXEC A runs once. Otherwise CMS/PROFILE.EXEC is the fallback. QUERY PROFILE returns language, RC and output or a startup error. Startup failures leave the session open for repair. Profiles execute with the user's own authority. MAIN may send operator commands, so protect its profile and import only trusted procedures.

EXEC name, name.EXEC and a bare on-disk command name find files of type EXEC. An initial slash-star comment selects REXX, otherwise the interpreter selects EXEC 2. REXX name or EXEC2 name explicitly selects the language. Accessed modes are searched alphabetically. TOTAL, COUNT, HELLO, PROFILE and RECORDS also have host fallback examples. CMS arguments arrive in one string. EXEC 2 receives positional words.

The trusted esa390.console command IMPORTEXEC WELCOME path/to/welcome.exec writes WELCOME EXEC A. IMPORTASM HELLO path/to/hello.asm writes HELLO ASSEMBLE A. IMPORTTEXT ANSWER examples/ANSWER.TEXT imports a raw binary deck. Use clojure -M -m esa390.console cms-lab instead of the processor console for imports. Only one host process may open a CP directory at a time. These import commands replace existing files of the same ID.

## REXX dialect

- PARSE sources include ARG, PULL, EXTERNAL, LINEIN, SOURCE, VERSION, NUMERIC, VAR and VALUE expression WITH. UPPER and LOWER transform source text. CASELESS changes delimiter comparison. ARG and PULL without PARSE uppercase their input.
- Templates accept words, skipped fields using a dot, literal strings, variable delimiters in parentheses, fixed columns, relative positions with plus or minus, positions with equals and variable positions. Commas separate argument templates. Only ARG supplies multiple strings. The Clojure adapter accepts a vector in :arguments for callers supplying separate arguments.
- PUSH adds to the front of the session input queue. QUEUE appends. PARSE PULL consumes queued text before requesting a line. EXTERNAL and LINEIN request direct input. In the Swing console a dialog collects input. In text mode input comes from standard input. SAY updates the 3270 model and the invoking console. No TN3270 network session is required.
- Simple and compound names, stem defaults, numeric indices, substituted tail variables, DROP and VALUE are available. INTERPRET evaluates clauses in the current variable and environment context. It has the authority of the current CMS user. It never directly invokes a host shell.
- ADDRESS CMS, ADDRESS CP, ADDRESS COMMAND, ADDRESS VALUE expression, temporary commands, ADDRESS() and bare ADDRESS are supported. CP prefixes commands with CP and uses the existing local command processor. COMMAND uses the same local dispatcher as CMS. Unsupported environments return RC -3.
- Conversion functions include X2D, D2X, C2X, X2C, C2D, D2C, X2B and B2X. Character conversions use Cp037. Without a width X2D('FF') gives 255. With a width X2D('FF',2) gives -1. D2X(-1,4) gives FFFF.
- Other functions include LENGTH, WORD, WORDS, SUBWORD, STRIP, SPACE, TRANSLATE, LOWER, UPPER, POS, LEFT, RIGHT, SUBSTR, REVERSE, ARG, QUEUED and selected DATATYPE tests. Use explicit || for concatenation without a blank.
- IF THEN with optional inline ELSE, DO loops, SIGNAL, EXIT, RETURN, SAY, CALL of built-in functions and assignments are supported. This is a project dialect. It has no complete IBM procedure, condition, numeric-context or external-function implementation. PARSE SOURCE and VERSION report the local interpreter. PARSE NUMERIC reports fixed defaults. Template behavior is covered by targeted tests, including a comparison of CMS/TEMPLATE.EXEC with Regina REXX 3.9.5. This is not a language conformance certification.

```rexx
/* REXX */
say 'Name and hex value, separated by a comma'
parse pull who ',' hex
v. = 0
i = 1
v.i = x2d(strip(hex))
interpret "say who v.1"
address CP 'QUERY USERID'
exit rc
```

## File services

Use CMS identifiers such as 'CLIENT DATA A' or 'CLIENT.DATA.A'. Mode defaults to A. Files are limited to accessed minidisks, including the existing read-only restrictions. LINEIN, LINEOUT, CHARIN, CHAROUT, LINES, CHARS and STREAM operate on CPFS text with newline-separated records. Positions start at 1. Data is text, not a byte-accurate CMS record format. Read positions belong to one invocation. Output defaults to append. STREAM supports status, CLOSE, RESET, OPEN, OPEN READ, OPEN WRITE, OPEN WRITE REPLACE, QUERY EXISTS and QUERY SIZE in the local model. Writes update CPFS immediately.

```rexx
/* REXX */
rows.0 = 2
rows.1 = '0001:Anna'
rows.2 = '0002:Max'
address CMS 'EXECIO * DISKW CLIENT DATA A 1 (STEM rows. FINIS'
if rc <> 0 then exit rc
'EXECIO * DISKR CLIENT DATA A (STEM result. FINIS'
do i = 1 to result.0
  parse var result.i key ':' customer
  say key customer
end
```

EXECIO takes a count or *, DISKR or DISKW, a CMS ID and an optional first record number. STEM and FINIS are implemented. Without STEM, data transfers to or from the session queue. RC 2 indicates a short read. This subset does not implement every IBM EXECIO option or arbitrary host files.

## Assembler, loader and MODULE

| Command | Effect |
|---|---|
| ASSEMBLE name | Assemble name ASSEMBLE into name TEXT A using the project assembler |
| LOAD name [more names] | Link one or more TEXT decks into the session at zero |
| LOAD name (START | Load and immediately execute |
| START or START * | Start at the default entry |
| START symbol [words] | Use a known section or ENTRY symbol |
| GENMOD [name [mode]] | Save the linked load image, default name from LOAD and mode A |
| MODUL name or MODULE name | If name TEXT exists, load it first. Otherwise save the current load under that name |
| LOADMOD name | Load a saved MODULE without executing |
| RUN name | Search EXEC, MODULE and TEXT in order and execute |
| name | Invoke an on-disk EXEC or MODULE when no built-in command takes priority |

START RDR, START PUN and START PRT retain their spool meanings. SVC 246 or a conventional return through R14 stops the program. R1 points at a fenced eight-byte token list, R14 at the return boundary and R15 at the entry address. Set R15 to the desired return code before returning. START uses current session storage. LOADMOD restores the saved program bytes. GENMOD saves the linked original, excluding runtime changes.

The input format is the project's classic 80-byte ESD, TXT, RLD and END deck. The loader supports multiple aligned sections, entry names, external references, common sections, weak references and uncompressed eight-byte RLD items. No GOFF, compressed RLD, DXD/Q or IBM MODULE binary compatibility is promised. CPFS stores the TEXT bytes in a Base64 envelope and absolute MODULE images as ESAMOD1. LOAD validates record lengths, section bounds, symbol resolution, overlap and the entry instruction. The on-demand decoder fetches instructions from storage, so code and data can be interleaved. Encoding round trips cover all 432 catalog entries, including alternative spellings. External machine instructions still need their providers as described in EXECUTION.md. A decode test does not imply execution of every opcode.

Run clojure -M -m esa390.core-test for all regression tests. The loader and decoder are in src/esa390/cms/module.clj and decode.clj. The language modules are in src/esa390/rexx. The assembler loop dispatches REXX clauses through private SVC 236 to Clojure. EXEC 2 retains its assembler opcode path.

Further reading: [IBM REXX/VM Reference](https://www.ibm.com/support/pages/zvm/library/720pdfs/72631401.pdf), [LOAD](https://www.ibm.com/docs/en/zvm/7.2.0?topic=commands-load), [GENMOD](https://www.ibm.com/docs/en/zvm/7.2.0?topic=commands-genmod) and [RUN](https://www.ibm.com/docs/en/zvm/7.2.0?topic=commands-run).

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
