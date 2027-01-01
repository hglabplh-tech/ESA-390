# ESA/390 0.84.1 installation

Use a JDK 21 installation. Extract ESA841-Full.zip to a new directory. Alternatively overlay ESA841-Patch.zip at the root of a clean ESA840-Full.zip extraction, next to build.sh. The patch leaves the unused ESA390-0.84.0.jar in place. The scripts choose 0.84.1.

    sh build.sh --build
    sh start.sh --state-dir "$(mktemp -d)"

The second command starts a new disposable VM. To upgrade, shut down all sessions and back up the complete VM state and external disk images. Test with an independent copy first. Check for absolute paths to production disks. Never attach the same writable image to two running systems.

No CP version stamp change is necessary. A disk-backed CICS region checks any old embedded file slots against the primary KSDS when opening. It retires those slots on the next checkpoint or primary write. Use your backup to roll back to the older release. Never run the older kernel against a converted image. Recompile and relink installed assembler transaction phases containing the old CICS kernel. The loader rejects the old scan loop to prevent silent data loss.

Read [the 0.84.1 file control guide](RELEASE-0.84.1.md) before adding files. Existing images do not allocate new clusters automatically.

For a local regression on a dedicated desktop with keyboard access, run

    cp target/ESA390-0.84.1.jar .
    sh regression837.sh all
    sh examples/access/check.sh
    java -cp 'ESA390-0.84.1.jar:test:CICS/test:.' clojure.main verification/fct841.clj
    java -cp 'ESA390-0.84.1.jar:test:CICS/test:.' clojure.main verification/uow841.clj
    java -cp 'ESA390-0.84.1.jar:test:CICS/test:.' clojure.main verification/access840.clj

Robot sends real key events. Do not run these tests on a desktop where you are editing production data.
