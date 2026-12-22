# ESA/390 0.65.0 · C and assembler calls

[Documentation](DOCUMENTATION.md) · [C compiler](C90.md) · [C devices](C-DEVICES.md) · [SVCs](SVC.md) · [Returns](RETURNS.md)

The built-in C library and teaching assembler share a **scalar bridge**, not an IBM Language Environment (LE) ABI or a native GNU/390 linker. The bridge is installed per guest in CMS, MVS and VSE. Calls are synchronous. All arguments and results are signed 32-bit fullwords. The C heap and assembler address space are separate. No pointer to a C object or assembler object crosses the bridge; copy data into a scalar parameter. Register and memory conventions below belong to ESA/390.

## C calling assembler

[ASMCALL.C](CMS/ASMCALL.C) contains and invokes a complete assembly helper. Its source is passed to the teaching assembler by `asm_call`. C supplies an array of values and a separate result slot:

```c
#include <esa390.h>
#include <string.h>
int main(void) {
    int a[2];
    int result = 0;
    int rc;
    char source[256];
    strcpy(source, "ADD2 CSECT\n L 15,0(1)\n L 15,0(15)\n");
    strcat(source, " L 1,4(1)\n A 15,0(1)\n BR 14\n END ADD2\n");
    a[0] = 45;
    a[1] = -3;
    rc = asm_call(source, a, 2, &result);
    if (rc) return rc;
    return result != 42;
}
```

The API returns **RC 0** when the assembler returns, **RC 8** if assembly/execution fails, **RC 22** for an invalid count or null result slot. RC 0 does not imply that R15 is zero. The result slot is unchanged on a reported error. A bad C memory address produces a checked guest execution error. Limit: 16 parameters, 8 KiB source, 64 KiB private assembler region and 10,000 instructions per call. Only selected nonprivileged integer, memory and flow-control instructions are accepted. SVC and I/O in this isolated helper are not supported.

| Register | At assembler entry | At return |
|---|---|---|
| R0 | Number of copied arguments, 0–16 | Volatile |
| R1 | Address of argument pointer list, or zero with no args | Volatile |
| R2–R12 | Initially zero | Conventionally preserved by the routine; isolated from C |
| R13 | 72-byte zeroed save area | Restore if used |
| R14 | Private return address | Return with BR 14 |
| R15 | Entry address | Signed result |

R1 points to consecutive big-endian fullword *addresses*; the last address has X'80000000' set. In AMODE 31, effective addressing ignores that bit. The memory addressed by each entry contains one fullword value. R0 as an address base is not valid on this architecture; use R1 or another nonzero register. In the example the first L loads the address of 45 into R15, the second loads 45. The next L loads the address of -3 into R1, A adds its content. BR 14 returns a result of 42.

Run in CMS:

    PANELDEMO
    CC ASMCALL A
    CRUN ASMCALL A

Result: program RC 0 after verifying the scalar result 42. Submit [ASMIX.JCL](MVS/ASMIX.JCL) or [ASMIVSE.JCL](VSE/ASMIVSE.JCL) to already-installed guests:

    SUBMIT ASMIX JCL A TO MVSG
    SUBMIT ASMIVSE JCL A TO VSE

Check the MVS job or RECEIVE VSE. These jobs run the same assertion, not a native host assembler process.

## Assembler calling C

[CADD.C](CMS/CADD.C) declares an integer entry:

```c
int main(int left, int right) {
    return left + right;
}
```

[CALLASM.ASSEMBLE](CMS/CALLASM.ASSEMBLE) is an actual assembler caller with labels and a generated C payload. It calls a stub with BASR 14,15 and continues after the C function returns:

```asm
         LA 13,SAVE
         LA 1,PLIST
         LHI 0,2
         LA 15,CSTUB
         BASR 14,15
* R15 now has the result; continue in assembler.
         CHI 15,42
* ...
CSTUB    LR 2,1
         LA 1,CENTRY
         SVC 254
         BR 14
* ...
ARG1     DC F'45'
ARG2     DC F'-3'
PLIST    DC A(ARG1)
         DC A(ARG2+2147483648)
SAVE     DS 18F
```

A callable C payload begins with a **negative** fullword byte length, then UTF-8 C source. The original positive-length SVC 254 format (R1 points to payload, main(void)) remains unchanged. At SVC entry use R0 for argument count, R1 for the negative-length payload, R2 for the address of the pointer list, R13 for caller's save area. R14 remains the stub return address. The service copies fullwords using the same final-address flag convention; pointers must be aligned, nonzero and guest-resident. All parameters must be int (not pointers or aggregates), and the entry must return int. The argument count must match the C signature. R15 receives the signed result; all other GPRs are preserved by the SVC. Invalid descriptors and signatures produce checked execution errors. The service does not terminate the assembler caller; the caller issues the guest-specific exit when ready. The stub itself changes R1 and R2. Where a caller requires preservation of R2, save and restore it using the save area.

To regenerate the payload after modifying CADD.C:

    python3 tools/c-callable.py CMS/CADD.C

Replace the CENTRY DC block in CALLASM.ASSEMBLE with this output, leaving END CALLASM at the end. Use the existing guest assembler and loader; no external compiler is needed.

    PANELDEMO
    ASSEMBLE CALLASM (IR
    LOAD CALLASM (IR START

[ASMSVC.EXEC](CMS/ASMSVC.EXEC) executes the same SVC example from REXX. The assembler verifies R15=42 and exits with job RC 0:

    EXEC ASMSVC

For MVS change the two terminating SVC 246 instructions to SVC 3. For VSE use SVC 14 and the appropriate phase installation path. The private SVC 254 callable format is unchanged.

## Implementation and tests

[GuestC.java](java/esa390/c/GuestC.java), [cdevices.clj](src/esa390/cdevices.clj), [esa390.h](CMS/include/esa390.h) and [extensions_test.clj](test/esa390/extensions_test.clj) implement and test the interface. The full IBM linkage convention (LE, XPLINK, OS/VS parameter passing for arbitrary objects, linkage-editor interoperability with external C binaries) is not implemented. This feature does not change the restrictions on CICS. The separate [parallel MVS C APIs](MVS-PARALLEL.md) start workers immediately since release 0.60.0.
