# ESA/390 source index

Follow a file link to inspect the implementation. Summaries come from file headers. Clojure function contracts precede their parameter lists.

[Commands](COMMANDS.md) · [Maintenance](MAINTENANCE.md) · [Object decks](docs/OBJECT-DECK.md) · [State](STATE.md)

## Verification

Run `python3 tools/source_index.py` and `python3 tools/check_docs.py`. These checks detect resource collisions, local links, missing Clojure metadata and docstrings, spacing errors and missing test descriptions. Run the [documentation profile](DOCUMENTATION.md) for strict JavaDoc validation.

## src

| Source | Summary or type |
|---|---|
| [src/esa390/Instructions.clj](src/esa390/Instructions.clj) | Command Catalogue and Mnemonics. |
| [src/esa390/PANEL.mac](src/esa390/PANEL.mac) | Marshal panel arguments for the guest terminal services. |
| [src/esa390/PSW.clj](src/esa390/PSW.clj) | Program status word and condition code. |
| [src/esa390/VSAM.mac](src/esa390/VSAM.mac) | Build parameter lists for the VSAM supervisor call. |
| [src/esa390/address_resolution.clj](src/esa390/address_resolution.clj) | Symbol resolution and base register selection. |
| [src/esa390/assembly.clj](src/esa390/assembly.clj) | Assembly runs and address counters. |
| [src/esa390/assets.clj](src/esa390/assets.clj) | Resources from Project Tree or JAR. |
| [src/esa390/attributes3270.clj](src/esa390/attributes3270.clj) | Field attributes, typed SFE pairs and local pallet. |
| [src/esa390/auth.clj](src/esa390/auth.clj) | Password check and stored check values. |
| [src/esa390/c90.clj](src/esa390/c90.clj) | Optional cross GCC driver and integer GIMPLE adapter. See EXTENSIONS.md. |
| [src/esa390/cc.clj](src/esa390/cc.clj) | Register, main memory and condition codes. |
| [src/esa390/cdevices.clj](src/esa390/cdevices.clj) | See C-DEVICES.md for guest record conventions and the private SVC ABI. |
| [src/esa390/cfront.clj](src/esa390/cfront.clj) | Built-in integer C front end for installations without cross GCC. |
| [src/esa390/channel.clj](src/esa390/channel.clj) | Channel programs and device accesses. |
| [src/esa390/classic.clj](src/esa390/classic.clj) | CKD, ECKD and FBA images. |
| [src/esa390/cms/command.clj](src/esa390/cms/command.clj) | Command ownership, examples and supported operands are documented in COMMAND-LINES.md. |
| [src/esa390/cms/decode.clj](src/esa390/cms/decode.clj) | Decoding of charged CMS modules. |
| [src/esa390/cms/disks.clj](src/esa390/cms/disks.clj) | private minidisks and read-only program links. |
| [src/esa390/cms/grid.clj](src/esa390/cms/grid.clj) | In-place 3270 terminal for CMS. See CMS-GRID.md. |
| [src/esa390/cms/het.clj](src/esa390/cms/het.clj) | Session-bound, read-only Hercules tape device 181 . |
| [src/esa390/cms/interpreter.asm](src/esa390/cms/interpreter.asm) | CMS script engine. R8 instruction number, R9 comparison mask. |
| [src/esa390/cms/module.clj](src/esa390/cms/module.clj) | CMS linker and module format. |
| [src/esa390/cms/pipeline.clj](src/esa390/cms/pipeline.clj) | bounded CMS record pipeline dispatcher. |
| [src/esa390/cms/script.clj](src/esa390/cms/script.clj) | CMS language selection and EXEC-2 runtime. |
| [src/esa390/cms.clj](src/esa390/cms.clj) | Decoding the CMS-SVC parameters. |
| [src/esa390/cmsfs.clj](src/esa390/cmsfs.clj) | CMS file system and persistent disk allocation. |
| [src/esa390/commands.clj](src/esa390/commands.clj) | Command ownership, examples and supported operands are documented in COMMAND-LINES.md. |
| [src/esa390/conditions.clj](src/esa390/conditions.clj) | conditional assembly. |
| [src/esa390/console.clj](src/esa390/console.clj) | CP text console. |
| [src/esa390/controller3270.clj](src/esa390/controller3270.clj) | ESA terminal transport and text printer. See EXTENSIONS.md. |
| [src/esa390/controls.clj](src/esa390/controls.clj) | Assembler’s control instructions. |
| [src/esa390/cp.clj](src/esa390/cp.clj) | Users, sessions and virtual devices. |
| [src/esa390/dasd.clj](src/esa390/dasd.clj) | logical data sets on ESADASD volumes. |
| [src/esa390/directives.clj](src/esa390/directives.clj) | Constants and memory definitions. |
| [src/esa390/dispatch.clj](src/esa390/dispatch.clj) | jump table of the machine commands. |
| [src/esa390/display.clj](src/esa390/display.clj) | Graphical 3270 session. |
| [src/esa390/emit.clj](src/esa390/emit.clj) | Output of binary object cards. |
| [src/esa390/eprop.clj](src/esa390/eprop.clj) | See EPROP.md in the project root. |
| [src/esa390/es9000.clj](src/esa390/es9000.clj) | Start console and session change. |
| [src/esa390/execute.clj](src/esa390/execute.clj) | Execution of ESA machine commands. |
| [src/esa390/expressions.clj](src/esa390/expressions.clj) | relative and absolute assembly expressions. |
| [src/esa390/floating_point.clj](src/esa390/floating_point.clj) | floating point constants and bit representation. |
| [src/esa390/formats.clj](src/esa390/formats.clj) | Operand testing in command format. |
| [src/esa390/graphics.clj](src/esa390/graphics.clj) | Retained vector commands for REXX. See EXTENSIONS.md. |
| [src/esa390/guest.clj](src/esa390/guest.clj) | Guest console with CP registration. |
| [src/esa390/handlers.clj](src/esa390/handlers.clj) | assigning the machine commands to execution routines. |
| [src/esa390/host_io.clj](src/esa390/host_io.clj) | See IO-SYSLOG.md in the project root. |
| [src/esa390/interpreter.clj](src/esa390/interpreter.clj) | command cycle of the IR interpreter. |
| [src/esa390/ipl.clj](src/esa390/ipl.clj) | Starting disk and initial program load. |
| [src/esa390/jcl.clj](src/esa390/jcl.clj) | File assignments and job steps. |
| [src/esa390/lab.clj](src/esa390/lab.clj) | Setting up of the sample installation. |
| [src/esa390/linkage.clj](src/esa390/linkage.clj) | List of symbols, text and relocation cards. |
| [src/esa390/literal_pools.clj](src/esa390/literal_pools.clj) | Literals and LTORG. |
| [src/esa390/login.clj](src/esa390/login.clj) | Declarative sign-on panels. See CMS-GRID.md. |
| [src/esa390/machine.clj](src/esa390/machine.clj) | external version via machine adapters. |
| [src/esa390/macros.clj](src/esa390/macros.clj) | Macroparameters and text replacement. |
| [src/esa390/mvs/command.clj](src/esa390/mvs/command.clj) | Command ownership, examples and supported operands are documented in COMMAND-LINES.md. |
| [src/esa390/mvs/ispf.clj](src/esa390/mvs/ispf.clj) | TSO line environment, REXX bindings and ISPF panels. |
| [src/esa390/mvs/station.clj](src/esa390/mvs/station.clj) | MVS guest installation and life cycle of address spaces. |
| [src/esa390/mvs/storage.clj](src/esa390/mvs/storage.clj) | Sparse Guest Virtual Addresses and Coalescing Storage Subpool. |
| [src/esa390/mvs/supervisor.clj](src/esa390/mvs/supervisor.clj) | MVS guest with cooperating and time-slice-controlled task change. |
| [src/esa390/mvs/tso.clj](src/esa390/mvs/tso.clj) | Local MVS profiles and TSO sessions. |
| [src/esa390/object_deck.clj](src/esa390/object_deck.clj) | Machine bytes and 80-byte object cards. |
| [src/esa390/opcodes.clj](src/esa390/opcodes.clj) | ESA numerical operation codes. |
| [src/esa390/panel_stream.clj](src/esa390/panel_stream.clj) | Panel source text and binary screen data. |
| [src/esa390/parser.clj](src/esa390/parser.clj) | Decomposition of assembler lines. |
| [src/esa390/privileged.clj](src/esa390/privileged.clj) | Execution boundary between guest and virtual supervisor. |
| [src/esa390/relocations.clj](src/esa390/relocations.clj) | external symbols and address corrections. |
| [src/esa390/rexx/diag.clj](src/esa390/rexx/diag.clj) | CMS REXX/VM diagnostic functions. Fields and boundaries see DIAG.md. |
| [src/esa390/rexx/expression.clj](src/esa390/rexx/expression.clj) | REXX expressions and conversion functions. |
| [src/esa390/rexx/files.clj](src/esa390/rexx/files.clj) | REXX file accesses. |
| [src/esa390/rexx/panel.clj](src/esa390/rexx/panel.clj) | REXX Panel Dialogue. |
| [src/esa390/rexx/parse.clj](src/esa390/rexx/parse.clj) | REXX templates and variable assignment. |
| [src/esa390/rexx/runtime.clj](src/esa390/rexx/runtime.clj) | REXX control flow and ADDRESS. |
| [src/esa390/rights.clj](src/esa390/rights.clj) | See PRIVILEGES.md in the project root. |
| [src/esa390/sections.clj](src/esa390/sections.clj) | CSECT and DSECT processing. |
| [src/esa390/source.clj](src/esa390/source.clj) | OPSYN replacements in the source text. |
| [src/esa390/spool.clj](src/esa390/spool.clj) | virtual input and output queues. |
| [src/esa390/state.clj](src/esa390/state.clj) | Durable VM directory, portable shutdown archive and per-root change counter. |
| [src/esa390/subsystem3270.clj](src/esa390/subsystem3270.clj) | 3270 screen buffers, fields and AID keys. |
| [src/esa390/svc.clj](src/esa390/svc.clj) | SVC catalogue and interchangeable supervisor routines. |
| [src/esa390/syslog.clj](src/esa390/syslog.clj) | See IO-SYSLOG.md in the project root. |
| [src/esa390/tcpip.clj](src/esa390/tcpip.clj) | authorized outbound TCP device, REXX ADDRESS and PIPE stage. |
| [src/esa390/terminal.clj](src/esa390/terminal.clj) | Compatibility with the 3270 subsystem. |
| [src/esa390/transfer.clj](src/esa390/transfer.clj) | File transfer between host computer and CMS. |
| [src/esa390/vsam.clj](src/esa390/vsam.clj) | VSAM catalogue and data set operations. |
| [src/esa390/vse/VSE.mac](src/esa390/vse/VSE.mac) | R4 selects the logical file. See VSE/README.md for the ABI. |
| [src/esa390/vse/batch.clj](src/esa390/vse/batch.clj) | Run JCL jobs and return their output. |
| [src/esa390/vse/station.clj](src/esa390/vse/station.clj) | VSE installation and job transmission. |
| [src/esa390/vse/supervisor.clj](src/esa390/vse/supervisor.clj) | VSE services and phase translation. |
| [src/esa390/vse.clj](src/esa390/vse.clj) | DOS/VSE guest runtime. |
| [src/esa390/vtoc.clj](src/esa390/vtoc.clj) | Table of contents of the CKD disk. |
| [src/esa390/xedit/core.clj](src/esa390/xedit/core.clj) | XEDIT line buffers and commands. |
| [src/esa390/xedit/filelist.clj](src/esa390/xedit/filelist.clj) | Interactive CMS directory, selection, drafts and configurable keys. |
| [src/esa390/xedit/host.clj](src/esa390/xedit/host.clj) | CMS file access of the editor. |
| [src/esa390/xedit/panel.clj](src/esa390/xedit/panel.clj) | XEDIT screen and input fields. |

