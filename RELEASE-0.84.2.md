# ESA/390 0.84.2

The baseline is ESA841-Milestone-Full.zip. This release adds explicit preparation jobs and private CMS scratch VSAM volumes.

- src/esa390/jcl.clj parses job-local DD names, HOST, VSE SYSIPT and preparation cards. Both station drivers select the new path for preparation jobs. Ordinary integrated jobs keep their existing dispatch.
- CICS/src/cics/preparation.clj checks the step sequence and passes generated text, SQL requests, CICS call sites, compiled code and a linked entry between steps. C90 and PL/I use guest compiler objects, COBOL and Fortran use checked decks. Link-edit binds the entry and builds the transaction image for CICS. Artifacts expire at job end.
- The PL/I translator calls CICSSYNC directly so a transaction requires no SQLCODE declaration and preserves the previous SQL status. Embedded.java can collect request descriptors. Fortran77 accepts the generated SQLCALL form.
- src/esa390/tdisk.clj creates VM-private VSAM packs using the existing volume formatter. CP exposes them through the CMS VSAM, VSAMIO and guest file binding paths. Installed volumes remain separate.

These jobs model a subset of IBM program preparation. They use the existing guest language and CICS command subsets. The PL/I CICS translator covers transaction control. The job runner does not create external object libraries, install permanent CICS transactions, run a Db2 subsystem, generate portable DBRM binaries or implement a Db2 optimizer. SQL uses the configured JDBC service. A committed syncpoint survives any later error.

See [instructions and IBM references](labs/842/README.md).
