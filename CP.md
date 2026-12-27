# ESA/390 0.13.0 · Control Program

## Operator startup in 0.82.4

The temporary OPERATOR session executes SYSPROF EXEC A on its dedicated
disk at IPL. MAIN can edit the same file with XEDIT SYSPROF EXEC D.
Only the automatically invoked profile receives the AUTOLOG handler.

| REXX in SYSPROF | Meaning |
| --- | --- |
| `ADDRESS CP 'AUTOLOG VSE'` | Start the installed VSE guest disconnected. |
| `ADDRESS CP 'AUTOLOG MVSG'` | IPL the MVS guest from its configured address. |
| `ADDRESS CP 'AUTOLOG MVSG TSO'` | Optional MVS-only keyword. Personal TSO login remains separate. |

Use the installed guest IDs. AUTOLOGON is not a supported alias.
Check CP QUERY NAMES after IPL. DSC is the expected disconnected state.
See the [profile example](CMS/SYSPROF.EXEC) and [0.82.4 command guide](README-0.82.4.md).

[Full-screen FILELIST and CP user commands](FILELIST.md)

[EPROP, SMSG and MSG ALL](EPROP.md) · [Permissions](PRIVILEGES.md) · [I/O-Threads](IO-SYSLOG.md)


The local CP manages users, guest states and minidisks. The command language is based on VM/CMS. CREATE, CHANGE, DROP and the simplified assignments are separate management commands. The console is exclusively for the local operator. Password and LOGIN protect individual accounts. The local operator console itself remains privileged. For restricted access see SYSTEM.md. Anyone who can operate the console can call up the administration with OPERATOR and select any active session with SWITCH. The method is suitable for a simulator with a trustworthy operator.

## Starting

The unpacked project directory is the working directory. JDK 17 or later and Clojure CLI or Leiningen are required. With Leiningen, the Java classes are automatically compiled.

```sh
lein test
lein run -m esa390.console cp-home
```

Alternatively with Clojure CLI on macOS or Linux

```sh
sh build-java.sh
clojure -M -m esa390.core-test
clojure -M examples/cp.clj
clojure -M -m esa390.console cp-home
```

The example creates its own temporary directory. A console run stores the users and assignments in cp-home/cp.edn. Existing disks are not overwritten. Run the following example once in an empty working directory. After a restart, LOGON and QUERY are sufficient.

```text
FORMAT PACK01 ECKD 4 pack.3390
REGISTER PACK01 ECKD pack.3390
FORMAT BLOCK1 FBA 2048 block.3370
REGISTER BLOCK1 FBA block.3370
CREATE USER HARRY 1M 8M
CREATE USER MARIA 1M 4M
CHANGE USER MARIA STORAGE 2M
ASSIGN DISK HARRY 191 PACK01 1 2 RW
ASSIGN DISK MARIA 191 BLOCK1 2 1024 RW
LINK DISK HARRY 191 MARIA 192 R
QUERY USERS
LOGON MARIA
SET SMSG ON
LOGON HARRY
DEFINE STORAGE 2M
QUERY STORAGE
MSG MARIA Good morning!
SMSG MARIA STATUS READY
SWITCH MARIA
RECEIVE MSG
RECEIVE SMSG
QUERY DISK
LOGOFF
SWITCH HARRY
NOTE MARIA The file is available on disk 192.
LOGOFF
EXIT
```

After restarting with the same CP directory

```text
LOGON MARIA
RECEIVE NOTE
LOGOFF
QUERY USER MARIA
EXIT
```

## Password changes

At an authenticated ESA/390 VM/CMS terminal, an authorized administrator can enter:

    CP PASSWORD DEV

The command accepts only the user identifier. Enter the new password in the separate protected field and press Enter; Escape cancels. Password text is never a third operand. `PASSWORD DEV` is the short form, and `MSG OPERATOR PASSWORD DEV` or `CP MSG OPERATOR PASSWORD DEV` selects the delegated MSG route. The target VM must be logged off, and the existing [CP permissions](PRIVILEGES.md) apply. The local trusted CP text console likewise prompts separately. From a non-interactive program use the authorized password API instead of embedding credentials in command strings. See [CP command lines](COMMAND-LINES.md) for additional examples.

## List and equipment allocation

| Operator command | Effects |
|---|---|
| CREATE USER id size [max] | Create the user. Without max, size is considered an upper limit |
| CHANGE USER id STORAGE size [max] | Change the standard and optional maximum. The user must be logged out |
| DROP USER id | Logged-out users whose notes in the input, assignments and dependent links are removed. Images and data are preserved |
| QUERY USERS | List configured IDs (legacy ESA390 behavior) |
| QUERY USER id | Show local console status |
| QUERY DIRECTORY [id] | ESA390 VM extension for inspecting persistent definitions, including offline users |
| FORMAT volser CKD/ECKD/FBA units path | Create a new record. Use one of the three type names |
| REGISTER id type path | Enter the existing image under an internal name. Type CKD, ECKD, FBA or JCL |
| ASSIGN DISK id vdev pack start length R/RW | Exclusively assigning area. Specify R or RW |
| LINK DISK owner src target dst R | Set up direct read-only mapping on the owner’s mini-disk |
| DETACH DISK id vdev | Remove the read-only link |
| DROP DISK id vdev’ | Remove all dependent links and assignment |
| LOGON id, SWITCH id, OPERATOR | Start a new session, select active session or call administration |
| EXIT | All sessions and the CP close |