## CICS/src

| Source | Summary or type |
|---|---|
| [CICS/src/cics/cguest.clj](CICS/src/cics/cguest.clj) | C transactions share the assembler translator and kernel. See CICS-C.md. |
| [CICS/src/cics/compiler.clj](CICS/src/cics/compiler.clj) | CICS translation and binding of installed phases. |
| [CICS/src/cics/region.clj](CICS/src/cics/region.clj) | CICS task guidance and common resource pages. |
| [CICS/src/cics/session.clj](CICS/src/cics/session.clj) | CICS application and subsequent transactions. |
| [CICS/src/cics/tables.clj](CICS/src/cics/tables.clj) | binary CICS tables and field positions. |
| [CICS/src/cics/translate.clj](CICS/src/cics/translate.clj) | Implementation of EXEC CICS in assembler. |

## java

| Source | Summary or type |
|---|---|
| [java/esa390/c/GuestC.java](java/esa390/c/GuestC.java) | /** Parse a bounded integer C dialect into closures over a private guest address space. */ |
| [java/esa390/c/GuestIpc.java](java/esa390/c/GuestIpc.java) | /** One IPC namespace for an MVS C invocation, shared by its guest address spaces. */ |
| [java/esa390/c/GuestTasks.java](java/esa390/c/GuestTasks.java) | /** Owns every real Java worker of one C invocation, including nested workers. */ |
| [java/esa390/c/Heap.java](java/esa390/c/Heap.java) | /** Checked big-endian C objects. Addresses are guest offsets, never JVM pointers. */ |
| [java/esa390/c/NamedIpc.java](java/esa390/c/NamedIpc.java) | /** Station-owned named IPC registry. Its object identity is an IPL generation. */ |
| [java/esa390/c/Streams.java](java/esa390/c/Streams.java) | /** Buffered FILE library. All external operations pass through the current guest driver. */ |
| [java/esa390/c/TcpConnection.java](java/esa390/c/TcpConnection.java) | /** An owned, nonblocking socket with bounded operations. No host socket IDs escape to the guest. */ |
| [java/esa390/cobol/Cobol72.java](java/esa390/cobol/Cobol72.java) | /** A bounded, independent COBOL-72 interpreter. TEXT is a portable ESA390 deck. */ |
| [java/esa390/dasd/ClassicDisk.java](java/esa390/dasd/ClassicDisk.java) | /** Uncompressed single-file Hercules 3390 and 512-byte 3370 images. */ |
| [java/esa390/dasd/Het.java](java/esa390/dasd/Het.java) | /** HET physical chunks. The existing tape layer handles decompression. */ |
| [java/esa390/dasd/HostIO.java](java/esa390/dasd/HostIO.java) | JAVA |
| [java/esa390/dasd/StorageImage.java](java/esa390/dasd/StorageImage.java) | /** Portable ESA390 container. Logical files occupy consecutive whole tracks. */ |
| [java/esa390/dasd/Volume.java](java/esa390/dasd/Volume.java) | /** VM-only track image. One contiguous extent per fixed or variable record dataset. */ |
| [java/esa390/dasd/Vsam.java](java/esa390/dasd/Vsam.java) | /** Logical access methods on ESADASD, independent of the ISA and guest language. */ |
| [java/esa390/dasd/VsamCli.java](java/esa390/dasd/VsamCli.java) | /** Binary-safe access from programs that can launch Java. Each process owns the volume lock. */ |
| [java/esa390/fortran/F77Format.java](java/esa390/fortran/F77Format.java) | /** Parses ANSI F77 edit descriptors independently of the expression lexer. */ |
| [java/esa390/fortran/Fortran77.java](java/esa390/fortran/Fortran77.java) | /** CMS guest compiler and bounded interpreter. No host paths or native programs are exposed. */ |

