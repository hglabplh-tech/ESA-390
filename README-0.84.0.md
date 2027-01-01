# Install ESA/390 0.84.0

Extract the Full ZIP into a new directory. For a patch, start with a clean copy of ESA838-Access-Full and overlay the patch at the directory containing build.sh. The previous root JAR may remain when overlaying. The scripts select 0.84.0. No user state is included.

With a JDK 21 installation, run from that directory

    java -version
    sh build.sh --build
    sh examples/access/check.sh
    sh start.sh --state-dir "$(mktemp -d)"

The last line starts a fresh test state. To use existing data, shut down the old VM and make a backup of the complete state and any external disk files first. Start with a separate copy and check that absolute disk paths do not point to live disks. No version stamp change or disk conversion is required by these additions.

For the desktop regression, copy the new target/ESA390-0.84.0.jar to the project root and run **sh regression837.sh all** on an isolated desktop. Robot sends real keystrokes. The optional live SQL test needs a disposable database as described in ACCESS-LAB.md.

See [release notes and examples](RELEASE-0.84.0.md).
