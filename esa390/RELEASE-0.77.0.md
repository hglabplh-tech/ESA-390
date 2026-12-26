# 0.77.0 · COBOL batch jobs

[COBOL runtime](COBOL.md) · [Sequential files](COBOL-FILES.md) · [CALL](COBOL-CALL.md) · [Tests](test/esa390/batch_languages_test.clj)

Run [COBMVS](CMS/COBMVS.JCL) through the MVS job station. PGM=COBOL or IGYCRCTL takes SYSIN cards. Supply COPY members as named input DDs. Compile subprograms first, using their PROGRAM-ID as the step name. PGM=COBRUN runs the most recently compiled program in this job. ACCEPT uses the run step SYSIN. DISPLAY goes to the job spool. ASSIGN TO INDD or OUTDD refers to that step's bindings. SHR is read-only for this adapter.

For DOS/VSE use [COBVSE](CMS/COBVSE.JCL) with [COBDEMO](CMS/COBDEMO.COBOL) on the same CMS disk. Submit with SUBMIT COBVSE JCL A TO VSE when the target guest is named VSE. EXEC COBOL,SOURCE=name takes a COBOL member and uses COPY members on the submission disk. Compile the main program first and any called programs after it. EXEC LNKEDT,PHASE=name installs the interpreted phase. Use EXEC name with DLBL and EXTENT bindings for sequential data. A successful job retains its phase library.

Both examples print TOTAL=0015. New labs include the examples. PANELDEMO installs missing samples on an existing writable A disk. These are local guest commands using the existing COBOL-72 interpreter. There is no native object deck, mixed-language link or full IBM compiler option compatibility.