## test

| Source | Summary or type |
|---|---|
| [test/esa390/accounts.clj](test/esa390/accounts.clj) | Regression tests for accounts. |
| [test/esa390/boot_test.clj](test/esa390/boot_test.clj) | Regression tests for boot. |
| [test/esa390/cics_install_test.clj](test/esa390/cics_install_test.clj) | Regression tests for cics install. |
| [test/esa390/cobol_test.clj](test/esa390/cobol_test.clj) | compile, load, terminal and decimal arithmetic regression tests. |
| [test/esa390/command_test.clj](test/esa390/command_test.clj) | See COMMAND-LINES.md in the project root. |
| [test/esa390/core_test.clj](test/esa390/core_test.clj) | Regression tests for core. |
| [test/esa390/cp_test.clj](test/esa390/cp_test.clj) | Regression tests for cp. |
| [test/esa390/dasd_test.clj](test/esa390/dasd_test.clj) | Regression tests for dasd. |
| [test/esa390/desktop_test.clj](test/esa390/desktop_test.clj) | Repeatable headless swing and stream tests. |
| [test/esa390/eprop_test.clj](test/esa390/eprop_test.clj) | See EPROP.md in the project root. |
| [test/esa390/extensions_test.clj](test/esa390/extensions_test.clj) | See EXTENSIONS.md in the project root. |
| [test/esa390/fortran_test.clj](test/esa390/fortran_test.clj) | Guest FORTRAN regression tests. See FORTRAN.md. |
| [test/esa390/host_io_test.clj](test/esa390/host_io_test.clj) | See IO-SYSLOG.md in the project root. |
| [test/esa390/install_test.clj](test/esa390/install_test.clj) | Regression tests for install. |
| [test/esa390/ispf_test.clj](test/esa390/ispf_test.clj) | MVS guest integration through real services and a simulated keyboard. |
| [test/esa390/list_test.clj](test/esa390/list_test.clj) | Regression tests for list. |
| [test/esa390/module_test.clj](test/esa390/module_test.clj) | Regression tests for module. |
| [test/esa390/mvs_test.clj](test/esa390/mvs_test.clj) | Installation, IPL and task switching through CP. |
| [test/esa390/panel_test.clj](test/esa390/panel_test.clj) | Regression tests for panel. |
| [test/esa390/release51_test.clj](test/esa390/release51_test.clj) | See RELEASE-0.51.md in the project root. |
| [test/esa390/release65_test.clj](test/esa390/release65_test.clj) | Tests for durable terminal profiles, TSO IPC, DIAG and DOS VSAM. |
| [test/esa390/rexx_test.clj](test/esa390/rexx_test.clj) | Regression tests for rexx. |
| [test/esa390/rights_test.clj](test/esa390/rights_test.clj) | See PRIVILEGES.md in the project root. |
| [test/esa390/state_test.clj](test/esa390/state_test.clj) | Cold Boot and Portable State Regression. |
| [test/esa390/stream_test.clj](test/esa390/stream_test.clj) | Regression tests for stream. |
| [test/esa390/system_test.clj](test/esa390/system_test.clj) | Regression tests for system. |
| [test/esa390/tcpip_test.clj](test/esa390/tcpip_test.clj) | actual loopback TCP tests, no external service. |
| [test/esa390/terminal_focus_test.clj](test/esa390/terminal_focus_test.clj) | Five-window controller, password and XEDIT regression tests. See WINDOWS.md. |
| [test/esa390/transfer_test.clj](test/esa390/transfer_test.clj) | Regression tests for transfer. |
| [test/esa390/tso_test.clj](test/esa390/tso_test.clj) | 3270 registration, rights and persistent profiles. |
| [test/esa390/vse_test.clj](test/esa390/vse_test.clj) | Regression tests for vse. |
| [test/esa390/windows_test.clj](test/esa390/windows_test.clj) | See WINDOWS.md in the project root. |
| [test/esa390/xedit_test.clj](test/esa390/xedit_test.clj) | Regression tests for xedit. |

