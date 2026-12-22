# DOS/VSE batch station 0.19

[C/assembler interoperation](../C-ASSEMBLER.md) · [CICS C programs](../CICS-C.md) · [C/REXX and panel data](../RETURNS.md)

[Guest C library, devices and storage services](../C-DEVICES.md)
After LOGIN MAIN in the ES/9000 console, issue these commands once in a lab with no user named VSE.

    MSG OPERATOR CREATE USER VSE 1M
    MSG OPERATOR INSTALL VSE VSE 150 VSE001 8 MAIN
    VSEDEMO
    SUBMIT COPYJOB JCL A TO VSE
    QUERY RDR
    RECEIVE VSE
    SUBMIT FETCH JCL A TO VSE
    TYPE OUTPUT DATA A
    SUBMIT VSJOB TO VSE
    TYPE VSJOB LISTING A
    QUERY LISTCAT VSE
    QUERY VTOC VSE

INSTALL VSE user address serial cylinders submitter creates a private ESADASD volume. Use [INSTALL VSAM](../DOS-VSAM.md) to create and mount an additional cataloged DOS VSAM pack. INSTALL VSE user address submitter attaches an existing owned writable JCL volume. Use a separate offline service user. The authorized sender can modify all files on this volume. VSEDEMO installs missing samples on A. The service runs on demand without interactive logon.

SUBMIT passes an 80-column job to a synchronous batch partition. Unknown phase names resolve to ASSEMBLE members on the submission disk. FILE statements use ASSGN, DLBL and EXTENT as in COPYJOB.JCL. One extent per sequential file. LRECL defaults to 80. VMWRITE accepts inline records through /*. IDCAMS controls catalog operations. See VSJOB.JCL for VSAM. Step errors stop execution at RC 8 or greater. Earlier disk writes survive.

Results go to the submitter reader. RECEIVE VSE [reader-id] [name type mode] consumes one result. A RETURN CMS or RETURN FILE card immediately following JOB requests automatic delivery. Existing destinations are preserved and the result remains queued. These are local extensions.

COPY VSE provides VGET and VPUT (SVC 240/241, R4 DD number in alphabetical order starting at 1 excluding SYSIN, R0 zero-based GET index, R1 address, R2 capacity), VPRINT (242) and VEOJ (14). EXCP (0) uses the same local record interface with R3=1 read or 2 append. COPY VSAM uses 247. R15 contains the result. See src/esa390/vse. This models selected DOS/VSE functions and does not boot or implement the full IBM supervisor or arbitrary channel programs.

## 0.22.0 — Installed batch phases

After setup, issue VSEDEMO again to install new samples on A. From MAIN enter

    MSG OPERATOR PASSWORD VSE
    SUBMIT COMPILE JCL A TO VSE
    RECEIVE VSE
    QUERY PHASES VSE
    SUBMIT RUNV JCL A TO VSE
    RECEIVE VSE
    LOGOFF
    LOGIN VSE
    RUN HELLOV
    QUERY JOBS
    JCL RUNV

See [ASSEMBLE.md](../ASSEMBLE.md) for the separate ASSEMBLY and LNKEDT steps. Submit from CMS. Use RUN name for a stored phase or JCL, GCL or TCL to replay a saved job.

[Documentation index](../DOCUMENTATION.md) · [Source index](../SOURCES.md)
