# ESA/390 0.82.4 language lab

[Project overview](README.md) · [C compiler](C90.md) · [COBOL](COBOL.md)

Use these examples with the matching language update. In the trusted local text console after login, upload each member once to a writable test disk. Commands assume the esa390 project directory and mode A. Choose an unused member name if the destination exists. The sample names below must match the JCL members.

## Source and job index

| CMS source | MVS deck | DOS/VSE deck | Expected output |
| --- | --- | --- | --- |
| [UNDEMO.C](CMS/UNDEMO.C) | [LAB0M.JCL](CMS/LAB0M.JCL) | [LAB0V.JCL](CMS/LAB0V.JCL) | `UNION 42` |
| [NODEDEMO.C](CMS/NODEDEMO.C) | [LAB1M.JCL](CMS/LAB1M.JCL) | [LAB1V.JCL](CMS/LAB1V.JCL) | `NODE 42` |
| [PTRDEMO.C](CMS/PTRDEMO.C) | [LAB2M.JCL](CMS/LAB2M.JCL) | [LAB2V.JCL](CMS/LAB2V.JCL) | `TYPED 42` |
| [RAWDEMO.C](CMS/RAWDEMO.C) | [LAB3M.JCL](CMS/LAB3M.JCL) | [LAB3V.JCL](CMS/LAB3V.JCL) | `BYTE 42` |
| [VOIDDEMO.C](CMS/VOIDDEMO.C) | [LAB4M.JCL](CMS/LAB4M.JCL) | [LAB4V.JCL](CMS/LAB4V.JCL) | `VOID OK` |
| [SECDEMO.COBOL](CMS/SECDEMO.COBOL) | [LAB5M.JCL](CMS/LAB5M.JCL) | [LAB5V.JCL](CMS/LAB5V.JCL) | `SECTION 09` |
| [RECDEMO.COBOL](CMS/RECDEMO.COBOL) | [LAB6M.JCL](CMS/LAB6M.JCL) | [LAB6V.JCL](CMS/LAB6V.JCL) | `RECORD 042AB/042CD` |
| [LEVELS.COBOL](CMS/LEVELS.COBOL) | [LAB7M.JCL](CMS/LAB7M.JCL) | [LAB7V.JCL](CMS/LAB7V.JCL) | `LEVELS 042EVAREED` |

## C layout rules

Struct members follow one another. Union members all start at offset zero. Storage covers the largest member rounded to the strictest member alignment. Fullwords and guest pointers occupy four bytes. Character arrays have byte alignment. A same-type assignment copies the object. File-scope typedef names and fixed member arrays are supported. These examples use the Java guest interpreter. They do not imply a native C ABI, bit fields, or unrestricted C90 support.

A tag may be declared before its fields are known. A pointer to that type is already a fullword. A by-value member needs a complete layout. NODEDEMO follows a link to a second record.

Both p + n and n + p scale by the pointed-to type. Subtract compatible pointers into the same array to obtain an element count. Keep pointers inside the array or one past it and never dereference the latter.

Use RAWDEMO for portable byte arithmetic. Cast a generic pointer to unsigned char * before adding an offset. VOIDDEMO deliberately uses the guest byte-stride extension. A strict C90 compiler should diagnose that example.

## COBOL control flow

PERFORM of a section returns at the next section or end of code. A paragraph ends at the next paragraph or section. THRU and THROUGH include the final target. SECDEMO adds 1 and 2 twice, then repeats the pair once using THRU. The following section must never display BAD.

## COBOL file records

LEVELS demonstrates a level-01 customer record, a level-02 numeric ID and a level-02 name group containing two level-03 fields. Moving EVA into FIRST-NAME updates only the three corresponding positions. Run COBOL LEVELS A followed by RUN LEVELS. Use level numbers 01 through 49 for the hierarchy. A lower or equal number closes the previous subordinate item.

RECDEMO reads five characters from SYSIN. Two equal-width level-01 descriptions under the same FD share memory. Changing INITIALS changes RAW-ROW but leaves the separate saved copy intact. Unequal widths and variable-length FD alternatives are outside this subset. The VSE phase accepts inline SYSIN through the /* delimiter. Keep job control cards outside the input.

## Running the examples

For example, transfer and run UNDEMO as follows.

~~~text
UPLOAD UNDEMO C A TEXT CMS/UNDEMO.C
CC UNDEMO A
CRUN UNDEMO A
UPLOAD LAB0M JCL A TEXT CMS/LAB0M.JCL
UPLOAD LAB0V JCL A TEXT CMS/LAB0V.JCL
SUBMIT LAB0M JCL A TO MVSG
SUBMIT LAB0V JCL A TO VSE
~~~

Substitute installed guest IDs. MVS decks contain the source inline. DOS/VSE also needs the named source member available to the job. Each VSE deck links its own named phase. Use a test guest to avoid replacing an existing phase. Inspect the spool for the expected record and RC 0.

For COBOL, upload SECDEMO COBOL A from CMS/SECDEMO.COBOL. Issue `COBOL SECDEMO A` and `RUN SECDEMO`.

For RECDEMO on an unused CMS test disk, prepare SYSIN first. The batch decks include their own input.

~~~text
UPLOAD RECDEMO COBOL A TEXT CMS/RECDEMO.COBOL
WRITE LABIN DATA A 042AB
FILEDEF SYSIN DISK LABIN DATA A
COBOL RECDEMO A
RUN RECDEMO
~~~

The project includes automated CMS, MVS and VSE tests in the language-lab-test namespace. All three execute in disposable state. The supplied test sources require a matching JAR. Rebuild stale target copies with `sh build.sh --offline`.

## Regression coverage

The language-lab-test namespace runs the eight programs from this guide on
CMS, MVS and DOS/VSE. It checks the program result and the expected output
record in each environment. It also checks malformed declarations, unequal
file widths and a missing VSE input delimiter.

The language-edges-test namespace checks two different kinds of aliasing.
Writing the low byte of a union changes its integer member on the big-endian
guest. Copying that union must give the destination independent storage.
Other cases cover a forward typedef, array stride, nested pointers, postfix
increment, compound pointer assignments and an explicit byte cast.

Four COBOL examples verify exactly where control returns after PERFORM.
They cover two paragraphs in one section, an empty paragraph, an inclusive
THROUGH range across sections and a GO TO within the active range.

For the full suite, follow [the build guide](BUILD.md). To repeat only the
language checks from the extracted project root with the distributed JAR,
run the following command on macOS or Linux.

~~~sh
java -Djava.awt.headless=true -cp 'ESA390-0.82.7.jar:test:CICS/test' clojure.main -e "
(require 'esa390.language-lab-test 'esa390.language-edges-test)
(let [result (clojure.test/run-tests 'esa390.language-lab-test 'esa390.language-edges-test)]
  (shutdown-agents)
  (System/exit (if (clojure.test/successful? result) 0 1)))"
~~~
