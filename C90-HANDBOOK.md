# ESA/390 ANSI C90 compiler handbook

**Release 0.83.8** · [Installation](README-0.83.8.md) · [Test evidence](verification/ESA838.txt)

See [UNIX-like functions and descriptors](UNIX-ALGOL-838.md), [logical I/O ports](guest/io/README.md) and [Scheme 48 guest compatibility](guest/s48unix/README.md) for additional libraries. The compiler remains a C90 subset.

The built-in compiler accepts a subset of ANSI C90. It works independently of Scheme 48. Keep the matching runtime directory beside the JAR. A host C compiler is optional for ordinary guest work. Use an empty work disk for these tutorials. Always check the return code before running, because an older listing can survive a failed compile.

## First five minutes

1. Transfer [CVAR837.C](CMS/CVAR837.C) as CVAR837 C A, preserving case and full records.
2. Enter CC CVAR837 A. If RC is zero, enter TYPE CVAR837 ASSEMBLE A. Find CSOURCE and SVC 254.
3. Enter CRUN CVAR837 A. The program writes 42 to the console and returns zero.
4. For a reusable library, follow the COUNTER example below. For batch processing, use the two jobs in the next section.

## From C source to execution

Keep runtime/ beside the JAR. Scheme 48 is optional. CC reads a C member. For example, CC CVAR837 A produces CVAR837 ASSEMBLE A. Inspect it with TYPE CVAR837 ASSEMBLE A. CRUN CVAR837 A executes the program. Expect 42 and RC 0.