## CICS/test

| Source | Summary or type |
|---|---|
| [CICS/test/cics/region_test.clj](CICS/test/cics/region_test.clj) | Regression tests for region. |

## tools

| Source | Summary or type |
|---|---|
| [tools/c-callable.py](tools/c-callable.py) | PY |
| [tools/check-hercules.sh](tools/check-hercules.sh) | SH |
| [tools/check_docs.py](tools/check_docs.py) | PY |
| [tools/check_html.py](tools/check_html.py) | PY |
| [tools/command-index.clj](tools/command-index.clj) | See COMMAND-INDEX.md in the project root. |
| [tools/documentation.clj](tools/documentation.clj) | Generate the offline reference described in DOCUMENTATION.md. |
| [tools/sample-image.clj](tools/sample-image.clj) | See DOCUMENTATION.md in the project root. |
| [tools/screens.clj](tools/screens.clj) | See DOCUMENTATION.md in the project root. |
| [tools/source_index.py](tools/source_index.py) | PY |
| [tools/test-release.sh](tools/test-release.sh) | SH |
| [tools/test-tls.sh](tools/test-tls.sh) | SH |

## CICS/kernel

| Source | Summary or type |
|---|---|
| [CICS/kernel/resources.asm](CICS/kernel/resources.asm) | File control and queues. See CICS/COMMANDS.md for service IDs. |
| [CICS/kernel/start.asm](CICS/kernel/start.asm) | Authenticate before allocating a task. See CICS/COMMANDS.md. |
| [CICS/kernel/sync.asm](CICS/kernel/sync.asm) | Shared ownership, commit and rollback. See CICS/COMMANDS.md. |

