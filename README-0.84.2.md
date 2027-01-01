# ESA/390 0.84.2 installation

Use JDK 21. Extract ESA842-Full.zip to a **new directory**. Alternatively extract ESA841-Milestone-Full.zip to a new directory and overlay ESA842-Patch.zip there, next to build.sh. The patch leaves the unused 0.84.1 JAR in place. The scripts select 0.84.2. The Full and Patch both include the examples and the new JAR. The Examples ZIP alone requires an updated installation.

    java -version
    sh build.sh --build
    sh start.sh --state-dir "$(mktemp -d)"

The supplied JAR also works without rebuilding. Use a disposable state for the examples. Before upgrading a working system, shut down all sessions, back up the state and every external disk, and verify any absolute paths in your test copy. Avoid attaching a production writable disk to a second VM. This release adds no disk conversion or new configuration stamp over the 0.84.1 milestone.

Read [the preparation lab](labs/842/README.md) for all 24 jobs, database setup and temporary disk commands. See [release notes](RELEASE-0.84.2.md) for limits.