| CMS option or stage | Result |
|---|---|
| CC name A (CPP | I member with preprocessed source |
| CC name A (OBJECT | COBJ, a checked ESA-C1 unit for CLINK |
| CLINK output A unit1 unit2 | Linked ASSEMBLE member |
| CC name A | Guest ASSEMBLE source |
| CC name A (GNU | GNUASM via the external compiler route |
| ASSEMBLE | Assembler processing produces TEXT object code for the loader |

Simple programs can lower directly to guest instructions. The general checked path emits a launcher with a length-prefixed UTF-8 payload. Register 1 points to CSOURCE. SVC 254 executes the payload through the ESA runtime. The exit SVC is 246 on CMS, 3 on MVS and 14 on VSE. Assembling this launcher does not translate each C statement to machine instructions. COBJ is specific to this toolchain.

The [MVS job](examples/c90-batch/CVARMVS.JCL) uses PGM=CC with inline SYSIN and PGM=CRUN. The [VSE job](examples/c90-batch/CVARVSE.JCL) needs [CVAR837.C](CMS/CVAR837.C) in the source library and runs CC, LNKEDT and the phase. Both examples print 42. Run verification/batch837.clj with the packaged JAR and test directories to repeat the station checks.

## Reading the generated program

The short integer backend generates actual instructions for the operations it recognizes. The general backend checks the C program and emits a guest entry point plus embedded data. A shortened CMS listing for the second path follows.

    LA 1,CSOURCE
    SVC 254
    SVC 246

The data at CSOURCE holds a length and encoded payload. The runtime reads it from guest memory. The last instruction here is the CMS exit. CRUN reads the ASSEMBLE member and executes through the guest assembler. There is no need to create a persistent TEXT file for CRUN. For the explicit TEXT route see the CHALLO tutorial below. R15 supplies the program status.

## Diagnosing problems

| Symptom | First check |
|---|---|
| Java cannot find org.anarres.cpp.Preprocessor | Restore runtime/cpp beside the original root JAR. |
| Header missing | Inspect the I member and check the H member, disk mode and optional map. |
| CLINK rejects input | Use COBJ from the matching compiler. List each unit once. Check extern declarations and provide one definition. |
| Old output appears | Verify the CC return code and the selected file mode. RUN may find a same-named EXEC first. |
| Batch runs differently | Check SYSIN or the source member, target services, phase name and individual step codes. |
| Program links but fails | Check array bounds, object lifetime, memory limits and available runtime services. |

Run sh regression837.sh compiler from the project root for the three guest examples, expected rejection tests and numeric checks. This uses disposable volumes. The optional GNU route is outside this regression.

## Hands-on guide for all three guests

## CMS console output

Use [CHALLO C](CMS/CHALLO.C) or enter these commands in CMS.
The example deliberately leaves out the final newline.

    WRITE CHALLO C A int main(void){printf("%s","Hallo");return 0;}
    CC CHALLO A
    ASSEMBLE CHALLO
    LOAD CHALLO
    START

LOAD only prepares the program and reports RC 0 on success. START prints

    Hallo
    RC 0

You can also use RUN CHALLO or LOAD CHALLO (START after assembly.
CRUN CHALLO A uses the ASSEMBLE file directly. RUN searches EXEC,
MODULE and TEXT in that order. The sample HELLO EXEC can hide HELLO TEXT.
Use LOAD CHALLO (START to select the assembled deck explicitly.

The status comes from register 15 for machine programs. Both return 0
and exit(0) give RC 0. Returning -1 gives RC -1. A REXX script can use
SAY 'Hallo' followed by EXIT 0 for the same display. Console formatting
keeps CPU details available to callers of the CP API. The regression
test is [c_console_test.clj](test/esa390/c_console_test.clj).

## Choose a compiler

| Mode | Input and output |
|---|---|
| Built-in CC | Generates guest assembler via direct integer instructions or a checked SVC 254 launcher |
| CC with the esa390.cc property | Host System/390 GCC in C90 mode. Its textual GIMPLE is lowered to the same restricted guest assembly |
| CC with the (GNU option | Requires the GCC property. Emits a separate native GNU assembly listing. CRUN cannot execute this format |

The original direct integer instruction backend supports one int main(void), int variables, signed decimal constants, assignment, parentheses, addition, subtraction, multiplication, bitwise AND, OR and XOR, simple comparisons in if/else, while and for, postfix increment and decrement as statements, return, rexx and svc. Declare variables once per function. Use explicit initializers. A for loop requires an initial assignment, a comparison and an update. Use block comments. For pointers, arrays, integer division, named functions and the supported C library, CC uses the checked runtime described in the [device guide](C-DEVICES.md). Neither backend provides full ANSI conformance. Programs must fit the teaching assembler's addressing limits. Review the generated source for nontrivial inputs.

## CMS

A fresh MAIN disk contains [CALLC C](CMS/CALLC.C), [CMSG EXEC](CMS/CMSG.EXEC), [CBUILD JCL](VSE/CBUILD.JCL) and [CBATCH JCL](MVS/CBATCH.JCL). Transfer them as text to an existing A disk under those names. Source files are not installed over user files at startup.

    CC CALLC A
    TYPE CALLC ASSEMBLE A
    CRUN CALLC A

CALLC computes a sum, validates it and calls CMSG. Look for REXX called from C and RC 0. The independent [CDEMO C](CMS/CDEMO.C) example deliberately returns 10. CC replaces the matching ASSEMBLE file on the same disk. CRUN uses the current assembler file. A failed compilation can leave an older output in place.

## MVS TSO

From an active TSO session, create two private data sets and compile into a third. Use the ISPF editor for longer programs. Preserve lowercase C keywords.

    ALLOC CMSG.EXEC
    WRITE CMSG.EXEC /* REXX */ say 'REXX called from C'; exit 0
    ALLOC MAIN.C
    WRITE MAIN.C int main(void) { return rexx("CMSG"); }
    CC MAIN.C MAIN.ASM
    BROWSE MAIN.ASM
    CRUN MAIN.ASM

CC validates the output before writing it. The output name must differ from the input. The output is created if absent and replaced if present. CRUN uses the MVS assembler dispatcher and reports the job return code and output. A REXX member is resolved from the current TSO profile, for example CMSG.EXEC.

### MVS batch

With MVSG signed on, booted and MAIN authorized as sender, submit the [sample](MVS/CBATCH.JCL) from CMS.

    SUBMIT CBATCH JCL A TO MVSG

On the MVS console enter D JOBS and D JOB followed by the returned job ID. PGM=CC reads SYSIN and optionally sends assembler to SYSLIN. PGM=CRUN uses the most recent compilation within the same job. REXX source comes from a DD with the requested name on the CRUN step. For example CMSG is supplied by //CMSG DD *.

## DOS/VSE

In the VSE console create local members and run the compiler. CSOURCE and CEXEC each replace one member with the supplied text. For multiline input, use the CMS submission route.

    CEXEC CMSG /* REXX */ say 'REXX called from C'; exit 0
    CSOURCE CALLC int main(void) { return rexx("CMSG"); }
    CC CALLC
    CLIST CALLC
    RUN CALLC

CC invokes the compiler, builds an object deck and invokes LNKEDT. CLIST CALLC C displays C source, CLIST CALLC ASSEMBLE shows the generated assembly, and CLIST CMSG EXEC shows the stored script. RUN and CRUN execute the installed phase. The linked phase retains its own copy of referenced scripts. Recompile after changing CEXEC. A failed build leaves the last installed phase intact. Source, listing and installed phases persist in CP state.

### VSE batch from CMS

Install the VSE guest and authorize MAIN following [VSE setup](VSE/README.md). Submit the sample from CMS.

    SUBMIT CBUILD JCL A TO VSE
    RECEIVE VSE

The job executes these steps

    // JOB CBUILD
    // EXEC CC,SOURCE=CALLC
    // EXEC LNKEDT,PHASE=CALLC
    // EXEC CALLC
    /&

The station reads CALLC C and referenced EXEC files from the submitting disk. A successful job installs the phase in VSE. To install a program that deliberately returns a nonzero value, omit the last execution step and run the installed phase separately. A job that fails does not publish its staged library.

## Runtime interfaces
 
See [Command arguments](ARGUMENTS.md) for CRUN, writable argv strings and the checked runtime version of rexx_stem.


| C expression | Guest behavior |
|---|---|
| return n | Load R15. Terminate through CMS SVC 246, MVS SVC 3 or VSE SVC 14 |
| svc(number, r0, r1) | Load R0 and R1, issue a literal service number 0–255 and read R15 if the service returns. Guest authorization and each system's own SVC table apply |
| rexx("CMSG") | Invoke a named script with an eight-byte-token parameter list. Use CMS SVC 202 or the private MVS/VSE SVC 203. Return the script RC |

The legacy integer backend uses a literal REXX string. Arguments are uppercased and limited to eight characters per word. CMS uses its existing EXEC environment. MVS and VSE use a restricted noninteractive interpreter supporting computation, argument parsing, SAY and EXIT. Batch scripts have no CP command authority. Their SAY output appears in the job output. This adapter does not provide the IBM Language Environment ABI.

## Optional native compiler

The [release guide](EXTENSIONS.md) describes the host dependency and security boundary. For example on Linux with a compatible System/390 GCC 14 installation

    java -Desa390.cc=/usr/bin/s390x-linux-gnu-gcc-14 -jar ESA390-0.65.0.jar

Use a self-contained source such as int main(void) { return 7; } for native output. The guest intrinsics do not link in GNU mode.

| Environment | Command | Read output |
|---|---|---|
| CMS | CC SIMPLE A (GNU | TYPE SIMPLE GNUASM A |
| MVS TSO | CC SIMPLE.C SIMPLE.GNUASM (GNU | BROWSE SIMPLE.GNUASM |
| VSE | CC SIMPLE (GNU | CLIST SIMPLE GNUASM |

GCC is installed separately on the host. The Java-only frontend remains available by starting without the property. The compiler option is configured at launch, never by a guest command.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)




The checked C implementation parses a teaching subset of C90. It emits a System/390 entry stub and an embedded program for SVC 254. CRUN executes that program in the checked guest runtime. The small direct integer backend is still available for the source forms it supports. The optional GNU path is separate and retains its previous restrictions. COBJ is local to this compiler and cannot be loaded as IBM TEXT, ELF or a native load module.

### Compile one CMS member

For CNUM835 C A issue the following.

    CC CNUM835 A
    CRUN CNUM835 A

The numerical test reads the exact bytes of floating values through unions. Expected output follows.

    4 4 4 8 4
    0.125 1.2500

For CTAB835 C A, run CC CTAB835 A followed by CRUN CTAB835 A. It calls a static array of two function pointers. The computed result is 10.

### Compile a library and link an application

Copy CFUN835.H, CLIB835.C and CMAIN835.C to A as H and C members. Preserve letter case and line boundaries. Use variable-length text records long enough for the longest line. Check that the generated I, COBJ and ASSEMBLE names are free. Successful commands can replace those generated members.

    CC CMAIN835 A (CPP
    TYPE CMAIN835 I A
    CC CLIB835 A (OBJECT
    CC CMAIN835 A (OBJECT
    CLINK DEMO835 A CMAIN835 CLIB835
    CRUN DEMO835 A

Expect 12 1 and RC 0. The main program passes a function address to the library. Two different static objects named bias have separate values. Both units access the same external variable total. Case 3 deliberately falls through to default. The branch to complete skips the error return.

| CMS command | Input | Result |
|---|---|---|
| CC name mode | name C mode | name ASSEMBLE mode |
| CC name mode (CPP | name C mode | name I mode, expanded source |
| CC name mode (OBJECT | name C mode | name COBJ mode, validated token unit |
| CLINK output mode unit ... | 1–64 COBJ members on that mode | output ASSEMBLE mode |
| CRUN output mode | output ASSEMBLE mode | Program output and return code |

The explicit CLINK command and the H member resolver belong to CMS. The checked runtime and the single-source compiler are shared with MVS and VSE. Their job input, source and storage limits remain independent. They do not automatically open CMS A to resolve headers.

## Header processing

A quoted include such as `#include "cfun835.h"` requests CFUN835 H on the source disk. Use a simple CMS member basename of one to eight characters. No parent paths, host filesystem or search across unrelated disks. A macro can compute an include name within these limits. Use conventional include guards. Preserve each directive on its own physical record unless using a backslash continuation. Recompile dependent COBJ members after changing a header.

The preprocessor supports object and function macros, conditional groups, nested headers, stringification and token pasting through JCPP. Predefined __STDC__ and __ESA390__ have value 1. The virtual stdio, stdlib, stddef, string, esa390, pthread, semaphore and mvsipc headers select existing guest functions and types. limits.h and float.h expose selected machine constants. math.h and errno.h are accepted header names. An accepted header alone does not provide an entire C library. Use the actual functions in [C devices](C-DEVICES.md).

The build includes JCPP 1.4.14 and SLF4J 1.7.36 in runtime/cpp with licence material. The Java worker runs with a 96 MiB heap cap, a 20-second timeout and a bounded header request loop. The parent resolves guest header names. The worker uses a virtual include filesystem. The compiler does not execute a shell command derived from C input.

## Control flow

- Use if/else, while, for and do/while with break and continue. A continue inside a switch nested in a loop targets the loop.
- Case labels accept integer constant expressions. The selector is evaluated once. Successive cases fall through until break, goto or return. Duplicate values and duplicate defaults are rejected.
- Labels are local to each function. Both forward and backward goto are supported with lexical scope unwinding. Avoid jumps across local declarations or their initialization. Allocation of a local occurs at its declaration.
- The comma operator is available in control expressions. Keep function argument separators distinct from a comma expression by using parentheses.
- The checked runtime retains its step, depth, time, storage and cancellation limits. An unlimited interpreter loop needs a separate execution policy.

## Function pointers and COBJ

    typedef int (*Transform)(int);
    int triple(int x) { return 3 * x; }
    int apply(Transform f, int x) { return (*f)(x); }
    int main(void) {
        Transform p = &triple;
        return apply(p, 14) == 42 ? 0 : 1;
    }

Both p(x) and (*p)(x) work. An entry is an index in the current linked program. It is not a host address and cannot be carried across separate program loads. Indirect calls check the signature against the target entry. Use declared callback types consistently. Avoid casts between data and function pointers.

CC (OBJECT checks a translation unit without requiring main and defers external resolution. It saves the preprocessed token stream with a unit identifier and renames file-static names using the unit name. CLINK reads those units, reparses the combined program, checks definitions, prototypes and calls and requires main. The generated ASSEMBLE is published only after validation. The tests confirm the previous output survives missing or duplicate definitions.

Use distinct external names and matching prototypes in a common H file. Repeated scalar typedefs of the same type are supported. Link units defining initialized globals before units that need them during initialization. This is a source-level linker. Avoid mixing a static identifier with an unrelated field or tag of the same spelling in one unit. Full independent tag namespaces, qualified type compatibility, tentative definitions, weak symbols and IBM binder relocation are outside this implementation. Some invalid data references are detected only on execution.

## Numeric storage and conversion

| Guest C type | Guest bytes | Representation |
|---|---:|---|
| char, unsigned char | 1 | Unsigned byte |
| signed char | 1 | Signed byte |
| short, unsigned short | 2 | Big-endian halfword |
| int, long | 4 | Signed big-endian fullword |
| unsigned int, unsigned long | 4 | Unsigned fullword including logical shifts and unsigned comparisons |
| Data pointer | 4 | Checked guest address in the selected address region |
| Function pointer | 4 | Program-local entry index |
| float | 4 | IBM short HFP, 24 fraction bits |
| double | 8 | IBM long HFP, 56 fraction bits |
| long double | — | Rejected. No silent reduction to double |

The guest follows the [IBM ILP32 size model](https://www.ibm.com/docs/en/ent-metalc-zos/3.1.0?topic=environments-ilp32-lp64-data-models-data-type-sizes) for int, long and pointers. On the tested Linux x86-64 build host GCC reports 4, 8 and 8 bytes respectively. Java long is 64 bits. It would be the wrong guest long. The host GCC floating radix is two. The guest HFP radix is sixteen. Do not copy native IEEE bytes into guest HFP fields.

CReal normalizes HFP fractions using decimal arithmetic and rounds to nearest even. It does not convert through Java double. It handles addition, subtraction, multiplication, division, comparison, truth testing, casts, storage, argument passing and return values. Decimal division uses a 34-digit intermediate. Underflow becomes zero and overflow signals an error. Format output accepts f, e, E, g and G including precision. This is not an instruction-by-instruction model of every 390 rounding mode, exception flag or guard digit. Floating scanf, a complete libm and extended precision remain outside this release.

Examples in hexadecimal guest byte order

    1.0f     41100000
    -1.0      C110000000000000

The numerical regression compares 83 encodings per width to the emulator's independent EH and DH encoders in R4 mode. CNUM835 also checks an aligned structure, byte widths and real function calls. These cases do not establish exhaustive arithmetic conformance.

## Size and compatibility

The checked path accepts a source or combined payload up to 2 MiB. Preprocessor output and COBJ serialization also have bounds. Disk capacity, record length and runtime memory can reduce the usable size. Sources above 65,536 bytes use compressed CZ1 payloads when that reduces size. Older plain listings remain readable. The separate GNU compiler driver is unchanged.



## Calls, initialization and control transfers

Upload [CVAR837.C](CMS/CVAR837.C) as CVAR837 C A and enter

    CC CVAR837 A
    CRUN CVAR837 A

Expected output is 42 with RC 0. The sample reads a variable number of promoted integer arguments and a promoted floating argument. It checks a static local on the second call and the zero-filled tail of a nested initializer.

    int sum(int n, ...) {
        int total = 0;
        va_list ap;
        va_start(ap, n);
        while (n--) total += va_arg(ap, int);
        va_end(ap);
        return total;
    }

Include stdarg.h. Read char and short arguments as int and float arguments as double. The runtime keeps argument values per invocation and checks for exhausted argument lists. Use va_end before returning. User-defined variadic functions must have at least one named argument. The runtime does not reproduce a native stack layout, validate every promoted type or fully implement va_list copying.

With setjmp.h use a standalone controlling expression such as if (setjmp(env) == 0). The target block must still be active. A longjmp value of zero resumes with one. The implementation resumes at statement granularity. Avoid side effects around a checkpoint, multiple checkpoints in one expression and jumps into loops or exited scopes. Signal masks and asynchronous signal delivery are unavailable. The virtual signal and time headers provide limited declarations only.

Use explicit nested braces for aggregate initialization. Omitted elements are zeroed. The first union member is initialized. Brace elision for nested objects, general multidimensional declarators, complex qualifier rules, arbitrary aggregate arguments and returns, variable-length arrays, extended floating precision and complete C library support remain outside the checked subset.

## Header lookup on CMS

    CC member A (CPP MAP
    CC member A (OBJECT MAP

The optional MAP operand reads CHEADERS MAP A. CPP writes an I listing and OBJECT writes a COBJ. Each record is either a virtual header name and an existing H member, or a source member, DEFINE, macro name and decimal integer.

    example-long-name.h EXAMPLE
    lib/detail.h DETAIL
    MYUNIT DEFINE FEATURE 1

Aliases are case-sensitive. Targets are uppercase CMS names of up to eight characters. Built-in headers take precedence. No filesystem search, parent directory traversal or arbitrary command is permitted. The worker caches the text per request while preprocessing each inclusion under the current macro definitions. Its time budget is 120 seconds. Source, expansion and linked payload limits are 2 MiB. CMS record and disk limits also apply.

## Link and inspect a guest assembler routine

Copy [CABI837.C](CMS/CABI837.C), [CDAT837.C](CMS/CDAT837.C) and [ADD837.ASSEMBLE](CMS/ADD837.ASSEMBLE) to a scratch A disk.

    CC CABI837 A (OBJECT
    CC CDAT837 A (OBJECT
    CLINK CHECK837 A CABI837 CDAT837 ASM=ADD837:2 (MAP
    CLINK CHECK837 A CABI837 CDAT837 ASM=ADD837:2
    CRUN CHECK837 A

The final output is 42 and RC 0. MAP validates and displays the link only. ENTRY rows give one-based function indices within this program. DATA rows give the element width in bytes. Neither is a permanent host address. Link again without MAP to publish the program.

ADD837 is declared extern int ADD837(int,int). The assembler input is captured at link time. A generated adapter invokes the checked guest assembler bridge. Only names beginning with an uppercase letter and containing up to eight uppercase letters or digits are accepted. Pass zero to sixteen int arguments and return an int. A bridge error aborts the call. Do not pass guest pointers, structs or floating values through this binding.

| Register | Meaning |
| --- | --- |
| R0 | Number of argument words |
| R1 | Pointer list, high bit on the last address, zero for no arguments |
| R13 | Save area |
| R14 | Return address, use BR 14 |
| R15 | Entry address on arrival and signed result on return |

The helper runs in a separate guest arena with the existing instruction allowlist and execution limit. Argument words are copied. COBJ retains tokens and a unit prefix for private symbols. Private tags are qualified unless reachable from an exported signature. The runtime allocates global storage before evaluating initializers, so a pointer may refer to a later unit. Link order still determines initializer evaluation order. Repeated public layout definitions, local names shadowing external references, tentative definitions and tag compatibility have limitations. There is no general ELF, ESD/RLD or load-module relocation here. Use the checked executable only with its matching runtime.

## Reusing this compiler in another CMS project

Start with two source units and one shared header. Put the declarations used by both units in the header. Keep file-private functions static. Use the same prototypes on every disk. Choose a work disk with unique filenames before compiling.

### COUNTER H A

```c
#ifndef COUNTER_H
#define COUNTER_H
int increment(int amount);
#endif
```

### COUNTER C A

```c
#include "counter.h"

int increment(int amount)
{
    static int value = 0;
    value += amount;
    return value;
}
```

### CLIENT C A

```c
#include <stdio.h>
#include "counter.h"

int main(void)
{
    int first = increment(40);
    int second = increment(2);
    printf("%d %d\n", first, second);
    return second == 42 ? 0 : 1;
}
```

### MAKECTR EXEC A

```rexx
/* REXX */
address CMS
'CC COUNTER A (OBJECT'
if rc <> 0 then exit rc
'CC CLIENT A (OBJECT'
if rc <> 0 then exit rc
'CLINK DEMOCTR A CLIENT COUNTER'
if rc <> 0 then exit rc
'CRUN DEMOCTR A'
exit rc
```

The two calls share the static counter within one invocation. Expected output is 40 42 and RC 0. Start a fresh CRUN and the counter starts at zero. Recompile both units if the shared header changes. Relink after replacing either object. A failed link preserves the previous executable, so the build script must stop immediately on failure.

### Storage rules for portable code

| Type | Guest bytes | Practical consequence |
| --- | ---: | --- |
| char | 1 | Plain char is unsigned. Use signed char for negative values. |
| short | 2 | Stored in big-endian byte order. |
| int | 4 | Signed fullword. |
| long | 4 | Distinct from int for prototype matching, including function returns. |
| unsigned int, unsigned long | 4 | Use unsigned values for logical right shifts. |
| Data pointer | 4 | A checked guest address. Do not retain it outside the loaded program. |
| Function pointer | 4 | A program-local entry number. Rebuild callback tables after linking. |
| float | 4 | Short IBM HFP. |
| double | 8 | Long IBM HFP. |
| long double | unsupported | Extended precision is rejected. |

Do not serialize native pointers or dump host structs as guest records. Convert floating values explicitly when interchanging IEEE data. Keep binary streams separate from CMS console text. Prefer explicit field serialization for persistent formats.

### Using the compiler outside this project

The checked backend needs the ESA runtime. The COBJ and ASSEMBLE files depend on the guest loader and SVC 254. For a conventional ISO C project reuse the C and H files. Replace the CMS build commands with the host compiler and linker, and isolate guest services behind small wrappers. To cross-check the example save the two C files and header in ordinary lowercase files and run

```sh
cc -std=c90 -pedantic-errors -Wall -Wextra client.c counter.c -o democtr
./democtr
```

The assembly binding option, CMS file IDs, REXX and guest services are ESA extensions. Keep those in platform-specific modules. For embedding the compiler in another ESA project, the integration points are GuestC.java for COBJ and execution, CPreprocessor.java for bounded virtual headers, c90.clj for listing generation, cp.clj for CMS file handling and cdevices.clj for the assembler gateway. Use the packaged JAR for this dependency set.

## Complete worked listings

These listings are copied from the tested CMS members for offline reading.

### CVAR837.C

```c
/* C90-837.md - automatic state and nonlocal return */
#include <stdarg.h>
#include <setjmp.h>
#include <ctype.h>
#include <stdio.h>
jmp_buf env;
struct item { int n; int values[2]; };
int sum(int n, ...) {
    va_list ap;
    int i, total=0;
    va_start(ap,n);
    for(i=0;i<n;++i)total+=va_arg(ap,int);
    va_end(ap);
    return total;
}
double first(int n, ...) {
    va_list list;
    double d;
    va_start(list,n);
    d=va_arg(list,double);
    va_end(list);
    return d;
}
int step(void){static int count=0;return ++count;}
void stop(void){longjmp(env,0);}
int main(void){
    struct item data[2]={{2,{12,30}},{1,{6}}};
    typedef int result_t;
    result_t rc;
    rc=setjmp(env);
    if(!rc)stop();
    if(rc!=1||data[1].values[1]!=0)return 1;
    if(step()!=1||step()!=2)return 2;
    if(!isdigit('7')||toupper('a')!='A')return 3;
    if(first(1,1.25f)!=1.25)return 4;
    printf("%d\n",sum(2,data[0].values[0],data[0].values[1]));
    return 0;
}
```

### CABI837.C

```c
/* C90-837.md - explicit assembler binding and forward data relocation */
#include <stdio.h>
extern int ADD837(int,int);
extern int value;
int *p=&value;
struct private_tag {int count;};
int main(void){
    int result=ADD837(*p,2);
    printf("%d\n",result);
    return result!=42;
}
```

### CDAT837.C

```c
/* C90-837.md - same private tag, independent layout */
struct private_tag {char pad[3];};
int value=40;
```

### ADD837.ASSEMBLE

```asm
ADD837 CSECT
 L 15,0(1)
 L 15,0(15)
 L 1,4(1)
 A 15,0(1)
 BR 14
 END ADD837
```


## Implementation and related manuals

| Component | Purpose |
|---|---|
| [CMS command processor](src/esa390/cp.clj) | CC, CLINK, file selection and CRUN |
| [Code generator](src/esa390/c90.clj) | Backend selection, target exit and payload |
| [Preprocessor](java/esa390/c/CPreprocessor.java) | Directives and virtual headers |
| [Checked C engine](java/esa390/c/GuestC.java) | COBJ, declarations, linkage and execution |
| [MVS station](src/esa390/mvs/station.clj) | Job steps and spool output |
| [VSE batch](src/esa390/vse/batch.clj) | Phase generation and execution |

For guest services see [streams and devices](C-DEVICES.md), [command dispatch](C-COMMANDS.md), [assembler calls](C-ASSEMBLER.md), [panel lists](LIST-GUEST.md) and [REXX environments](RXENV.md).

[Portable byte strings, memory and integer conversion](UNIX-ALGOL-838.md)