## CMS

| Source | Summary or type |
|---|---|
| [CMS/ASMCALL.C](CMS/ASMCALL.C) | /* C -> assembler: RC is transport status; result is signed R15. |
| [CMS/ASMSVC.EXEC](CMS/ASMSVC.EXEC) | /* REXX - run an assembler caller of SVC 254, and retain its RC. */ |
| [CMS/BUILD.EXEC](CMS/BUILD.EXEC) | /* Batch editor example */ |
| [CMS/CADD.C](CMS/CADD.C) | /* Assembler -> C: two signed fullwords copied by the SVC 254 bridge. |
| [CMS/CALLASM.ASSEMBLE](CMS/CALLASM.ASSEMBLE) | Assembler calls a C integer function via an in-section stub. |
| [CMS/CALLC.C](CMS/CALLC.C) | /* All three guest targets use the same C and REXX sources. */ |
| [CMS/CAPTURE.EXEC](CMS/CAPTURE.EXEC) | /* REXX - trap one CP command, then one CMS command. */ |
| [CMS/CARDS.C](CMS/CARDS.C) | /* C-DEVICES.md: copy complete 80-byte EBCDIC cards without transcoding. */ |
| [CMS/CDEMO.C](CMS/CDEMO.C) | /* Compile with CC CDEMO A. The guest adapter supplies rexx() and svc(). */ |
| [CMS/CICFORM.C](CMS/CICFORM.C) | /* CICS-C.md - retrieve the current transaction's bound screen values. */ |
| [CMS/CICSC.C](CMS/CICSC.C) | /* CICS-C.md - round trip a 32-byte queue record through the kernel. */ |
| [CMS/CLIENT.EXEC](CMS/CLIENT.EXEC) | /* REXX - Load CLIENT STREAM and expose modified fields through the FIELD stem. */ |
| [CMS/CLIENT.PANEL](CMS/CLIENT.PANEL) | PANEL |
| [CMS/CMDSTEM.EXEC](CMS/CMDSTEM.EXEC) | /* REXX - per-command and persistent result stems */ |
| [CMS/CMSG.EXEC](CMS/CMSG.EXEC) | /* REXX */ |
| [CMS/COBARGS.COPY](CMS/COBARGS.COPY) | COPY |
| [CMS/COBCALL.COBOL](CMS/COBCALL.COBOL) | COBOL |
| [CMS/COBDEMO.COBOL](CMS/COBDEMO.COBOL) | COBOL |
| [CMS/COBFILE.COBOL](CMS/COBFILE.COBOL) | COBOL |
| [CMS/COBITEM.COPY](CMS/COBITEM.COPY) | COPY |
| [CMS/COBNUM.COBOL](CMS/COBNUM.COBOL) | COBOL |
| [CMS/COBREAD.COBOL](CMS/COBREAD.COBOL) | COBOL |
| [CMS/COBSUB.COBOL](CMS/COBSUB.COBOL) | COBOL |
| [CMS/COBTABLE.COBOL](CMS/COBTABLE.COBOL) | COBOL |
| [CMS/COLORS.EXEC](CMS/COLORS.EXEC) | /* REXX - show a compiled panel and keep the hidden field private. */ |
| [CMS/COLORS.PANEL](CMS/COLORS.PANEL) | PANEL |
| [CMS/COUNT.REXX](CMS/COUNT.REXX) | /* REXX - Sum the integers from one to the argument. */ |
| [CMS/DDFILE.C](CMS/DDFILE.C) | /* C-DEVICES.md: bind OUT with FILEDEF or ALLOC before running. */ |
| [CMS/DEMO77.FORTRAN](CMS/DEMO77.FORTRAN) | FORTRAN |
| [CMS/DIAGALL.EXEC](CMS/DIAGALL.EXEC) | /* REXX - local DIAG code discovery and payloads */ |
| [CMS/DIAGDEMO.EXEC](CMS/DIAGDEMO.EXEC) | /* REXX - console request, response prefix and storage size */ |
| [CMS/DOT77.FORTRAN](CMS/DOT77.FORTRAN) | FORTRAN |
| [CMS/ENTRY77.FORTRAN](CMS/ENTRY77.FORTRAN) | FORTRAN |
| [CMS/FILELIST.EXEC](CMS/FILELIST.EXEC) | /* FILELIST — open a transient directory, accepting the complete file filter */ |
| [CMS/FLACT.XEDIT](CMS/FLACT.XEDIT) | /* Invoked for the prefix of a selected file */ |
| [CMS/FLINIT.XEDIT](CMS/FLINIT.XEDIT) | /* DIRECTORY profile: FILELIST default keys */ |
| [CMS/FMT77.FORTRAN](CMS/FMT77.FORTRAN) | FORTRAN |
| [CMS/GETPAIR.EXEC](CMS/GETPAIR.EXEC) | /* REXX - right to left within each row, then the next row. */ |
| [CMS/GRAPH.EXEC](CMS/GRAPH.EXEC) | /* REXX */ |
| [CMS/HELLO.EXEC](CMS/HELLO.EXEC) | /* REXX - Write a greeting from the CMS command environment. */ |
| [CMS/HETUNZIP.EXEC](CMS/HETUNZIP.EXEC) | /* REXX - concatenate records per tape file and preserve binary bytes. */ |
| [CMS/HIGH.C](CMS/HIGH.C) | /* C-DEVICES.md: requires more than 16 MiB of configured storage. */ |
| [CMS/IO77.FORTRAN](CMS/IO77.FORTRAN) | FORTRAN |
| [CMS/ISPFDEMO.EXEC](CMS/ISPFDEMO.EXEC) | /* REXX - show a local ISPEXEC panel */ |
| [CMS/ISPFVM.PANEL](CMS/ISPFVM.PANEL) | PANEL |
| [CMS/KEYSET.XEDIT](CMS/KEYSET.XEDIT) | /* REXX - persistent personal XEDIT keys */ |
| [CMS/NOTE.EXEC](CMS/NOTE.EXEC) | /* REXX - compose an offline note, ENTER sends, PF3 cancels. */ |
| [CMS/OFFUSER.EXEC](CMS/OFFUSER.EXEC) | /* REXX - EPROP example. CP checks the target before forwarding. */ |
| [CMS/ONLINE.EXEC](CMS/ONLINE.EXEC) | /* REXX - EPROP example. Return the logged-on user IDs. */ |
| [CMS/PAIR.PANEL](CMS/PAIR.PANEL) | PANEL |
| [CMS/PIPEDEMO.EXEC](CMS/PIPEDEMO.EXEC) | /* REXX */ |
| [CMS/PROFILE.EXEC](CMS/PROFILE.EXEC) | /* REXX - system fallback. Put PROFILE EXEC on your own A disk to override. */ |
| [CMS/PROFILE.XEDIT](CMS/PROFILE.XEDIT) | /* Local editor profile */ |
| [CMS/RECORDS.EXEC](CMS/RECORDS.EXEC) | /* REXX - Round-trip record stems through EXECIO on disk A. */ |
| [CMS/RETVAL.EXEC](CMS/RETVAL.EXEC) | /* REXX - return numbers as strings without losing leading zeros. */ |
| [CMS/RXPANEL.EXEC](CMS/RXPANEL.EXEC) | /* REXX interactive 3278-2 example */ |
| [CMS/SHOWPAIR.C](CMS/SHOWPAIR.C) | /* Print the populated fields in screen order. See RETURNS.md. */ |
| [CMS/SOCKDEMO.EXEC](CMS/SOCKDEMO.EXEC) | /* REXX: IBM-style outbound client. Start a local echo service first. */ |
| [CMS/STAMP.XEDIT](CMS/STAMP.XEDIT) | /* Prefix the current record with its line number */ |
| [CMS/STEMCALL.C](CMS/STEMCALL.C) | /* Display data even when the EXEC returns a warning. */ |
| [CMS/TCPDEMO.C](CMS/TCPDEMO.C) | /* TCPIP.md — run against an operator-enabled echo server. */ |
| [CMS/TCPDEMO.EXEC](CMS/TCPDEMO.EXEC) | /* REXX */ |
| [CMS/TEMPLATE.EXEC](CMS/TEMPLATE.EXEC) | /* REXX - Exercise positional and delimited PARSE templates. */ |
| [CMS/TOTAL.EXEC](CMS/TOTAL.EXEC) | EXEC 2 - add three arguments and branch on the sign. |
| [CMS/panels/VMLOGIN.PANEL](CMS/panels/VMLOGIN.PANEL) | PANEL |
| [CMS/XEDIT.EXEC](CMS/XEDIT.EXEC) | /* Shared CMS editor entry point */ |
| [CMS/include/esa390.h](CMS/include/esa390.h) | /* Region selection is strict. A failed upper allocation returns NULL. */ |
| [CMS/include/mvsipc.h](CMS/include/mvsipc.h) | /* MVS guest IPC: private and named. See MVS-IPC.md and MVS-NAMED-IPC.md. */ |
| [CMS/include/pthread.h](CMS/include/pthread.h) | /* Parallel MVS guest subset. See MVS-PARALLEL.md. */ |
| [CMS/include/semaphore.h](CMS/include/semaphore.h) | /* ESA390 MVS unnamed semaphore subset. Direct errno-style return codes. */ |
| [CMS/include/stddef.h](CMS/include/stddef.h) | /* Reference declarations for the virtual ESA/390 C headers. See C-DEVICES.md. */ |
| [CMS/include/stdio.h](CMS/include/stdio.h) | /* The guest uses opaque stream numbers. No JVM or host descriptor is exposed. */ |
| [CMS/include/stdlib.h](CMS/include/stdlib.h) | /* Runtime-owned storage survives until free or program termination. */ |
| [CMS/include/string.h](CMS/include/string.h) | /* All spans must fit a live guest allocation. */ |

