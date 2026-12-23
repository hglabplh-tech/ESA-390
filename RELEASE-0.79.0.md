# FORTRAN 77 batch

Use [F77M](CMS/F77M.JCL) for MVS. Compile each SYSIN with PGM=FORTVS,
then run PGM=FORTRUN in the same job. [F77V](CMS/F77V.JCL) compiles
[DOT77](CMS/DOT77.FORTRAN) on DOS/VSE. Use one EXEC FORTVS,SOURCE=name
per FORTRAN member, LNKEDT,PHASE=name and EXEC name. The dot product is 10.00.
Unit 5 reads input, 6 prints to spool. Bind the first word of a FILE name
as a DD or DLBL. SHR output and mixed COBOL/FORTRAN links are rejected.
See [guest language](FORTRAN.md) and [batch tests](test/esa390/batch_languages_test.clj).
