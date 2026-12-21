# ESA/390 0.51.0

## Start and upgrade

Use Java 17 or later. Back up the entire stopped state directory before upgrading. Upgrade client and host together. Old terminals do not implement session port negotiation. The supplied lab image is optional. Do not copy it over your existing system.

    java -jar ESA390-0.51.0.jar
    POWER ON
    IPL 249
    START SCREEN 3

Use PASSWORD MAIN and PASSWORD OPERATOR on a fresh machine before signing on. Each user ID can be active once. Provision separate accounts for additional guests. The project still uses its own 3270 protocol and ESADASD formats.

## Editor

Insert toggles INS and OVR in the data area. OVR is the initial mode. The position is one-based and excludes the prefix. A 73-character viewport scrolls horizontally when typing across its edge. PF10 and PF11 scroll left and right. Inserting shifts the complete record, including hidden characters. Home selects the command line.

CMS defaults to F 80 for members without attributes. Use SET RECFM V or SET RECFM F and SET LRECL 132 in XEDIT. The attributes travel with the CPFS member on save. CMS retains text and line boundaries without adding visible spaces to short fixed-format lines. The maximum applies to both formats. Exceeding it keeps the buffer editable. SAVE, S, FILE, FF, PF6 and PF12 check all rows before writing. XEDIT reports RC 12 and a line number on overflow. Shorten the record or adjust the CMS limit.

TSO supports ALLOC DEMO.DATA V 132 and ALLOC DEMO.CARDS F 80. EDIT reads the directory attributes. An unallocated target defaults to F 132. ISPF keeps the data set format unchanged in the editor. ESADASD reserves a maximum-size slot per variable record and stores its actual length in two bytes. A new V entry requires version 0.51 or newer to reopen that volume. Existing F entries retain the previous layout.

## Terminal ports

Local LOGIN, LOGON, TSO and START SCREEN 1 through 30 use independent loopback connections. LOGOFF clears the guest state and returns to a new login panel on the same connection. Closing a window releases its endpoint. The server binds to the first free port in the configured inclusive range. If no port is available the new connection fails.

    java -Desa390.port.min=5001 -Desa390.port.max=5061 -jar ESA390-0.51.0.jar
    NET3270 START 3270
    java -jar ESA390-0.51.0.jar --terminal 127.0.0.1 3270

Run NET3270 after IPL on the host. Run the final line on a client. The broker supplies a port and a one-use ticket. The new connection must come from the same IP address and present the ticket. Allow both broker and session ports in private network configurations. See EXTENSIONS.md for mutual TLS. A conventional TN3270 client cannot use this protocol.

## Portable image

A clean shutdown after IPL writes shutdown.zip and one system.3390 inside the state directory. Working files remain authoritative while the VM runs. The image is a checkpoint. It does not reflect uncommitted changes or enforce an online quota. Preserve the working directory after any error. A failed image write leaves the previous image intact. The model and allocation mode are retained on subsequent writes unless overridden.

| Model | Cylinders | Heads | Bytes per track | File limit |
|---|---:|---:|---:|---:|
| 3390-1 | 1,113 | 15 | 56,664 | 946,005,480 |
| 3390-2 | 2,226 | 15 | 56,664 | 1,892,010,960 |

The first track holds the directory. Each member starts on a track boundary. Variable images end at the last allocated track. Fixed images have the full logical length and may be sparse on the host. The inner ESADASD volumes keep their existing 65,536-byte track slots. This is a project-specific container, incompatible with raw IBM or Hercules CKD images.

    java -Desa390.image.model=2 -Desa390.image.mode=fixed -jar ESA390-0.51.0.jar
    java -Desa390.image.model=1 -Desa390.image.mode=variable -jar ESA390-0.51.0.jar

The image contains CMS minidisks, registered DASD including VSAM in its owning volume, OS, MVS and VSE volumes, CP metadata, spool queues and managed tape files. Store HET or AWS files directly in the state directory with simple filenames and lowercase extensions for inclusion. Mounting a tape from an external directory does not import it. Reader, punch and printer snapshots mirror the queue state in cp.edn. Treat images like the original system directory because they contain account data.

## Try the included image

From the unpacked esa390 directory run the following. Choose a destination that does not exist. Restore validates each member's CRC and creates a new working directory. Use only trusted images.

    java -cp ESA390-0.51.0.jar esa390.dasd.StorageImage list examples/system.3390
    java -cp ESA390-0.51.0.jar esa390.dasd.StorageImage restore examples/system.3390 lab51
    java -jar ESA390-0.51.0.jar --state-dir lab51

The example includes CMS A/B/C, the IPL disk, OS001, MVS001 with DEMO.KSDS, VSE001, a variable DEMO.TEXT on each sample data volume, demo.het and empty spool queues. To reproduce it from the project root run the following with a new directory.

    java -cp ESA390-0.51.0.jar clojure.main tools/sample-image.clj newlab

To convert an existing portable checkpoint to a new image, supply its ZIP and a new filename.

    java -cp ESA390-0.51.0.jar esa390.dasd.StorageImage pack copy.3390 lab51/shutdown.zip

[IBM storage presentation, capacity by model](https://public.dhe.ibm.com/software/os/systemz/telecon/sep22/Sept_22_Telecon_IMS_and_Modern_Storage_Subsystems_-_How_to_improve_performance.pdf#page=22)

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
