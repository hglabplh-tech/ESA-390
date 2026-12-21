# VM/CMS · Register and memory on the supervisor call

The profile represents a subset of the Conversational Monitor System. It separates three times. The application provides input before the SVC. CMS would create an entry framework for the target program. The program would provide a result code upon retraction. Only the evaluation of already existing inputs is implemented. The VM does not create an entry frame, does not run host services, and does not write a success code.

## Starting

In the project directory with Clojure CLI `clojure -M examples/cms.clj` start. Mit `lein test` perform the tests. For your own VM first `cms/install` and then to provide individual services with `svc/install` Replacement. The installation replaces the SVC table of this CPU. The MVS profile remains unchanged for other CPUs.

```clojure
(require '[esa390.cms :as cms] '[esa390.svc :as svc]
         '[esa390.interpreter :as vm] '[esa390.parser :as p])

(defn own-202 [cpu ir]
  (let [{:keys [command tokens plist eplist] :as args} (cms/decode-202 cpu)]
    ;; Eigene Implementierung hier einsetzen. Solange nur Befund speichern.
    (assoc cpu :decoded args)))

(def guest (-> (vm/initial-state) cms/install (svc/install 202 own-202)))
;; Before vm/run, set up R1 and :memory as in examples/cms.clj.
```

The normal stub underlies the findings `[:last-svc :args]` ab. The following shall be added: `:ir`, `:gpr`, `:psw`, `:pc`, `:code` and `:stub?`. The PSW is a snapshot there. Mit `:strict-svc? true` After the evaluation, an ExceptionInfo with the result is triggered. Otherwise, the VM continues to the next IR entry. In the case of a real SVC 202, the later implementation must also take into account the error address in the call layout. No real SVC interruption, no automatic storage reservation, no change of CC. Unknown codes remain in the CMS profile and receive a common raw data stub.

## SVC 202 · X'0ACA' immediately before the instruction

| Entry | Liability | Evaluation |
|---|---|---|
| Instruction address | less than 16 MiB | Byteposition from :locations or PSW-IA |
| R1 bits 0–7 (IBM) | Requirements | Call type, highest byte |
| R1 bits 8–31 | Requirements | PLIST address under 16 MiB, mask 00FFFFFF |
| R0 | depending on the call type | Address of the EPLIST, otherwise only raw value |
| R2–R15 | No lump sum pre-occupation required | Taking a snapshot of own services |
| R15 after return | Issuance of the later service | Return code, unchanged from the stub |

Example R1 =X′0B000100′ denotes type X′0B′ and PLIST denotes X′100′. R1 = X'00000100' uses the same list without EPLIST. The memory is indexed from address zero. `cms/storage` Read bytes, `cms/word` It's a big-endian full-word. The character coding is over `:cms-charset` Selectable, standard Cp037.

| Type of hex | Significance | Behaviour of the reference |
|---|---|---|
| 00 | Programme | Token list |
| 01 | EXEC or ECF | Token List and EPLIST |
| 02 | SUBCOM | Specific list, explicitly switch on EPLIST per interface |
| 03 | NONUCXE | Token List and EPLIST |
| 04 | NONUCXT | Token List, CMS converts type to 00 on entry |
| 05 | Function call | PLIST raw, EPLIST base fields |
| 06 | Instant command | Rejected from SVC 202 |
| 0B | Terminal call | Token List and EPLIST |
| 0C–0E | CMS EXEC with different reporting options | Token list |
| 10, FE, FF | Special list, command end, service call | Raw data |
| Other | Not defined in profile | Raw data |

Automatic selection is a VM preset. For different contracts `:cms-eplist?` explicitly set. The PLIST for normal commands consists of eight byte long EBCDIC fields with spaces on the right. Eight FF bytes complete them. The first field is the command name. `:cms-scan-limit` limit the number of fields read, including termination, to 256 by default, up to a maximum of 4096. For binary or unfinished lists in advance `:cms-layout :opaque` or `:header` elect. The pointer or the first eight bytes are then available for their own control block decoders. The decoder does not automatically recognize an FSCB variant.

| EPLIST ab R0 | Field | Access |
|---|---|---|
| +0 | EPLCMD | Pointer on command tokens |
| +4 | EPLARGBG | Start of arguments |
| +8 | EPLARGND | End, in this reference exclusively |
| +12 and following | User word and other data | Read separately depending on the service |

## Already established program entry

`(cms/program-entry cpu)` expressly call upon entry. The result contains the decoded parameters and the following fields.

| Registered registers | Occupation |
|---|---|
| R0 | EPLISTICS, if appropriate, invoice form |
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
| 13 | ABEND | R1 and R0 as raw values for financial statements and reason |
| 14 | SPIE | R1 PICA pointer |

## IBM sources

- [CMS Application Development Guide for Assembler, chapter 5, especially tables 10 and 11 and SVC 202 Call Type Values](https://www.ibm.com/support/pages/zvm/library/720pdfs/72625703.pdf#page=73)
- [EPLIST-DSECT](https://www.ibm.com/support/pages/zvm/pubs/cms750/eplist.html) and [USERSAVE-DSECT](https://www.ibm.com/support/pages/zvm/pubs/cms750/usersave.html)
- [Simulated OS/MVS Supervisor Calls](https://www.ibm.com/docs/en/zvm/7.2.0?topic=macros-simulated-osmvs-supervisor-calls)
- [MVS Diagnosis Reference, chapter 4, registers and GTF fields](https://publibfp.boulder.ibm.com/epubs/pdf/iea2v2c0.pdf#page=120)

The sources come from different releases. The profile is not a complete replica of a specific historical VM/ESA version.