Device addresses are hexadecimal, start and length decimal. The units are cylinders for CKD and ECKD, blocks for FBA. Start 0 is allowed and then contains the volume identifier depending on the range. For data areas on newly formatted images, at least cylinder 1 or block 2 is recommended. The assignment translates relative addresses. It does not generate separate VOL1 identifiers per sub-area. When reassigning an old area, the next user sees the existing data. DROP does not delete them safely.

The directory stores absolute image paths and notes in plain text. The CP directory and images must remain under the control of the operator. A filelock prevents a second CP process on the same directory. Within the process, the operations are serialized. Do not exchange images during operation or describe them externally.

## Guest orders

| Commander | Behaviour |
|---|---|
| QUERY USERID, QUERY STORAGE, QUERY DISK, QUERY SMSG | Retrieve your own identity, memory, devices or SMSG status |
| DEFINE STORAGE 4M | Reset guest CPU and memory. Applies to LOGOFF. Values 64K to 64M, limited by the user maximum |
| MSG id Text | Direct [screen message](COMMANDS.md) for a logged-in user with an active 3270 window |
| SET SMSG ON or SET SMSG OFF | Receive special program messages. Standard is OFF |
| SMSG id Text | Separate program queue of the registered recipient |
| NOTE id Text | Single-line CMS-like note, even to logged-out users. No editor or RSCS shipping |
| RECEIVE MSG, RECEIVE SMSG, RECEIVE NOTE | Empty each queue. Direct screen messages are acknowledged with Enter |
| LOGOFF | Discard session, CPU, guest RAM and live messages |

Notes will survive a restart. Live messages are not stored permanently. The text length is limited to 4096 characters. The local console processes user names without distinction of upper case and lower case. Each user has at most one active session. Sufficient JVM-Heap for all active guests and temporary storage copies.

## Java disks and interoperability

The uncompressed 3390 file has a 512-byte header CKD_P370, 15 heads and 56832 imagebytes per track. Java reads and writes Home Address, R0, Count, Key and Data. Larger records must fit into the track image. There is no exact physical calculation of all device-specific distances. Individual files with normal CCHH addresses are supported. The 3370 file is a linear image with 512 bytes per block. In the FBA images generated here, VOL 1 is in the second block. The type FBA is not reliably automatically recognizable in foreign Raw files.

ECKD uses the same 3390 file. esa390.classic/define-extent and locate-record model the logical range selection with access control. There is no full execution of binary CCW chains, no controller or sense emulation, no IPL of an original IBM system, and no support for CCKD, CFBA, shadow files, or shared images. Neither FORMAT nor ASSIGN generates a bootable guest operating system or a full IBM VTOC.

The test tools/check-hercules.sh requires the separate Hercules package with dasdinit and dasdcopy in the search path. He compares new 3,390 images with two cylinders and 3,370 images with 128 blocks directly with the Hercules outputs. After that, a key set or block is changed, the media is copied by Hercules and the copies are compared byte-by-byte. Tested with Hercules 3.13. The images in the temporary test folder are removed from the script.

## Clojure and Guest Access

```clojure
(require '[esa390.cp :as cp])
;; According to the console example, with the console closed
(with-open [host (cp/open! "cp-home")]
  (let [a (cp/logon! host "HARRY")
        b (cp/logon! host "MARIA")]
    (cp/io! host a "191" :write 0 0 1 [42] [1 2 3])
    (prn (cp/io! host b "192" :read 0 0 1))
    (cp/io! host b "191" :write-block 0 (repeat 512 64))
    (prn (take 8 (cp/io! host b "191" :read-block 0)))))
```

The functions admin!, logon! and register! are only intended for the host. Guest code receives the CPU of its session via cp/run!. cp/load! and cp/peek-memory transmit bytes. SVC 202 accepts a fenced EBCDIC token list for MSG, SMSG, NOTE, RECEIVE, SET and QUERY. Returns are available under :response. This is a local bridge, not a complete CMS linkage.

| Private call | Registered registers |
|---|---|
| Read SVC 250 | R0 buffer capacity, R1 destination address, R2 device address, R3 relative block or cylinder, additionally R4 head and R5 set number for CKD |
| SVC 251 Write | As in reading, R0 useful length and R1 source address |

If successful, 0 is in R15, while reading the length is in R0. An FBA write access requires 512 bytes. The private CKD write call sets an empty key. For keys, use the function cp/io!. Errors are reported as exceptions. The private SVC numbers are not IBM CP commands.

The existing JCL layer continues to use ESADASD. Register such an image under REGISTER WORK JCLarbeit.img and assign it completely with ASSIGN DISK HARRY 200 WORK 0 1 RW. After that, call via (CP/job! host a "200" :MVS source) or :VSE. Raw CKD/FBA media and IBM data stocks on these media are different levels. The JCL interpreter does not manage real IBM DSCBs.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)

## DOS/VSE VSAM volumes

Use the authorized CP operator command `INSTALL VSAM userid address serial cylinders catalog` to provision an additional private DOS VSAM pack on an installed VSE guest; see [DOS VSAM](DOS-VSAM.md). The target must be offline.
