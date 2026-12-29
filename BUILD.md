# ESA/390 0.82.5 · Portable Java build

## Run the distribution

Use Java 21. Run the same command in Terminal, PowerShell or Command Prompt.

    java -jar ESA390-0.82.5.jar

Add --text for a terminal console. To reuse an existing state, pass
--state-dir followed by its absolute path. Close any process using that state first.

    java -jar ESA390-0.82.5.jar --text --state-dir "/absolute/path/to/state"

The default packaged location is ~/.esa390/cp-home unless overridden.
See [state management](STATE.md). The root JAR is prebuilt. It includes
Clojure, Java classes, the ES/9000 PNG and guest resources.

## Compile from source

Use a full JDK 21 in the directory containing project.clj. No dependency
download is needed. The first command builds. The second runs the result.

    java Build.java
    java -jar target/ESA390-0.82.5.jar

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

### Desktop regression on JDK 21

On macOS, use an interactive login session. Enable Accessibility for the
launching terminal when needed. Leave the mouse and keyboard idle during
the foreground test. Use a disposable desktop with no sensitive windows.

~~~sh
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
HEADLESS=false sh tools/test-release.sh
~~~

On Linux select a desktop JDK with the X11 backend and an active display
with a window manager. A headless-only JRE cannot drive Swing windows even
when Xorg is running. To check the runtime alone from the release directory
before running any tests, use the same Java installation as the suite.

~~~sh
"$JAVA_HOME/bin/java" -Djava.awt.headless=false -cp ESA390-0.82.5.jar clojure.main tools/desktop-probe.clj
~~~

The probe starts AWT, synchronizes with the event queue and creates a Robot
without injecting input. A successful probe still requires a successful
five-window test. A failed probe starts the regular suite in a fresh headless
JVM so network and grid tests can run. Test failures take precedence.

| Exit | Meaning |
| --- | --- |
| 0 | All tests for the requested mode passed. The default headless mode excludes real desktop input. |
| 1 | Test failure or execution error. Check the first exception. |
| 2 | Invalid runner configuration or requested desktop unavailable with a passing fallback suite. |

A build or JVM startup error may also propagate its own exit code.

Run `sh tools/test-desktop-runner.sh` for six isolated launcher tests. They
simulate process results and verify mode selection, call order and exit
codes. They do not operate the desktop.

The release test classpath loads compiled namespaces from the selected JAR.
Only Instructions, channel, emit, guest and vtoc are copied to a temporary
source directory for 0.82.4. This prevents a second definition of the MVS
Frames interface when extracted sources look newer than the compiled entries.
When changing the AOT build, review the list of source-only namespaces.

### TLS regression

Run `sh tools/test-tls.sh` from a clean release tree. This launcher uses
an ephemeral certificate and loopback sockets. Set JAVA_HOME to select
both keytool and java. If a target JAR exists it takes priority over the
root JAR, so rebuild it after applying source updates.

Keep the application source roots off the TLS classpath. When an extractor
changes timestamps, Clojure can reload a loose storage.clj and create a
second Frames interface. Compiled proxies then fail a cast even though
the printed interface names match. The TLS tests need only the selected
JAR and the two test roots. See [the regression report](REGRESSION-0.82.4.md).
