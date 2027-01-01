# CICS file control in ESA/390 0.84.1

The baseline is ESA840-Full.zip. The record limit of 14 has been removed. The cluster allocation, volume geometry and available memory determine capacity. VSAMIO still limits a single request to 10,000 rows. Use smaller sequential requests with PROCESSED for larger files.

## Configure an application

The active VSE region uses the complete CICS/tables.asm by default. For a region-specific definition, place a complete table source beside the image in the state directory. For user VSE the pair is VSE-CICS.img and VSE-CICS.img.tables.asm. This optional override is read at region creation. Restart the VM after changing it. Keep this directory administrator-controlled, since the table source also defines users and permissions.

The sample [tables](examples/fct841/VSE-CICS.img.tables.asm) is a complete demonstration configuration. Merge its changes into a customized table source. Never replace custom security tables with the sample. Maintain the FCTBASE and RCTBASE counts. The first FCT entry remains the assembler application's 4-byte key, 32-byte primary KSDS. Additional entries describe a local file ID, a data set on the same region volume, key length, maximum record length and enable flag.

    FCTBASE  DC F'4'
             DC CL8'CUSTOMER',CL44'DEMO.CLIENTS',F'4,32,1'
             DC CL8'ORDERS',CL44'DEMO.ORDERS',F'6,64,1'
             DC CL8'EVENTS',CL44'DEMO.EVENTS',F'0,40,1'
             DC CL8'DISABLED',CL44'DEMO.OFF',F'4,32,0'

Every enabled file is resolved by its own name for cross-partition VSAMIO. On each operation SNT selects the caller's role and RCT must authorize that role for FILE and that specific name. READ, WRITE and DELETE are distinct. UPDATE uses WRITE. For example, these two RCT rows allow reading and writing orders without deleting them.

             DC CL8'MANAGER',CL8'FILE',CL8'ORDERS',CL8'READ'
             DC CL8'MANAGER',CL8'FILE',CL8'ORDERS',CL8'WRITE'

New images allocate enabled positive-key entries as fixed KSDS with offset zero, and zero-key entries as fixed ESDS. For an existing image first shut down CP, verify a backup and add the matching table file. If you want to allocate missing fixed clusters, run this once from the project root using the actual VM state path

    java -cp ESA390-0.84.1.jar clojure.main tools/fct841.clj "/path/to/state" VSE ADD-MISSING

The tool acquires the CP directory lock, requires the existing primary and installs a temporary image copy only on success. Existing cluster names are skipped. Missing entries receive two tracks each. For specialized organizations such as RRDS, VRRDS, variable KSDS, AIX or PATH, preallocate the catalog objects before using ADD-MISSING. An FCT declaration alone has no organization or alternate-index parameters. For an alternate path specify the effective key length and base maximum record length. Unallocated or incompatible entries fail with RC 8. This release covers record-oriented VSAM on the region image. It does not expose LDS pages, other packs or remote network regions.

## Run the two-part example

Use an empty scratch region with the sample tables. Sign on to CICS under VSE and issue **ICVA LAB1**. Copy CMS/FCT841.EXEC, CMS/FCTREAD.EXEC and VSE/FCTREAD.JCL to MAIN's CMS A disk. From MAIN enter

    FCT841
    SUBMIT FCTREAD JCL A TO VSE
    RECEIVE VSE

Expect 000032ORDER in CMS, then 32 000032ORDER and ORDERS CREATED in the VSE spool. FCT841 writes new records. Repeating the insert on the same files will encounter duplicate keys. Stop the service from its owning CICS session with **ICVP LAB1**.

## Consistency and scope

The assembler kernel loads one key into the task window through internal SVC 236 and stages changes through SVC 235. SYNCPOINT publishes the primary KSDS and checkpoint together. Rollback discards staged records. The assembler demo's direct EXEC CICS FILE operations and SET FILE still address its primary. Cross-partition REXX can use all enabled entries. Its requests take the region latch, reject conflicting tasks with RC 7 and check permissions with RC 12. Each successful mutating request commits individually through an image copy. Rolled back requests leave the disk unchanged. Only one live region should own an image.

Tests include CMS and VSE using separate files, secondary file access denial, a disabled file, 100 primary records followed by a guest assembler SAVE, restart, duplicate rejection and checks of previously allocated relative and alternate organizations.

The separate verification/uow841.clj program writes 40 distinct keys in one assembler unit of work. It checks zero rows after rollback and 40 after commit, reopening the volume after both operations.
