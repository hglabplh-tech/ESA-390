# FORTRAN EXEC CICS

Submit [FTTXM](CMS/FTTXM.JCL) under MVS or [FTTXV](CMS/FTTXV.JCL)
and [FTTX](CMS/FTTX.FORTRAN) on DOS/VSE with CICS installed.
CICSF77 accepts one EXEC CICS per fixed-form logical statement. Continue
with a marker in column 6. END-EXEC is optional. Use declared CHARACTER
scalars for buffers and INTEGER for RESP. See [COBOL](RELEASE-0.78.0.md)
for shared services and limits. Inspect the translation with
`java -cp ESA390-0.80.0.jar clojure.main -m cics.languages CMS/FTTX.FORTRAN`.
Use [FORTVS](RELEASE-0.79.0.md) for ordinary batch and file access.