## MVS

| Source | Summary or type |
|---|---|
| [MVS/ASMIX.JCL](MVS/ASMIX.JCL) | /* C -> assembler: RC is transport status; result is signed R15. |
| [MVS/CBATCH.JCL](MVS/CBATCH.JCL) | /* REXX */ |
| [MVS/CICSMVS.JCL](MVS/CICSMVS.JCL) | /* CICS-C.md - round trip a 32-byte queue record through the kernel. */ |
| [MVS/CIO.JCL](MVS/CIO.JCL) | JCL |
| [MVS/CLOCK.C](MVS/CLOCK.C) | /* Use the integer compiler to request the MVS clock. Return R15. */ |
| [MVS/CLOCK.JCL](MVS/CLOCK.JCL) | /* Use the integer compiler to request the MVS clock. Return R15. */ |
| [MVS/HELLO.PANEL](MVS/HELLO.PANEL) | PANEL |
| [MVS/ISPF.PANEL](MVS/ISPF.PANEL) | PANEL |
| [MVS/MSGQUE.C](MVS/MSGQUE.C) | /* FIFO messages retain boundaries and embedded zero bytes. */ |
| [MVS/MSGQUE.JCL](MVS/MSGQUE.JCL) | /* FIFO messages retain boundaries and embedded zero bytes. */ |
| [MVS/MULTI.ASSEMBLE](MVS/MULTI.ASSEMBLE) | Two TCBs share the same ECB. See MVS/README.md for the guest ABI. |
| [MVS/MVSBOOT.asm](MVS/MVSBOOT.asm) | ASM |
| [MVS/MVSDEMO.JCL](MVS/MVSDEMO.JCL) | JCL |
| [MVS/NATIVE.C](MVS/NATIVE.C) | /* Two native guest tasks, sharing globals and a native mutex. */ |
| [MVS/NATIVE.JCL](MVS/NATIVE.JCL) | /* Two native guest tasks, sharing globals and a native mutex. */ |
| [MVS/NIPCCLI.C](MVS/NIPCCLI.C) | /* Job 2: open Job 1's named IPC resources, exchange binary data. */ |
| [MVS/NIPCCLI.JCL](MVS/NIPCCLI.JCL) | /* Job 2: open Job 1's named IPC resources, exchange binary data. */ |
| [MVS/NIPCCLR.C](MVS/NIPCCLR.C) | /* Optional cleanup after failed/cancelled demo jobs. Stop them first. */ |
| [MVS/NIPCCLR.JCL](MVS/NIPCCLR.JCL) | /* Optional cleanup after failed/cancelled demo jobs. Stop them first. */ |
| [MVS/NIPCSRV.C](MVS/NIPCSRV.C) | /* Job 1: publish three named IPC objects and wait for Job 2. */ |
| [MVS/NIPCSRV.JCL](MVS/NIPCSRV.JCL) | /* Job 1: publish three named IPC objects and wait for Job 2. */ |
| [MVS/PIPEIPC.C](MVS/PIPEIPC.C) | /* Bounded binary byte stream with inherited process endpoints and EOF. */ |
| [MVS/PIPEIPC.JCL](MVS/PIPEIPC.JCL) | /* Bounded binary byte stream with inherited process endpoints and EOF. */ |
| [MVS/POSIX.C](MVS/POSIX.C) | /* Two POSIX-style threads must both arrive before the first join. */ |
| [MVS/POSIX.JCL](MVS/POSIX.JCL) | /* Two POSIX-style threads must both arrive before the first join. */ |
| [MVS/PROCCTL.C](MVS/PROCCTL.C) | /* Suspend, resume, inspect and terminate one isolated guest process. */ |
| [MVS/PROCCTL.JCL](MVS/PROCCTL.JCL) | /* Suspend, resume, inspect and terminate one isolated guest process. */ |
| [MVS/PROCESS.C](MVS/PROCESS.C) | /* Processes run asynchronously with fresh globals and private heaps. */ |
| [MVS/PROCESS.JCL](MVS/PROCESS.JCL) | /* Processes run asynchronously with fresh globals and private heaps. */ |
| [MVS/PTHREAD.ASSEMBLE](MVS/PTHREAD.ASSEMBLE) | ASSEMBLE |
| [MVS/SHARED.ASSEMBLE](MVS/SHARED.ASSEMBLE) | ASSEMBLE |
| [MVS/SHMEM.C](MVS/SHMEM.C) | /* True shared storage mapped independently in two guest address spaces. */ |
| [MVS/SHMEM.JCL](MVS/SHMEM.JCL) | /* True shared storage mapped independently in two guest address spaces. */ |
| [MVS/SYNC.C](MVS/SYNC.C) | /* A semaphore gates work; a condition variable announces completion. */ |
| [MVS/SYNC.JCL](MVS/SYNC.JCL) | /* A semaphore gates work; a condition variable announces completion. */ |
| [MVS/TASK.mac](MVS/TASK.mac) | Educational MVS macros with register ABI documented in MVS/SESSION.md |
| [MVS/TRAP.EXEC](MVS/TRAP.EXEC) | /* REXX - collect TSO and CP responses without trapping SAY. */ |
| [MVS/samples/CMDSTEM.EXEC](MVS/samples/CMDSTEM.EXEC) | /* REXX - MVS/TSO one-shot and persistent command output */ |
| [MVS/samples/HELLO.EXEC](MVS/samples/HELLO.EXEC) | /* REXX */ |
| [MVS/samples/SHOWMAP.EXEC](MVS/samples/SHOWMAP.EXEC) | /* REXX: compile HELLO as COPY before running this sample */ |
| [MVS/samples/TSOIPC.EXEC](MVS/samples/TSOIPC.EXEC) | /* REXX - run a TSO named IPC C image with captured command output */ |

