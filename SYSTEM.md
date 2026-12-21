# ESA/390 0.13.0 · Screen and system services

[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


## Two separate modes of operation

The Clojure VM interprets its own intermediate code. It has a local screen and its own system services. For a real IPL, the separate Python tool Hercules launches with four historic VM/370 disks and a TN3270 client. The two systems do not share users, main memory, or ongoing sessions. VM/370 runs in S/370 mode. The test is not proof of booting z/OS or VM/ESA.

## Starting Local 3270

JDK 17 or later with desktop support, Clojure CLI and a project directory with write access are required. Then, the ensuing ensuing `lein test` Java compilation. The password-protected login needs a real terminal with Java System.console().

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/terminal.clj
clojure -M examples/services.clj
clojure -M -m esa390.console cp-home
```

Perform once in the operator console. PASSWORD and LOGIN request the password separately without echo.

```text
CREATE USER HARRY 1M 8M
PASSWORD HARRY
LOGIN HARRY
SCREEN
```

Into the green window `QUERY STORAGE` Write and press Enter. PF3 closes the window. SCREEN initializes the local command mask. SCREEN GUEST instead shows the guest’s data stream. ESC means CLEAR. F1 to F12 correspond to PF1 to PF12. Switching together with F1 to F12 delivers PF13 to PF24. Tab searches for an unprotected field. The display shows an excerpt of long answers. RECEIVE and READ take messages and files completely. For long content, use the text console.

### 3278 Model 2

24 rows, 80 columns, EBCDIC Cp037. The implementation processes write, erase/write, erase/write alternate with the same geometry, WCC for keyboard sharing and MDT reset, as well as SBA, SF, IC, PT, RA and EUA in basic forms. The field attributes shall take into account input protection, numerical input, brightness, hidden characters and MDT. The Read Modified response contains AID, cursor address, and modified fields with SBA. Simple PA and CLEAR answers are short. The API operates at the data stream level. It is not a separate TN3270E server. In particular, extended attributes, complete error and keyboard states, and partitions are missing.

| Private VM call | Behaviour |
|---|---|
| SVC 248 | R1 indicates the output stream including command and WCC, R0 contains the byte number |
| SVC 249 | R1 points to the response buffer, R0 contains the capacitance. Success delivers length in R0 and 0 in R15. R15 = 4 does not mean an input |

`examples/terminal.clj` writes a mask, enters HARRY and checks the data path. `examples/preview.clj` renders a selection from the real start protocol with your own renderer. 3270-IPL.png is this reconstruction. The historical guest's live console uses x3270 or s3270.

## Access and permissions

The operator console and the entire hosting process are trustworthy. You have access to all sessions. For a single restricted user after quitting this console in the same directory `clojure -M -m esa390.guest cp-home HARRY` start. A user without a password cannot use this frontend. Existing accounts without a password remain available only via LOGON in the operator context. Logged-in users before a password change.

Passwords with 12 to 512 characters are processed with PBKDF2-HMAC-SHA256, 600,000 iterations and 16 random salt bytes each. Directory, notes and spool content are unencrypted. Access to the work folder and the host shell must protect the operator outside the simulation. The implementation is not a multi-tenant security boundary.

`SET PRIVILEGE HARRY OPERATOR` Allows commands such as `ADMIN QUERY USERS`. `SET PRIVILEGE HARRY USER` Remove the entitlement. The user is standard. The two roles do not replace IBM privilege classes. The local operator can still manage directly.

## FBA and CMS file commands

The following commands require a logged-out, already created user HARRY. FORMAT creates a new file. For the example, use a free device name.

```text
FORMAT DATA01 FBA 2048 cms.3370
REGISTER DATA FBA cms.3370
ASSIGN DISK HARRY 191 DATA 2 2046 RW
LOGIN HARRY
CMSFORMAT 191
ACCESS 191 A
WRITE TEST TEXT A Good morning!
FILELIST A
TYPE TEST TEXT A
RELEASE A
```

CMSFORMAT only works on unwritten FBA areas from block 2. At the next login, ACCESS is enough. ERASE TEST TEXT A removes a file. CPFS is a separate text file system with two alternating generations and CRC32, maximum 4 MiB per generation. The capacity limit includes the EDN management share. The local commands do not support original CMS-FST and ADT structures. File modes and access rights are checked on each access. Raw accesses to the same minidisk can destroy the file system.

## Reader, Punch and Printer

```text
SPOOL PUNCH TO HARRY
SPOOL PUNCH CLASS A
PUNCH Karte 1|Karte 2
QUERY RDR
READ RDR A
SPOOL PUNCH TO OFF
SPOOL PRT COPIES 2
PRINT First line|Second line
QUERY PRT
READ PRT
```

RDR, PUN and PRT have separate persistent queues. A vertical line separates records. The programs accept a maximum of 80 characters per card and 132 per print line. SPOOL PUN HOLD or NOHOLD affects new files. HOLD, FREE and PURGE expect a file number. TRANSFER followed by number and user forwards to its reader. DRAIN RDR and START RDR block or activate the extraction. READ delivers the next shared copy and consumes it. Limits are 1000 files in total and 10000 sets per file.

An input deck from the reader can be used with `SUBMIT 200 MVS` or `SUBMIT 200 VSE` on an ESADASD disk under 200 assigned. The job is only taken from the reader queue after successful processing. Each SYSOUT output appears as a printer file. Test example at test/esa390/system_test.clj, reader-job. No complete emulation of JES, RSCS, POWER, device glitches, remote spooling, or crash-proof transaction between job and queue.

## CPU planning

`cp/submit!` It is a Java future. Four workers run independent guest runs in parallel. A second simultaneously running job of the same session is rejected. Device access and directory changes are serialized. The test uses a common CyclicBarrier for two actually simultaneously active guests. The pool operates at program level without preemptive VM time slices. The step limits of the interpreter still apply.

## CCW and VTOC

`esa390.channel/start!` receives CP, session, device address as a string and the address of the first 8-byte CCW in the guest. Support is provided for synchronous format-0 command chains with DEFINE EXTENT 63, LOCATE RECORD 47 and READ DATA 06/86 and DEFINE EXTENT 63, respectively. WRITE DATA 05/85 (hex). The guest addresses are 24 bits wide. Each locate concerns exactly one existing set with a suitable length. The example in system_test.clj checks reading, writing and writing prohibitions. Not implemented are complete sense data, IDA, TIC, data chaining, interruptions and real multitrack continuation. The local implementation is not a complete ECKD controller.

`clojure -M examples/vtoc.clj` requires the external Hercules program dasdload in the PATH. It creates a new 3390 disk with real VTOC and checks the result via the Java reader. The clojure function vtoc/catalog tracks VOL1 to the format 4-DSCB and reads the directory. Format 1 provides file names, primary extents, set format, set and block length. Other DSCBs are retained as raw data. vtoc/create! generates new empty sequenced FB files via the external tool. No in-place free space management, no extension of existing VTOCs, no full index or format 3 support.

## VM/370 to start with Hercules

Python 3, Hercules 3.13 with the 3270 and CKD modules and s3270 for automatic testing or x3270 for a desktop window are required. The local TCP port 33270 must be free. The consoles are only tied to 127.0.0.1. On shared computers, other local processes can reach them. Use the test system in an isolated environment.

```sh
python3 native/vm370.py ./vm370-archives --fetch --test
python3 native/vm370.py ./vm370-archives
```

The --fetch option unloads the four historical archives [Andy Norries VM/370 Four Pack on ibiblio](https://www.ibiblio.org/jmaynard/) and checks the SHA-256 values recorded in native/volumes.sha256. The archives are not part of this ZIP. Alternatively, place the four ZIPs manually in the specified directory. If necessary --modules with the Hercules module directory supplement. The included VM/370 profile uses S/370, 16 MiB, four 3350 disks, 3270, reader, punch and two printers. The guest starts from the device 0249. In interactive operation, answer the time question with NO and the start question with COLD. After HOLDING, press the CLEAR button. Enter SHUTDOWN to exit and close the window only after confirmation.

Each start unpacks fresh, temporary disk copies. All changes to the historical guest are lost after finishing. The test automates the operation, queries QUERY USERS and waits for SHUTDOWN COMPLETE. native/IPL.txt contains the consecutive terminal outputs of the test. The backend uses Hercules for channel programs and the classic VM/370 system software. The boot of the 3350 disks does not check 3390 ECKD special functions. Your own CP remains separate from it.

## References

- [IBM 3270 Data Stream Programmer’s Reference](https://www.bitsavers.org/pdf/ibm/3270/GA23-0059-0_3270_Data_Stream_Programmers_Reference_Jan1981.pdf)
- [IBM CMS User’s Guide](https://www.ibm.com/support/pages/zvm/library/720pdfs/72626604.pdf)
- [Linux s390 ECKD device structures](https://github.com/torvalds/linux/blob/master/drivers/s390/block/dasd_eckd.h)
- [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
