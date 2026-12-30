# Install ESA/390 with Scheme 48

[Build, extend and restart Scheme 48](SCHEME48-DEVELOPMENT.md)

Extract the ZIP into a **new empty directory**. Use a simple path without spaces for the upstream makefiles. All shell examples start in that directory. The supplied JAR runs without building Scheme 48. No VM state, user accounts or personal disks are bundled.

## 1. Check the installation

Use JDK 21, a POSIX shell and shasum. The graphical emulator needs a desktop.

    shasum -a 256 -c SHA256SUMS > install-check.log && sh cli.sh RELEASE

Expect 0.83.7. Stop if verification fails. To rebuild the emulator from the bundled sources and dependencies, run the following command. The new JAR goes into target.

    sh build.sh --offline

## Start the VM without Scheme 48

For a new laboratory use a new child directory under a private temporary parent. Record its path for the next start. This is separate from all existing state. Use JDK 21. On a Mac with multiple JDKs first run export JAVA_HOME=$(/usr/libexec/java_home -v 21) and export PATH="$JAVA_HOME/bin:$PATH".

    LAB=$(mktemp -d "$HOME/ESA837.XXXXXXXX") || exit 1
    echo "$LAB/state"
    sh start.sh --state-dir "$LAB/state"

In the operator console enter these commands separately.

    POWER ON
    IPL 249
    STATUS

Expect CP READY / CMS AVAILABLE and IPL COMPLETE. On a fresh lab use PASSWORD MAIN and PASSWORD OPERATOR from the trusted operator console, following the password prompts. Use SHUTDOWN and wait for completion. For the next start use the same printed state path. To run without graphics use sh start.sh --text --state-dir "$LAB/state". Enter EXIT after shutdown in text mode.

For an existing machine, stop the old VM first. Test an offline copy with independent disk paths. Verify that cp.edn belongs to the intended state. Stop if a migration warning appears and consult [MIGRATION.md](MIGRATION.md). The optional development procedures below are independent of normal VM operation.

## 2. Optional Scheme 48 host build

Use a C compiler, make, tar, shasum and Python 3. The upstream archive is included. This procedure was exercised on Linux x86-64. macOS remains unverified. It uses no system-wide install step.

    sh scheme48/build-host.sh

The script checks the original files, creates a new s48ref directory and runs the upstream build. It also regenerates 32-bit VM and collector sources and a bootstrap image in that work tree. The original archive and CMS deck stay untouched. To repeat, pass a fresh directory as the first argument and use that path below. The helper uses the ordinary host image.

## 3. Start the emulator and the helper

Use an offline **copy** of your VM state for the first run. Check whether disk definitions contain absolute paths to live volumes before starting. Never open the same disks in two machines. Substitute your actual state path. To run your rebuilt emulator, use target/ESA390-0.83.7.jar instead.

    STATE="/absolute/path/to/your/test-state"
    test -d "$STATE" && java -Desa390.tcpip.allow=127.0.0.1:7048 -jar ESA390-0.83.7.jar --state-dir "$STATE"

That allowlist enables only the loopback session for this launch. In a second terminal at the project root, start the helper immediately before using the client.

    python3 scheme48/session.py "$PWD/s48ref/scheme48vm" "$PWD/s48ref/scheme48.image"

The key appears in clear text. Only use this with trusted users. Scheme expressions run with the host account's permissions. The helper serves one session. Restart it after exit or timeout.

## 4. Install the CMS client

Find the tape location by running this in the host shell.

    echo "$PWD/scheme48/ESA837-Scheme48.het"

In MAIN use a disposable, empty writable work A disk. Substitute the absolute tape path printed above. Check that the preview reports 92 members and RC 0 before continuing.

    TAPE MOUNT /absolute/path/to/scheme48/ESA837-Scheme48.het
    TAPE UNPACK A (CHECK

Then run these CMS commands one at a time. Stop on any nonzero return code.

    TAPE UNPACK A
    TAPE UNLOAD
    EXEC S48MAKE MODULE
    LOADMOD S48CLI
    S48CLI

Enter the helper key, then try these lines.

    (define Answer 40)
    (+ Answer 2)
    (* Answer 3)
    ;quit

Expect 42 and 120. The CMS assembler module starts the REXX client. The interpreter runs on the host. A native CMS Scheme 48 VM still needs compiler and operating system work. The separate scheme48/S48CLI.MODULE is a reference copy. Building from the tape creates it locally.

## 5. Develop and test

For the larger CMS compilation experiment, start with separate work disks for text and binary as described in [HET.md](HET.md). Read [Scheme 48](SCHEME48-837.md) for diagnostic targets and [C90](C90-837.md) for reusable compiler examples. The [verification report](verification/ESA837.txt) distinguishes passing emulator tests from incomplete Scheme 48 compilation.

## Optional clean installation and regression

Run the following inside the extracted release. The destination must be new and its parent must exist. The script checks the manifests, copies only listed release files and checks the installed CLI version. It never opens a VM state. No administrative privileges are needed.

    sh install837.sh "$HOME/ESA390-0.83.7"
    cd "$HOME/ESA390-0.83.7"

Use a dedicated desktop with no production VM running. Robot generates real keystrokes. On macOS allow the test JVM to control the test desktop if prompted. Run the entire emulator suite with the root JAR, including the independent compiler, graphics and tape checks.

    sh regression837.sh all >regression.log 2>&1
    echo "$?"

RC 0 indicates success. For individual stages replace all with suite, compiler, graphics or tape. For a live Scheme session test after building the host VM, stop any helper on port 7048 and run the following.

    sh regression837.sh tape "$PWD/s48ref"

The porting diagnostics in scheme48/all.clj are separate. They deliberately report unresolved guest compilation work.
