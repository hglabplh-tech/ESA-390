# DOS/VSE and MVS · Virtual disks and job control

## First run

Prerequisite is a JDK from 17. In the unpacked directory esa390 work with Leiningen. The Java source directory is Java. The examples need the project directory as a working directory.

```sh
lein test
lein trampoline run -m clojure.main examples/volumes.clj
```

Alternatively, run Clojure CLI on macOS or Linux.

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/volumes.clj
```

The example creates two new images in a temporary folder and outputs its path. The MVS job creates DEMO.INPUT and writes two EBCDIC records. The explicit call d/copy! transfers the data to VSE001. The VSE job copies them to DEMO.OUTPUT and returns them as print output. ASMCOPY also copies the first set via the guest memory to DEMO.ASM. At the end, the example opens the VSE disk again.

## Own disk

```clojure
(require '[esa390.dasd :as d] '[esa390.jcl :as j])
(d/format! "arbeit.img" :vse "VSE001" 10)
(with-open [v (d/mount "arbeit.img")]
  (d/create! v "DEMO.INPUT" {:track 2 :tracks 1 :lrecl 80})
  (d/write-lines! v "DEMO.INPUT" ["Erster Satz" "Zweiter Satz"])
  (prn (j/run! {:system :vse :volumes {"VSE001" v}} (slurp "examples/vse.jcl")))
  (prn (d/directory v)))
```

For MVS, use is made of `(d/format! "mvs.img" :mvs "MVS001" 10)`. format! only accepts new file names. An existing disk can be opened directly with mount. The user chooses all host paths. Job cards cannot open host paths. An exclusive access is possible for each image. Perform jobs on shared images one after another.

## ESADASD v1 disk structure

| Area | Construction |
|---|---|
| Geometry | 1 to 65535 cylinders with 15 tracks of 65536 bytes each |
| Track 0 | Header and VTOC-like directory with 511 entries |
| Headers | ESADASD and version byte 01, VOL1, MVS or VSE, six-digit VOLSER with spaces, cylinder number |
| List entry | 128 bytes, of which 4 are status, 44 names, 4 starting track, track number, LRECL and set number, rest reserved |
| Data | One continuous area per file, set number from 0, no set about a track limit |
| Coding | Integers Big Endian, Names and Text Cp037, binary records unchanged |

Absolute track = cylinder × 15 + head. Position of set i at n sets per track = (starting track + floor(i/n)) × 65536 + (i mod n) × LRECL. The VSE variant allows fixed extends and file names up to 44 characters. MVS also checks the qualifiers. Without starting track, the first sufficiently large gap is selected. d/records and d/store! process bytearrays. The last argument of store! switches between attachments (true) and replacement (false). d/lines removes final spaces. d/delete! releases the tracks without safely deleting them.

The ESADASD format described here is a separate teaching and test format. The separate CKD and FBA layer is in [CP.md](CP.md) described. For ESADASD itself, there is no binary compatibility with IBM CKD/ECKD, FBA, Hercules, the historical 3350 images or real DSCBs. The VM does not reproduce IPL, channel programs, VSAM, PDS, multiple extensions or a system catalog database. The Java API supports direct access. Copy jobs load all the records into memory. There is no journal and no recovery after power outage.

## Job languages

An appeal processes a job. Unknown programs and unsupported cards lead to an exception. The built-in program list can be extended by :programs per call. A program receives :system, :step, :pgm and :files and provides a result map with an optional :rc. The results are available under :results. Programs are trusted clojure code from the VM configuration.

| Profile | Implemented section |
|---|---|
| MVS | JOB, named EXEC PGM, DD with DSN/DSNAME, VOL=SER, DISP, SPACE in TRK/CYL, fixed DCB, DUMMY, SYSOUT=*, DD * until /* and continuation by comma |
| MVS programmes | IEFBR14 for Allocation and IEBGENER for Similar Copying without Control Cards |
| DOS/VSE | JOB, ASSGN, DLBL with simple SD filename, EXTENT for existing files or type 1 with sequence 0, EXEC, /& |
| VM Assistance Programmes | VMALLOC, VMCOPY and VMPRINT are their own program examples |
| DOS/VSE devices | :devices orders on request e.g. "X'150'" from VOLSER "VSE001". DISK accepts the VOLSER of the EXTENT card. DLBL and EXTENT apply for the next step. |

DISP=NEW creates a file. OLD and SHR open existing files without differentiated sharing semantics. MOD is attached. Without VOL=SER, existing names are searched for via the mounted directories. For new files, :default-volume helps. KEEP and CATLG keep the file in the volume directory. Without normal disposition, it is also preserved. DELETE after success removes them. An exception removes newly created files of the current step, except for explicit KEEP. Changes to existing files are not reset. UNIT and BLKSIZE are not physically effective. Only primary place is given. There is no automatic conversion of different LRECLs. PROC, COND and SYSIPT data cards are not processed.

## Transition to the ESA/390 interpreter

See examples/record.asm, examples/record.jcl and examples/volumes.clj. The VSE adapter receives the already resolved files under :devices. SVC 14 ends the program execution with :termination :eoj. The job environment takes over the lower twelve bits from R15 as the agreed result code. Further SVCs are only activated via explicit bindings. The VSE profile never falls back on MVS or CMS services.

| Private Examples | Entry | Issued |
|---|---|---|
| SVC 240 | R0 set index from 0, R1 destination address, INFILE | Set in memory, R15 = 0 or 4 at the end of the file |
| SVC 241 | R1 Source address, OUTFILE | Attached sentence, R15 = 0 |

240 and 241 are exclusively the numbers selected in this example. The read and write function is each bound to a logical name with vse/record-service. The handler takes the AMODE bit into account in the PSW. If the address is invalid or full disk, the step is terminated with an error.

## Sources for the Conventions

- [IBM Redbooks, Introduction to the New Mainframe — IBM z/VSE Basics](https://www.redbooks.ibm.com/redbooks/pdfs/sg247436.pdf#page=158)
- [IBM DOS/VSE Logical Transients and Dump Phases, SVC 14](https://bitsavers.trailing-edge.com/pdf/ibm/370/DOS_VSE/SY33-8553-4_DOS_VSE_Logical_Transients_and_Dump_Phases_PLM_Feb79.pdf#page=12)
- [IBM, Reusable JCL — Creating a data set](https://www.ibm.com/docs/en/zos-basic-skills?topic=sample-reusable-jcl-creating-data-set)

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