## VSE

| Source | Summary or type |
|---|---|
| [VSE/ASMIVSE.JCL](VSE/ASMIVSE.JCL) | JCL |
| [VSE/CBUILD.JCL](VSE/CBUILD.JCL) | JCL |
| [VSE/CICBUILD.JCL](VSE/CICBUILD.JCL) | JCL |
| [VSE/CICPAN.ASSEMBLE](VSE/CICPAN.ASSEMBLE) | Example panel flow. See CICS/COMMANDS.md for task handoff. |
| [VSE/CICSVSE.JCL](VSE/CICSVSE.JCL) | JCL |
| [VSE/COMPILE.JCL](VSE/COMPILE.JCL) | JCL |
| [VSE/COPYJOB.JCL](VSE/COPYJOB.JCL) | JCL |
| [VSE/FETCH.JCL](VSE/FETCH.JCL) | JCL |
| [VSE/HELLOV.ASSEMBLE](VSE/HELLOV.ASSEMBLE) | Print one line through the VSE supervisor and end the job. |
| [VSE/RUNV.JCL](VSE/RUNV.JCL) | JCL |
| [VSE/VCLIENT.ASSEMBLE](VSE/VCLIENT.ASSEMBLE) | Insert a customer row using the VSAM service. |
| [VSE/VCOPY.ASSEMBLE](VSE/VCOPY.ASSEMBLE) | Copy 80-byte records until GET reports end of input. |
| [VSE/VSJOB.JCL](VSE/VSJOB.JCL) | JCL |
| [VSE/VSPACK.JCL](VSE/VSPACK.JCL) | JCL |

