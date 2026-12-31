# Guest C library additions and ALGOL F library build

This is a supplemental build of ESA390 0.83.8. No state migration is required.
Keep the earlier installation and VM state separate. Use the same release JAR
for the server and its graphical clients.

## C runtime

The CMS, MVS and DOS/VSE C drivers share the same GuestC runtime. Calls operate
on guest addresses, with one byte per C character. They do not open a host shell
or grant host filesystem access. The C byte encoding remains distinct from the
terminal's EBCDIC page. The new functions are runtime entry points, not exported
native UNIX binaries.

| Header | Entry points | Use |
|---|---|---|
| string.h | strchr, strrchr, strstr, strpbrk | Return a pointer into the original string or null. A search for the terminator is valid. |
| string.h | strspn, strcspn, strnlen | Measure a prefix or stop at the specified byte limit. |
| string.h | strdup, strndup | Allocate a terminated copy. Check for null and release the result with free. |
| string.h | stpcpy, strncat | Copy and return the end pointer, or append at most n bytes and return the destination. Reserve space for the zero byte. |
| string.h | strtok, strtok_r | Split a writable buffer in place. Pass a separate char **save pointer to strtok_r for each independent traversal. |
| string.h | memchr, memccpy | Search bytes, or copy through a selected byte and return the next destination address. |
| strings.h | bcopy, bzero, bcmp | Copy source to destination, clear a range or compare bytes. bcopy takes the source first and supports overlap. |
| strings.h | index, rindex, ffs | Find first or last occurrence, or the one-based least significant set bit. ffs(0) is zero. |
| strings.h | strcasecmp, strncasecmp | Compare bytes ignoring ASCII letter case, optionally with a limit. |
| ctype.h | isascii, toascii, isblank | Check seven-bit range, mask to seven bits, or test space and tab. |
| stdlib.h | atol, labs, strtol, strtoul | Convert or take absolute values using 32-bit guest longs. Base zero recognizes octal and hexadecimal. |

The supported set mixes ISO C, POSIX and BSD functions. This is not a full
POSIX environment. The descriptor subset below is limited to guest streams. There is no UNIX shell or native filesystem access. Integer overflow in strtol and strtoul saturates without setting
errno. Invalid bases consume no input. Locale-specific collation, multibyte
text and arbitrary host libc calls are outside this subset.

Upload CMS/CUNIX.C as CUNIX C A on an unused test disk. Run:

    CC CUNIX A
    CRUN CUNIX A
    CC CUNIX A (CPP
    CRUN CUNIX A

Both runs should print UNIX OK and return zero. The same program is also
executed by the MVS and DOS/VSE test drivers.

## Runtime-only ALGOL F build

The existing guest runtime has 36 assembler members. ALGLIB EXEC builds just
these members and the IHIFSAIN TEXT library, independently of the compiler
phases. It uses the existing runtime and macros from guest/cmsbuild. The source of record for this delivery is the uploaded pair of L210 archives.
The [member comparison](guest/L210/MEMBERS.md) records 25 unchanged members
and 15 guest adaptations. All originals, including nested compressed macros,
remain available. The adaptations preserve the existing guest assembler and
CMS monitor interfaces. The runtime entry points are guest assembler, not
Java implementations of ALGOL arithmetic.

To regenerate into a new, empty location, use Python 3 and the patch utility:

    python3 guest/L210/recover.py /tmp/new-L210-source

The command refuses an existing destination, verifies archive hashes, expands
all 40 members, applies guest.patch without fuzzy matching and checks every
result against guest/cmsbuild. The original card images and the unmodified
archives are under guest/L210. Keep that directory separate from the
installation source directory to avoid duplicate member names.
 See ALGOL-832.md
for the limits of the port.

For a new disposable lab, install the guest sources with the VM stopped:

    sh install-compiler.sh /absolute/path/to/test-state

This command changes MAIN 193 in the named state. Check the path before use.
The command stages a replacement volume, preserves the original and refuses
conflicting sources. Use a fresh test state for the first build.

After starting the VM and logging on as MAIN, use empty staging space on B.
The target IHIFSAIN TEXT C must be absent.

    EXECLOAD ALGLIB EXEC C
    EXEC ALGLIB C B
    EXECDROP ALGLIB EXEC C

For a private build with read-only P as source, use empty A for staging
and B for the result.

    EXECLOAD ALGLIB EXEC P
    EXEC ALGLIB P B
    EXECDROP ALGLIB EXEC P

The EXEC always requests NEW. Existing targets cause an error. Earlier
successful staging steps may remain after a failure. The separate BUILD EXEC
also generates the compiler and already includes this runtime, so choose one
build path for any one set of target disks.

## Repeat the checks

    java -cp ESA390-0.83.8.jar:test:CICS/test clojure.main verification/unix838.clj
    sh verification/alglib838.sh

The ALGOL test builds on MAIN C, verifies deck count and duplicate refusal,
then exercises the newly assembled runtime with six long-precision cases,
three CMS programs and MVS dataset I/O. It does not claim exhaustive numerical
coverage or a verified build on every disk layout.

## Guest file descriptors

Use fcntl.h and unistd.h. The CMS driver recognizes a complete guest file ID
such as "EXAMPLE DATA A" or an assigned "DD:OUT". Use a scratch disk for the
CFDESC example. Test programs that create files must use unused targets.

    CC CFDESC A
    CRUN CFDESC A

The expected message is DESCRIPTORS OK. The example creates CNEW DATA A on
the test disk. A second run detects that file and returns 2.

* open supports O_RDONLY, O_WRONLY and O_RDWR. O_CREAT, O_TRUNC and O_APPEND
  are write options. Unknown bits and O_EXCL are rejected. Permission bits
  are not used. CP and CMS disk permissions remain authoritative.
* creat opens for writing with creation and truncation. It can replace data.
* read and write transfer byte counts. A zero read indicates end of file.
  A negative result signals an error. lseek accepts SEEK_SET, SEEK_CUR or
  SEEK_END and returns the new byte position.
* fsync publishes the guest buffer through the stream adapter. This does
  not imply a physical host disk barrier. close releases the descriptor.
* fileno obtains the descriptor corresponding to an existing FILE handle.
  isatty classifies console devices. The standard descriptors are 0, 1, 2.
* This interface is buffered and subject to existing stream limits. Avoid
  simultaneous writers to the same member. Binary CMS output uses the
  existing ESABIN1 format. Formatted members require text streams.
  MVS and VSE use station DD rules, not CMS disk paths. The descriptor
  round-trip test covers CMS. The portable string tests cover all three.

## Additional guest libraries

[File ports](guest/io/README.md) include a read-only CMS example and binary
round trips through CMS FILEDEF, MVS DD and DOS/VSE DLBL.
[Scheme 48 compatibility headers](guest/s48unix/README.md) include a small
guest implementation and the mapping file used with OBJECT MAP.

For basename, dirname, strlcpy, strlcat, strsep and strcasestr, transfer
guest/libc90 members to a fresh A disk. Use writable paths with basename
and dirname. Run the linked example with these commands.

    CC LIBC90 A (OBJECT
    CC UXTEST A (OBJECT
    CLINK UXAPP A UXTEST LIBC90
    CRUN UXAPP A

Use a separate scratch disk for UXCHECK since both examples name UXAPP.
The newly built guest/L210/built/IHIFSAIN.TEXT differs from the original
guest/algol library in IHIGPR assembly date and time fields only.
