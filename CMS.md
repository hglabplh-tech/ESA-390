# VM/CMS · Register and memory on the supervisor call

[Assembler panels and REXX via CMS SVC 202](SVC202.md) includes the register table, LSTPUT, LSTOPEN, LSTGET and the LSTASM and LSTCALL examples.

## File dates in 0.82.4

Use `LISTFILES * * A (ALLDATES` for text or `FILELIST * * A (ALLDATES`
for the interactive directory. LABEL and DATE show only the last change.
UTC timestamps prefixed with ~ are estimates. Dashes indicate missing dates.
Preview an optional backfill with `EXEC DATEMIG A CHECK` after installing
[DATEMIG.EXEC](CMS/DATEMIG.EXEC). See the [0.82.4 command guide](README-0.82.4.md).

[SYSPROF and CMS file dates](SERVICES.md)

[Guest C library, devices and storage services](C-DEVICES.md)

This profile decodes the caller’s register and memory inputs to a supervisor call. The default SVC stub records those inputs. It leaves entry-frame creation, host service execution and return-code handling to the installed service.

## Starting

Run `clojure -M examples/cms.clj` in the project directory and `lein test` to run the tests. Call `cms/install` before replacing individual services with `svc/install`. Installation updates the SVC table for this CPU only. Other CPUs keep their existing profiles.

```clojure
(require '[esa390.cms :as cms] '[esa390.svc :as svc]
         '[esa390.interpreter :as vm] '[esa390.parser :as p])

(defn own-202
  "Capture the CMS command parameters for inspection."
  [cpu ir]
  (let [{:keys [command tokens plist eplist] :as args} (cms/decode-202 cpu)]
    ;; Replace this capture step with the service implementation.
    (assoc cpu :decoded args)))

(def guest (-> (vm/initial-state) cms/install (svc/install 202 own-202)))
;; Before vm/run, set up R1 and :memory as in examples/cms.clj.
```

The default stub records decoded arguments under `[:last-svc :args]` along with `:ir`, `:gpr`, a PSW snapshot, `:pc`, `:code` and `:stub?`. With `:strict-svc? true` it throws an ExceptionInfo containing the result. Otherwise execution continues at the next IR entry. A complete SVC 202 service must handle the error address in the calling sequence. The stub leaves the condition code unchanged. Unrecognized SVC numbers use the common raw-input stub.

## SVC 202 · X'0ACA' immediately before the instruction

| Entry | Requirement | Evaluation |
|---|---|---|
| Instruction address | less than 16 MiB | Byte position from :locations or PSW-IA |
| R1 bits 0–7 (IBM) | Requirements | Call type, highest byte |
| R1 bits 8–31 | Requirements | PLIST address under 16 MiB, mask 00FFFFFF |
| R0 | depending on the call type | Address of the EPLIST, otherwise only raw value |
| R2–R15 | No common initialization required | Snapshot for service-specific decoding |
| R15 after return | Set by the service | Return code, unchanged by the stub |

For example, R1 = 0x0B000100 selects call type 0B and a PLIST at 0x100. R1 = 0x00000100 refers to the same list without an EPLIST. Memory starts at address zero. Use `cms/storage` to read bytes and `cms/word` to read a big-endian fullword. The default `:cms-charset` is Cp037.

| Hex call type | Meaning | Decoder behavior |
|---|---|---|
| 00 | Programme | Token list |
| 01 | EXEC or ECF | Token List and EPLIST |
| 02 | SUBCOM | Eight-byte header, EPLIST if R0 is nonzero at SVC entry |
| 03 | NONUCXE | Token List and EPLIST |
| 04 | NONUCXT | Token List, CMS converts type to 00 on entry |
| 05 | Function call | Eight-byte header, EPLIST base fields |
| 06 | Instant command | Rejected from SVC 202 |
| 0B | Terminal call | Token List and EPLIST |
| 0C–0E | CMS EXEC with different reporting options | Token list |
| 10, FE, FF | Special list, command end, service call | Raw data |
| Other | Not defined in profile | Raw data |

