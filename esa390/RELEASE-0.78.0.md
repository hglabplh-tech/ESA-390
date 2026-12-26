# COBOL transactions

After [batch COBOL](RELEASE-0.77.0.md), submit [CBTXM](CMS/CBTXM.JCL)
on MVS or [CBTXV](CMS/CBTXV.JCL) with [CBTX](CMS/CBTX.COBOL) under DOS/VSE
with CICS installed. CICSCBL translates EXEC CICS through END-EXEC before
compilation. Inspect the intermediate source and service table with
`java -cp ESA390-0.78.0.jar clojure.main -m cics.languages CMS/CBTX.COBOL`.

Use scalar DISPLAY fields for FROM, INTO and four-byte RIDFLD, numeric RESP
and literal LENGTH. The [C bridge](CICS/src/cics/cguest.clj) supplies the
command set, fixed record sizes (32 for MESSAGE), 64-site limit and an isolated
assembler context per submission. A nonzero unhandled response ends the task.
RETURN completes successfully, ABEND exits with 12. SYNCPOINT and SYNCPOINT
ROLLBACK act inside this context. No persistent cross-job region or BMS support.
