# ESA390 0.26 · Host-I/O and SYSLOG

The virtual operator starts the service SYSLOG with CP. This account does not have an interactive login and no CMS disks. For an existing user of the same name, the start stops in order to preserve his data. In this case, before upgrading, secure the account in the old system and migrate to another identifier. Copy directories only when the CP is closed.

    QUERY IO
    SMSG SYSLOG LOG 100
    QUERY RDR
    READ RDR L
    CP SMSG SYSLOG ERRORS 20
    READ RDR L

LOG provides the latest entries in time sequence. ERRORS restricts the selection to errors. MINE shows its own entries, even for administrators. ALL requires full rights or SYSLOG ALL. GET before the selection word is optional. The upper limit is 1000 entries per query, standard 100. READ RDR L consumes the oldest free reader file of the L class. The return is a snapshot. The service never reads a path given by the sender.

SYSLOG.LOG is next to cp.edn. From 1 MiB onwards, the file is backed up as SYSLOG.1.LOG and replaced the previous generation. The two generations are making a new start. UTC, severity, user identification and event code are retained. For direct MSG, recipients and delivery status are logged. Message texts, error texts, file contents and passwords are not adopted. Logged are CP start and end, login, log-out, FORCE, selected changes, orders with RC and errors of command and guest processing. The service is not a seamless audit. If the log fails itself, a message appears on stderr.

## Physical Path

CMS file system and SVC 250/251 achieve ClassicDisk for FBA, CKD and ECKD. VSE-SVC 0, 240 and 241 as well as VSAM 247 and CICS publication use the disk adapters. Volume and ClassicDisk open the actual Java channels via [HostIO.java](java/esa390/dasd/HostIO.java). CP directories, readers, transfers and object cards use the same channel through [host_io.clj](src/esa390/host_io.clj). The terminal has its own event path.

From 0.29 onwards, each request will receive its own short-lived thread ESA390-IO-<number>. Java 21 and later use virtual threads, Java 17 to 20 each use a daemon platform thread. QUERY IO shows the actual selected operating mode with :virtual. The host limits the number of open external orders to 512.

Each open device channel has its own FIFO. A second operation on the same channel begins only after the previous one has been completed, even in the event of error or abort. Various devices can work independently. General file services including CP metadata and SYSLOG use a common FIFO. The logical CP and file locks are maintained.

submit! delivers a Future. call! waits for the conclusion and passes on the exception. The calling guest keeps his buffer until the finished message. Interruptions do not close a foreign channel. Nested physical orders use their own thread in the current order and do not wait for its FIFO again. Such an order may not request a CP, device or swing lock. For nested orders, always wait for the finished message. Logical transactions, SYNCPOINT and the register conventions remain with the caller.

QUERY IO shows completed and failed requests and :queued the number of open external orders including ongoing operations for this JVM. The controller affects the emulated file operations. Platform-internal accesses such as class loading, file selection, path checks and external Hercules processes remain outside.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
