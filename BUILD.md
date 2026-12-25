# ESA/390 0.81.6 · Portable Java build

## Run the distribution

Use Java 21. Run the same command in Terminal, PowerShell or Command Prompt.

    java -jar ESA390-0.81.6.jar

Add --text for a terminal console. To reuse an existing state, pass
--state-dir followed by its absolute path. Close any process using that state first.

    java -jar ESA390-0.81.6.jar --text --state-dir "/absolute/path/to/state"

The default packaged location is ~/.esa390/cp-home unless overridden.
See [state management](STATE.md). The root JAR is prebuilt. It includes
Clojure, Java classes, the ES/9000 PNG and guest resources.

## Compile from source

Use a full JDK 21 in the directory containing project.clj. No dependency
download is needed. The first command builds. The second runs the result.

    java Build.java
    java -jar target/ESA390-0.81.6.jar

Alternatively build and launch in one step.

    java Build.java --run --text

The optional build.sh and build.cmd wrappers call the same Java source
launcher. start.sh and start.cmd prefer a matching target JAR. The build
uses the platform classpath separator, a fresh class directory and both
Clojure roots. It compiles cics.languages, esa390.batch-languages and
esa390.mvs.station before the main namespace. It checks the resulting
JAR in a fresh JVM before replacing the output. Compiler errors include
their Java cause chain. If the build stops, include all Caused by lines
in any error report. See [builder](Build.java) and [documentation](DOCUMENTATION.md).

## Application icon

Replace [the PNG](src/icons/es9000.png) and rebuild. The portable
[icon helper](src/esa390/app_icon.clj) sets the icon on the operator,
logon, terminal and session frames. It requests a taskbar icon through
java.awt.Taskbar where supported. The desktop controls how the running
process is grouped. The icon shown for a JAR file in Finder or Explorer
depends on the file association. No native launcher or OS flags are needed.

## Updating 0.80.8

The complete archive is intended for extraction into an empty folder.
For an existing 0.80.8 installation, back up changed files before extracting
the patch beside project.clj. The patch replaces the launcher, source and
build files it contains. Old platform add-ons and older JARs may remain
on disk. Use the commands above. Only the complete archive has an updated
API site and SHA256SUMS. No VM state is included.

## Test an extracted archive

Run `sh tools/test-release.sh` with JDK 21. Some ZIP readers reset
timestamps. When Java or Clojure sources are newer than the selected JAR,
the test script rebuilds it before mixing the test sources with compiled
classes. To run the application directly, use the JAR alone.
