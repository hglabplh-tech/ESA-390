[RACF administration](labs/845/RACF.md) · [MariaDB from CMS](labs/845/mariadb/README.md) · [Release notes](RELEASE-0.84.5.md)

[CICS LINK, XCTL, START, CECI and CEDF](labs/844/README.md) · [ADMIN and CICSREG](labs/844/admin/README.md) · [XEDIT commands and limits](RELEASE-0.84.4.md)

# ESA/390 0.84.5 installation

Use JDK 21. Choose one installation method.

- Extract ESA845-Full.zip to a new directory.
- Extract ESA841-Milestone-Full.zip to a new directory, then overlay ESA845-Patch.zip **at the project root**, next to build.sh. The patch already includes the 0.84.2, 0.84.3 and 0.84.4 changes. Do not apply a second patch. The old 0.84.1 JAR can remain unused.

Example for macOS or Linux, starting in a directory containing both archives

    mkdir ESA845
    unzip -q ESA841-Milestone-Full.zip -d ESA845
    unzip -oq ESA845-Patch.zip -d ESA845
    cd ESA845
    sh build.sh --build
    sh start.sh --state-dir "$(mktemp -d)"

The supplied 0.84.5 JAR can also be started without rebuilding. Use a fresh lab VM for the examples. Stop production sessions and back up your state and every external volume before upgrading. Check that copied configurations point only to copied volumes. Never share writable images between running machines. The patch contains no user VM state, requires no disk conversion from the milestone and does not install or activate guest transactions automatically.

- [BLIP, full-screen CICS, REXX submission and persistent SQL](labs/843/README.md)
- [Preparation jobs and temporary VSAM disks](labs/842/README.md)
- [Release scope and compatibility](RELEASE-0.84.5.md)
