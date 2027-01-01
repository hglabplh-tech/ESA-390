# ESA/390 0.84.5

The release builds on 0.84.4 and retains its program control, CECI, CECS, CEDF, editor
compatibility macros and MAIN utilities. There is no guest disk format change.

- [RACF command reference and enforcement limits](labs/845/RACF.md)
- [MariaDB setup and guest source](labs/845/mariadb/README.md)
- [MAIN provisioning and CICS installation](labs/844/admin/README.md)
- [CICS programs for four languages](labs/844/README.md)
- [Editor operations and compatibility boundaries](RELEASE-0.84.4.md)

RACF is an opt-in teaching implementation. Existing installations have no active
classes. The first policy change persists a :racf section in cp.edn. Do not downgrade
a protected state to an older emulator that ignores these policies. Restore a matched
backup of binaries, configuration and disks instead. Test the controls on a copy first.

After the standard regression, run these additional disposable VM tests under JDK 21.

    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/845/check.clj
    java -cp 'ESA390-0.84.5.jar:test:CICS/test:.' clojure.main labs/845/cics.clj

The first exercise uses existing identity services with temporary credentials. The
second builds and registers HELO, checks denial and then grants READ and executes it
on MVS and VSE. Both require a writable temporary directory.
