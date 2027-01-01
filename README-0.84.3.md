# ESA/390 0.84.3 installation

Use JDK 21. Choose one installation method.

- Extract ESA843-Full.zip to a new directory.
- Extract ESA841-Milestone-Full.zip to a new directory, then overlay ESA843-Patch.zip **at the project root**, next to build.sh. The patch already includes the 0.84.2 changes. Do not apply a second patch. The old 0.84.1 JAR can remain unused.

Example for macOS or Linux, starting in a directory containing both archives

    mkdir ESA843
    unzip -q ESA841-Milestone-Full.zip -d ESA843
    unzip -oq ESA843-Patch.zip -d ESA843
    cd ESA843
    sh build.sh --build
    sh start.sh --state-dir "$(mktemp -d)"

The supplied 0.84.3 JAR can also be started without rebuilding. Use a fresh lab VM for the examples. Stop production sessions and back up your state and every external volume before upgrading. Check that copied configurations point only to copied volumes. Never share writable images between running machines. The patch contains no user VM state, requires no disk conversion from the milestone and does not install or activate guest transactions automatically.

- [BLIP, full-screen CICS, REXX submission and persistent SQL](labs/843/README.md)
- [Preparation jobs and temporary VSAM disks](labs/842/README.md)
- [Release scope and compatibility](RELEASE-0.84.3.md)
