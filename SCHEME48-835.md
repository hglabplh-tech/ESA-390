# Scheme 48 on CMS | 0.83.5 feasibility test

The 32-bit VM is a viable starting point for more porting work. The interpreter cannot yet boot a Scheme image. Read the [C90 guide](C90-835.md) before trying the tests.

## Reproduce

Download the [1.9.3 source archive](https://s48.org/1.9.3/scheme48-1.9.3.tgz) from the [upstream release](https://www.s48.org/1.9.3/download.html). The source is external to this distribution. From the project root run

    shasum -a 256 scheme48-1.9.3.tgz
    tar xzf scheme48-1.9.3.tgz
    sh verification/c835.sh "$PWD/scheme48-1.9.3"

Expected SHA-256 is 6ef5a9f3fca14110b0f831b45801d11f9bdfb6799d976aa12e4f8809daf3904c.
Omitting the directory runs only the compiler and number tests. Use the specified version because the harness selects exact line ranges.

## What ran

- [Routine test](verification/scheme835.clj) reads both complete upstream fallback units c/fake/glue.c and c/fake/environ.c. It combines seven unchanged functions from c/scheme48vm-32.c lines 226–546 with selected declarations, macros and a test main. The checked runtime and the CMS execution both returned 0. The assertions cover channel table growth and preservation, external event type allocation, UTF-8 output for U+20AC including a short buffer and UTF-16 in both byte orders for U+1F600.
- The untouched generated file stops during preprocessing at prescheme.h. CMS member names have an eight-character limit. The [CMS test](verification/scheme-cms835.clj) renames the two includes to PRE.H and VM.H and supplies prescheme.h lines 53–98 and the prelude's #define lines. These are partial headers. The generated VM body is unchanged.
- CC S48VM A (CPP produced 681667 characters. CC S48VM A (OBJECT produced 683612 characters of COBJ. This validates parsing and object generation. It does not execute the VM. The separate CHECK program linked with GLUE and ENVIRON and ran with RC 0.
- CLINK SCHEME A S48VM GLUE ENVIRON PROBE stopped at 85 unresolved call names. The [log](verification/ESA835.txt) includes the names. This is the first diagnostic, not a complete dependency count. No dummy success implementations mask missing functions.

## Next milestones

1. Supply full guest headers and expand macros such as S48_WRITE_BARRIER, CHEAP_TIME and the standard descriptors. Repeat the link to separate macros from external calls.
2. Port traced allocation, root handling, collection and image loading together. Test tagged pointers, alignment, endianness and binary image access. Preserve binary data across EBCDIC text boundaries.
3. Link bignums, PreScheme file and event services, clock support and external calls. Check unsigned operations and floating point assumptions against the guest HFP representation.
4. Execute a minimal heap image and run Scheme tests under measured instruction and memory limits. The present checked SVC 254 runtime has bounded execution. Object generation alone offers no performance guarantee.
