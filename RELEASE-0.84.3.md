# ESA/390 0.84.3

The development base is ESA842-Full.zip. The cumulative patch and unified diff compare with ESA841-Milestone-Full.zip.

## New capabilities

- From an authorized CMS terminal, use `CP DIAL MVSG` or `CP DIAL VSE` for full-screen CICS on an online guest. PF3 returns to CMS. See [the DIAL lab](labs/843/README.md#enter-cics-from-an-existing-cms-session).
- Publish a prepared CICS transaction with a final CICSLIB job step on MVS or DOS/VSE. The previous run-in-job path remains available.
- Save versioned, data-only transaction instructions and an ordered DBRM request package per member in the guest CICS catalog in cp.edn. An MVS job rechecks the submitting identity and job generation before publishing. VSE publishes through the successful job result. Installation and execution are separate operations.
- Stage CEDA program and transaction definitions by group. CEDA INSTALL GROUP validates references and collisions before one CP configuration update. CEMT can inspect, enable or disable installed transactions.
- Enter a four-character transaction on a 24 by 80 screen. RETURN TRANSID waits for Enter. IMMEDIATE chains directly. The session enforces a 32-task limit.
- CMS REXX SUBMIT exposes job and reader numbers in CMDRESULT.1. See labs/843/CMS/BLIPJOB.EXEC.

## Compatibility limits

This is a teaching load format. It preserves a limited transaction instruction set, not arbitrary binaries or the complete four host languages. The normal language compiler validates the translated program during build. The persistent linker lowers supported statements separately from the transient compiler objects. Unsupported statements fail publication. There is no Java serialization, source interpreter or guest compiler invocation when running a stored transaction.

Use the supplied C90, PL/I, COBOL and Fortran 77 templates. Supported cases include static SQL requests without general host variable binding, SQLCA declarations, the C SQLCODE guards shown in PREC, syncpoint, rollback, return, abend, selected literal print statements and literal C SEND TEXT buffers. Use one statement per line. COBOL SQL can extend through END-EXEC. No general loops, arbitrary guest calculations, VSAM file commands, dynamic maps, COMMAREA passing, LINK, XCTL or asynchronous EXEC CICS START in this persistent format. The existing assembler region has its own command set. Use integrated or run-in-job processing for broader language features.

Packages use JDBC and the configured database alias. They are not native Db2 DBRMs, access plans, PDS load members or VSE phases portable to IBM hardware. CICSLIB, CEMT INQUIRE LOADLIB, FULL and the CMS shortcuts are ESA/390 extensions. The CEDA and CEMT grammar covers the documented forms only. The CICS owner manages resources. Authorized submitters can publish new members. Existing members are immutable, with a 128-member limit per owner. Use a new member name for a new build. There is no load-library garbage collector. Back up cp.edn along with volumes and restrict access because it contains SQL text. Keep credentials outside job streams.