Automatic selection is a VM preset. For different contracts `:cms-eplist?` explicitly set. The PLIST for normal commands consists of eight byte long EBCDIC fields with spaces on the right. Eight FF bytes complete them. The first field is the command name. `:cms-scan-limit` limit the number of fields read, including termination, to 256 by default, up to a maximum of 4096. For binary or unfinished lists in advance `:cms-layout :opaque` or `:header` elect. The pointer or the first eight bytes are then available for their own control block decoders. The decoder does not automatically recognize an FSCB variant.

| EPLIST at R0 | Field | Access |
|---|---|---|
| +0 | EPLCMD | Pointer on command tokens |
| +4 | EPLARGBG | Start of arguments |
| +8 | EPLARGND | End, in this reference exclusively |
| +12 | EPLUWORD | Fullword returned as :epluser |

## Already established program entry

`(cms/program-entry cpu)` is called explicitly on program entry. The result contains the decoded parameters and the following fields.

| Register | Contents |
|---|---|
| R0 | EPLIST address when the call type requires it |
| R1 | PLIST address according to AMODE of the destination |
| R2 | SCBLOCK only when USESCBLK is set |
| R3–R11 | No general input contract |
| R12, R15 | Entry address |
| R13 | USERSAVE of the called program |
| R14 | Return address to CMS linkage |

R13+96 contains USECTYP, +97 USEUFLG and +100 USEMFLG. Masks in USEMFLG are 80 for CMSCALL, 40 for the 31-bit caller, 20 for SCBLOCK, and 10 for an EPLIST for CMSCALL. The decoder supports 24 and 31 bits. It does not check for an actual transfer of control. SVC 203 and 204 provide raw registers before the call. For 204 can `:cms-decode-204` take up its own function with the arguments cpu and ir. The public CMSCALL macro interface shall be distinguished from the binary SVC input.

## Selected OS compatibility calls

The register evaluation is based on the OS/MVS convention. It is a work aid for the mentioned variants. Not all options of an MVS macro are available in CMS. Where only one pointer is supplied, the evaluation of the target block is left to the own service.

| SVC decimal | Service | Entries in the stub |
|---|---|---|
| 0 | EXCP/XDAP | R1 IOB at EXCP, R0 optionally raw |
| 1 | WAIT | R0 Number and long-awaited bit, R1 ECB or complemented list address. Last pointer word with set topmost bit |
| 2 | POST | R0 Postcode, R1 ECB or marked list with ECB, ASCB and ERRET |
| 3 | EXIT | R15 recorded as a possible return value |
| 4, 5 | GETMAIN, FREEMAIN | R1 Parameter list pointer |
| 6 | LINK | R15 List pointer, R1 optional user parameters |
| 7 | XCTL | R15 List pointer |
| 8 | LOAD | R0 Requirement raw, R1 DCB and flags |
| 9 | DELETE | R0 points to eight byte module names |
| 10 | GETMAIN/FREEMAIN | R0 above subpool, below 24 bit length. R1 negative for request, otherwise release address |
| 11 | TIME | R1 Low-order option byte, R0 per format output field |
| 13 | ABEND | R1 and R0 as raw values for completion code and reason |
| 14 | SPIE | R1 PICA pointer |

## IBM sources

- [CMS Application Development Guide for Assembler, chapter 5, especially tables 10 and 11 and SVC 202 Call Type Values](https://www.ibm.com/support/pages/zvm/library/720pdfs/72625703.pdf#page=73)
- [EPLIST-DSECT](https://www.ibm.com/support/pages/zvm/pubs/cms750/eplist.html) and [USERSAVE-DSECT](https://www.ibm.com/support/pages/zvm/pubs/cms750/usersave.html)
- [Simulated OS/MVS Supervisor Calls](https://www.ibm.com/docs/en/zvm/7.2.0?topic=macros-simulated-osmvs-supervisor-calls)
- [MVS Diagnosis Reference, chapter 4, registers and GTF fields](https://publibfp.boulder.ibm.com/epubs/pdf/iea2v2c0.pdf#page=120)

The sources come from different releases. The profile is not a complete replica of a specific historical VM/ESA version.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
