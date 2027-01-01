# ESA/390 0.11.0 · VSAM and execution guide

0.84.0 supports NONUNIQUEKEY, ICVA and ICVP. See [examples](RELEASE-0.84.0.md).

## Run the round trip

Use JDK 17+ and Clojure CLI from the project directory. The VM ZIP has the same code as the Complete ZIP. The Complete ZIP also contains the historical corpus.

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/vsam.clj
```

The example creates a fresh temporary image. IDCAMS creates DEMO.CAT and four clusters. CLIENTS writes a 32-byte EBCDIC record through VSPUT, reads it back through VSGET, compares the buffers using CLC and returns RC 0. A new mount reads 0001HARRY GLAB. The last line prints the path. Set IMAGE to that path and close any other mount first.

```sh
java -cp target/classes examples/VsamRead.java "$IMAGE"
python3 examples/vsam.py "$IMAGE"
java -cp target/classes esa390.dasd.VsamCli "$IMAGE" DEMO.CLIENTS scan
```

The Java class Vsam is the shared record API. The CLI enables other languages to launch a process per request. Supply image, cluster, operation, then operands.

| Operation | Operands |
|---|---|
| scan | none |
| get, erase | hexadecimal KSDS key or decimal address |
| put | decimal RRN or page address, then hexadecimal record. Use 0 for KSDS or ESDS |
| update | key or address, then hexadecimal record |

Rows contain address, key hex and record hex separated by tabs. The CLI returns VSAM feedback as the exit code for Vsam.Feedback. Use binary-safe arguments. The demo uses Cp037. COBOL, PL/I, ALGOL and Fortran compiler runtimes are outside this adapter. Their historical source collections are test inputs.

## Catalog and organization

Version 0.65.0 adds a separately provisioned DOS/VSE VSAM pack with a dedicated catalog and device address. See [DOS VSAM](DOS-VSAM.md).

See examples/vsam.jcl for MVS and examples/vsam.vse with examples/order.asm for DOS/VSE. The latter uses DLBL ORDERS,'DOS.ORDERS',,VSAM to resolve an existing cluster. A VSAM DD is bound when a program starts and closed on return or exception. For VSE, run the following at the project root with a new image name.

```clojure
(require '[esa390.vsam :as vs] '[esa390.jcl :as j] '[esa390.dasd :as d])
(d/format! "orders.img" :vse "DOS001" 3)
(with-open [v (d/mount "orders.img")]
  (let [programs {"ORDER" (vs/program (slurp "examples/order.asm") {1 "ORDERS"})}]
    (prn (map :rc (:results (j/run! {:system :vse :volumes {"DOS001" v} :programs programs}
                                    (slurp "examples/vsam.vse"))))))
  (with-open [orders (vs/open v "DOS.ORDERS")]
    (println (vs/text (vs/fetch orders 7)))))
```

In CP use (cp/job! host token address :vse source programs) with a writable JCL disk and the same trusted program map. The original five-argument call still works for built-ins. Source means the job text. Guest JCL cannot name host executables.

| DEFINE CLUSTER | Logical access |
|---|---|
| INDEXED KEYS(4 0) | KSDS, unsigned byte order, length 4 starting at byte 0. Replacement preserves the key |
| NUMBERED RECORDSIZE(80 80) | RRDS, sparse relative record numbers starting at 1 |
| NUMBERED RECORDSIZE(8 80) | VRRDS, variable records through 80 bytes |
| NONINDEXED | ESDS, append and direct logical RBA from zero. Updates preserve length. No erase |
| LINEAR | LDS, explicit 4096-byte pages at aligned offsets |

DEFINE USERCATALOG and MASTERCATALOG create named catalog entries. MASTER is the implicit root. VOLUMES selects one mounted serial. A catalog and its children share one volume and dataset names are volume-wide. RECORDSIZE uses average and maximum. Equal values select fixed length. TRACKS or CYLINDERS allocate one primary extent. Use a trailing hyphen for continued control statements. LISTCAT supports CATALOG and ENTRIES. DELETE rejects nonempty catalogs. REPRO INFILE(INPUT) OUTFILE(OUTPUT) inserts into an existing cluster using inline, sequential or VSAM input. Output RRNs are assigned from 1. Completed inserts survive later errors. The test suite includes the actual cards.

This is a logical ESADASD format. Each cluster carries metadata, a generation ID and records in fixed slots. The directory supplies catalog enumeration. The in-memory index is rebuilt on access and changes rewrite the cluster. Use small development images and keep backups. There is no IBM CI/CA or BCS/VVDS binary interchange, alternate index, secondary allocation, transaction recovery, multi-volume catalog search or IBM access-method control block compatibility. Native IBM guest volumes and this format are separate.

## Assembler ABI

COPY VSAM loads src/esa390/VSAM.mac in vs/program. An ordinary asm/assemble call can supply {:copies {"VSAM" (slurp "src/esa390/VSAM.mac")}} as its second argument. Use a single CSECT at zero. All registers start at zero. Program bytes and DS areas form the writable memory vector. Instruction fetch uses the parsed IR. Self-modifying code needs the native image path.

| Macro | R0 | Action |
|---|---:|---|
| VSREW 1 | 0 | Reset sequential cursor |
| VSGET 1 | 1 | Read direct |
| VSNEXT 1 | 2 | Read next |
| VSPUT 1 | 3 | Insert |
| VSUPD 1 | 4 | Replace |
| VSERASE 1 | 5 | Remove |
| VSPOINT 1 | 6 | Position next read at first key or address greater than or equal to the argument |

Macros set R4 to the numeric DD slot and R0 to the selector and issue private SVC 247. The example maps slot 1 to CLIENTS. R1 is the buffer address. R2 is capacity on read, actual length after success, or input length on write. Reload capacity before each variable read. R3 points to the KSDS key for direct lookup, update, erase or point. Insert extracts the key from the record. Other organizations use R3 as RRN or logical byte address. A successful read or insert returns that address in R3. Check R15 with LTR before branching. Codes are 0 success, 4 end, 8 missing, 12 duplicate, 16 invalid and 20 capacity. Storage and job failures may also raise exceptions. SVC 246 stops this program and returns R15 to JCL. The service numbers are private to this VM. The general SVC reference stubs remain separately configurable.

## Instruction execution

See EXECUTION.md for every dispatch route. Of 329 previously empty handlers, 262 now use local Clojure implementations. The remaining 67 use machine/step. Missing providers raise an exception. The 503 source spellings include aliases for 432 opcodes. Dispatch and encoding tests cover more cases than behavioral tests. A route does not establish architectural conformance.

Local execution covers register and storage operations, condition codes, loops, selected linkage, packed decimal, edit, numeric floating point and selected PSW and system state. Floating operations use JVM numeric values and approximate extended precision, HFP rounding, exceptional operands and FPC behavior. Privileged local fields model state only. Changing a control register, timer, key or DAT bit does not activate a complete MMU, interrupt controller or protection model. EX supports an IR target with selected modifier formats. Use independent CPU maps and PSW atoms per guest.

The third argument of vs/program can set :max-steps, :machine-handler or :hercules. The same provider keys can be supplied on the CPU to vm/run. A custom handler receives cpu and ir and must return the updated state. It takes precedence over Hercules. For trusted test programs, set :hercules to {} or provide :command and :modules inside that map. Install Hercules separately. Test the combination with the following command using Hercules 3.13 on PATH. Set HERCULES_MODULES to its module directory if needed.

```sh
clojure -M examples/step.clj
```

The example checks ED using a forced native route, a complete six-times-seven image, and PKA through the normal external route. machine/hercules starts a fresh ESA/390 process per operation and transfers GPRs, CC and a bounded memory vector. The instruction runs in scratch space beyond the vector. Use only for straight-line operations with all accesses inside the vector. Extra emulator RAM is outside the returned memory. There is a five-second process limit and a one-second breakpoint check. The parser expects the Hercules 3.13 English console. No other version was tested.

For a contiguous native program, call (machine/run-image cpu entry-address stop-address). Both addresses are even byte offsets. Supply machine code and data in :memory and arrange a reachable breakpoint. The fresh CPU retains internal state during that run. Only GPRs, CC and supplied memory come back. No Clojure SVC interception occurs there. For persistent channel, translation, linkage, interrupt or device effects use a resident provider with the required machine configuration. A fresh process cannot share the CP device set. The optional Hercules path depends on installed facilities and can reject instructions. The separate VM/370 IPL workflow is documented in SYSTEM.md.

## IBM references

- [DFSMS Access Method Services Commands](https://publibz.boulder.ibm.com/epubs/pdf/dgt2i240.pdf#page=185)
- [VSAM Demystified](https://www.redbooks.ibm.com/redbooks/pdfs/sg246983.pdf#page=71)

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
