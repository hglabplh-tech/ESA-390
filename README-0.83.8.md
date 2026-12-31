# ESA/390 0.83.8 installation

Install the cumulative GuestIO Full ZIP in a new directory. Alternatively,
apply the GuestIO Patch once at the root of a clean extracted copy of
ESA390-0.83.8-Retro-Full.zip, alongside project.clj. The HostClock edition
only contains the earlier display work. Do not layer the editions.

## Mac or Linux with JDK 21

Keep VM state outside the project. Stop any VM using the same disks and
back up the complete offline state and external volumes. Do not format disks.
Check the installation before building. A previous target JAR takes priority.

    shasum -a 256 -c SHA256SUMS
    sh cli.sh RELEASE
    sh start.sh --state-dir "/absolute/path/to/your/existing/state"

For a new state see [installation](INSTALL-837.md). To rebuild the supplied
emulator run sh build.sh --offline. Keep runtime/http with the project.
The optional Scheme interpreter has a separate host build. Run
sh scheme48/build-host.sh from the project root or set S48_HOME to the
directory containing scheme48vm and scheme48.image before startup.

## Where to start

* [Changes and limitations](RELEASE-0.83.8.md) and [release index](RELEASES.md)
* [Login and clocks](LOGIN-838.md) and [panel syntax](PANELS.md)
* [Grant a Scheme account](SCHEME48-TRUST.md) and [install SCHEME48 EXEC](SCHEME48-AUTO.md)
* [C90 library and ALGOL](UNIX-ALGOL-838.md), [ports](guest/io/README.md)
  and [Scheme headers](guest/s48unix/README.md)
* [Regression output and port diagnostics](verification/ESA838.txt)

Run sh regression837.sh suite and sh regression837.sh graphics on an isolated
graphical desktop. Robot sends real keyboard input. Run sh regression837.sh
compiler and sh regression837.sh scheme48 "$S48_HOME" for the compiler and
Scheme tests. The script name is historical. It selects the 0.83.8 JAR.
Existing CMS disks do not acquire new examples automatically.