## examples

| Source | Summary or type |
|---|---|
| [examples/VsamRead.java](examples/VsamRead.java) | /** Demonstrate keyed access to the DEMO.CLIENTS cluster. */ |
| [examples/add.asm](examples/add.asm) | Add the two fullwords addressed through R12 and store the result. |
| [examples/answer.asm](examples/answer.asm) | Return a sample result to the module caller. |
| [examples/bind.jcl](examples/bind.jcl) | JCL |
| [examples/cc.asm](examples/cc.asm) | Test the condition code set by comparing R2 with R3. |
| [examples/check_deck.py](examples/check_deck.py) | PY |
| [examples/client.asm](examples/client.asm) | Load a named STREAM from CMS before displaying its fields. |
| [examples/cms.clj](examples/cms.clj) | Example of decoding the CMS-SVC parameters. |
| [examples/cms_lab.clj](examples/cms_lab.clj) | Example of CMS Lab. |
| [examples/console_preview.clj](examples/console_preview.clj) | Example of Console Preview. |
| [examples/cp.clj](examples/cp.clj) | Example of users, sessions and virtual devices. |
| [examples/fields.asm](examples/fields.asm) | Map record fields without allocating bytes in the program. |
| [examples/float_macro.asm](examples/float_macro.asm) | Expand the floating-point example before encoding. |
| [examples/fortran.asm](examples/fortran.asm) | DOUBLE PRECISION DOT PRODUCT, THREE COMPONENTS |
| [examples/host.asm](examples/host.asm) | Exercise the interface between guest code and host services. |
| [examples/interpreter.clj](examples/interpreter.clj) | Example of IR interpreter command cycle. |
| [examples/multi.asm](examples/multi.asm) | Multiple sections for the deck test. See docs/OBJECT-DECK.md. |
| [examples/mvs.jcl](examples/mvs.jcl) | JCL |
| [examples/operator.asm](examples/operator.asm) | Issue a request from a guest to the operator. |
| [examples/order.asm](examples/order.asm) | Use VSAM services to access order records. |
| [examples/panel.asm](examples/panel.asm) | Demonstrate the panel macros and terminal I/O. |
| [examples/preview.clj](examples/preview.clj) | Example of preview. |
| [examples/record.asm](examples/record.asm) | Access the sample data one record at a time. |
| [examples/record.jcl](examples/record.jcl) | JCL |
| [examples/services.clj](examples/services.clj) | Example of services. |
| [examples/step.clj](examples/step.clj) | Example of step. |
| [examples/svc.clj](examples/svc.clj) | Example of SVC catalogue and interchangeable supervisor routines. |
| [examples/terminal.clj](examples/terminal.clj) | Example of compatibility with the 3270 subsystem. |
| [examples/volumes.clj](examples/volumes.clj) | Example of volumes. |
| [examples/vsam.asm](examples/vsam.asm) | Use the VSAM macros to address the sample cluster. |
| [examples/vsam.clj](examples/vsam.clj) | Example of VSAM catalogue and data set operations. |
| [examples/vsam.jcl](examples/vsam.jcl) | JCL |
| [examples/vsam.py](examples/vsam.py) | PY |
| [examples/vse.jcl](examples/vse.jcl) | JCL |
| [examples/vtoc.clj](examples/vtoc.clj) | Example of table of contents of the CKD disk. |

## native

| Source | Summary or type |
|---|---|
| [native/ipl.asm](native/ipl.asm) | Load the initial execution state from the startup volume. |
| [native/vm370.py](native/vm370.py) | PY |

