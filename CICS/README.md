# CICS starter region · 0.13.0

[0.84.1 multi-file setup and compatibility](../RELEASE-0.84.1.md)

[C transactions and STREAM bindings](../CICS-C.md)

This is an original, table-driven transaction monitor in the project's assembler. It uses its own control blocks and calling conventions. The examples follow the roles of the early control tables. They do not load IBM CICS modules. All paths below are relative to the project root.

## Walkthrough

Start the local processor console, IPL and sign on as MAIN. Issue CICSDEMO SAVE once, CICSDEMO SHOW, CICSDEMO AREA, CICSDEMO FAIL and CICSDEMO STATUS. CICSDEMO DEMO opens the interactive panel. Submit with Enter, finish with PF3 and inspect RESULT. In a new region the failure transaction tries to add key 0002 and intentionally backs out. Repeating SAVE returns duplicate key code 14. TELLER has permission to run SHOW only when that ID has also been created in CP.

The screen and transaction logic run in assembler. The Clojure code translates source, links members, attaches CP identities and terminal services, implements a shared memory window and persists the file page through VSAM. The host does not decide which transaction can execute. A region accepts trusted assembled programs only. These programs share an address space and can modify control data.

## Source and build

- tables.asm defines the static records. Every table starts with a fullword count. The loader checks row sizes and duplicate keys. The first field of each row identifies the resource.
- copy/ contains 17 DSECT layouts, TABLES.mac and the CICALL convenience macros. Change layout.py and run python3 CICS/layout.py to regenerate the layouts and layout.edn. Update the kernel offsets and geometry tests when changing an ABI.
- kernel/start.asm checks terminal, user, PCT, RCT and PPT, reserves a task and dispatches to the linked member.
- kernel/resources.asm processes file, TS, TD and common area calls.
- kernel/sync.asm implements exclusive resource ownership, unit of work boundaries, journal, commit and rollback.
- src/cics/translate.clj translates EXEC CICS statements. Run clojure -M -m cics.translate CICS/programs/save.asm to see the translated member. It requires the kernel at link time.
- src/cics/region.clj links the region from PPT member names. Each member starts with its unique entry label in column one and has no separate CSECT or END. All member labels share a namespace. To extend, add a member and update PPT, PCT and RCT counts and rows. The PPT member is a lowercase file stem. Access defaults to denied.
- test/cics/region_test.clj exercises DSECT offsets, rights, simultaneous tasks, the 3270 path, VSAM restart, duplicate keys and cleanup.

```clojure
(require '[cics.region :as r])
(spit "region-expanded.asm" (:source (r/build)))
;; h is an open CP and token is the authenticated logon handle.
(def monitor (r/disk-region h "customer-region.img"))
(r/run! monitor token "T001" "SAVE")
(r/run! monitor token "T001" "AREA")
(r/snapshot monitor)
```

## EXEC CICS dialect

Statements may span lines and must end with END-EXEC. Buffer names are assembler labels. Lengths are decimal constants. Quoted names are one to eight uppercase name characters. This project implements the following forms.

```asm
STARTTX  EXEC CICS ENQ RESOURCE('CUSTOMER') END-EXEC
         EXEC CICS READ FILE('CUSTOMER') RIDFLD(KEY)
              UPDATE INTO(ROW) LENGTH(32) END-EXEC
         EXEC CICS REWRITE FILE('CUSTOMER') RIDFLD(KEY)
              FROM(ROW) LENGTH(32) END-EXEC
         EXEC CICS SYNCPOINT END-EXEC
         EXEC CICS RETURN COMMAREA(ROW) LENGTH(32) END-EXEC
KEY      DC C'0001'
ROW      DS CL32
```

| Family | Available forms |
|---|---|
| Transaction | RETURN, RETURN COMMAREA(buf) LENGTH(n), ABEND, SYNCPOINT, SYNCPOINT ROLLBACK |
| File | READ with optional UPDATE, WRITE, REWRITE, DELETE. Use FILE('CUSTOMER') RIDFLD(key) with INTO or FROM and LENGTH(32) except DELETE |
| Lock | ENQ and DEQ with RESOURCE('CUSTOMER'), RESOURCE('MESSAGE'), RESOURCE('OUTPUT') or RESOURCE('CWA') |
| Temporary storage | WRITEQ TS QUEUE('MESSAGE') FROM(buf) LENGTH(32), READQ TS with INTO. Reads the first item without removing it |
| Transient data | WRITEQ TD QUEUE('OUTPUT') FROM(buf) LENGTH(32), READQ TD with INTO. Reads remove the first item transactionally |
| Work areas | GET CWA, PUT CWA, GET TWA, PUT TWA, GET COMMAREA, PUT COMMAREA with INTO or FROM and LENGTH(n). GET and PUT are project extensions |
| Addresses | ADDRESS COMMAREA(ptr), ADDRESS TWA(ptr), ADDRESS EIB(ptr), writing a fullword pointer |
| Terminal | SEND FROM(stream) LENGTH(n), RECEIVE INTO(reply) LENGTH(n) using the raw local 3270 stream |

Return codes are 0 success, 8 denied or unavailable, 12 ABEND, 13 missing, 14 duplicate, 16 busy and 22 invalid or full. Unhandled resource errors back out the current unit and end the task. SYNCPOINT publishes dirty resources and releases locks. A later rollback affects only the next unit. DEQ rejects dirty locks. Pure readers of dirty pages use committed data. Other conflicts return immediately. No waits, deadlock graph, background scheduling or restart log are implemented.

## Memory and persistence

R8 maps the shared page at 8192. R9 and R11 point at the private page and EIB at 12288. R10 and R12 are code bases. R13 points at a task slot. R14 holds the application link and R15 the result. R0–R7 are volatile. Task storage includes COMMAREA at offset 128 and TWA at 384. Task initialization fills the EIB identity and incoming communication length. EIBAID and EIBLEN are reserved, use R0 and the raw reply for terminal length and AID. The host latches and reads the shared page at SVC 238 and publishes and unlocks it at SVC 239. No guest waits for keyboard input while holding the host latch. Application resource locks may outlive that latch.

| Shared offset | Contents |
|---:|---|
| 0 | CSA counters |
| 32 | Eight 80-byte task slots, each TCA plus UOW and padding |
| 672 | Four 32-byte resource lock records |
| 800 | Last seven journal entries |
| 1024 | Reserved checkpoint window. A task maps a single requested key in its private window |
| 1536 | TS page for 15 records |
| 2048 | TD page for 15 records |
| 2560 | CWA, first 256 bytes usable |

The example config has two terminal IDs. SIT limits task count and instructions. Priority, tracing, reentrancy and wait counters are descriptive fields. Two queues remain fixed. Cross-partition access uses the entire FCT. disk-region persists the FCT cluster DEMO.CLIENTS in a dedicated ESADASD volume and checks the old KSDS contents before replacing them. open-region keeps everything in memory. In disk-region, the KSDS, queues, CWA, file status and journal survive a restart. See [recovery](../STATE.md). There is no crash-safe multi-volume recovery. Use a single live region per image. Do not mix external writers with region ownership.

Historical background: [IBM CICS/VS Resource Definition Guide, 1984](https://www.bitsavers.org/pdf/ibm/370/CICS_VS/SC33-0149-2_CICS_VS_Version_1_Release_6_Resource_Definition_Guide_Apr84.pdf) and [IBM control tables](https://www.ibm.com/docs/en/cics-ts/6.x?topic=macros-defining-control-tables-cics).

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
