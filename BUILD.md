# Build and launch on macOS and Linux

Generate the [Clojure API and JavaDoc](DOCUMENTATION.md) with `lein with-profile +documentation run`. Open `target/documentation/index.html`.

Use a JDK 17+ with java, javac and jar. Launch an existing JAR with Java 17+.

    sh build-java.sh
    sh build-uberjar.sh
    sh start.sh --text

Alternatively use sh build.sh for both build steps. Use sh start.sh --build to rebuild and launch the GUI in one step. With no arguments start.sh prefers the matching target JAR, then the matching distribution JAR, and builds automatically if both are missing. Rebuild after changing source files.

The included runtime/clojure.jar contains Clojure and spec from the earlier distribution. The offline build extracts only the clojure tree, compiles Java first and compiles esa390.es9000 from the current source tree with AOT. No project classes are taken from a previous application JAR. Use sh start.sh --offline --text for a forced offline rebuild. The fallback compiler uses -source 17 -target 17 if the compiler cannot resolve --release 17. This fallback does not enforce the Java 17 API surface.

For Leiningen use sh build.sh --lein or sh start.sh --lein --text with a complete JDK and available dependencies. A plain lein uberjar also invokes javac before AOT. To diagnose a build run lein version, java -version and javac -version, and retain the first Caused by block. The repository URL is taken from the supplied project.clj.

## Mac volumes and empty ZIP errors

The thin archive is target/esa390-thin.jar. Its name must differ from the executable archive even after case folding. A previous version used names differing only in case. On a case-insensitive volume a writer can truncate its own input. After upgrading use lein clean followed by lein uberjar, or sh start.sh --offline --text. If the error remains, inspect zero-length dependency archives with find ~/.m2/repository -name '*.jar' -size 0 -print before replacing any dependency.

## Release verification

Run the following from the source directory on macOS or Linux with Python 3 and a JDK. The JAR comes first so the tests exercise packaged classes and resources. The CMS sample lives at HELLO.EXEC and the MVS sample at samples/HELLO.EXEC inside the archive. Both guests accept EXEC HELLO.

    python3 tools/source_index.py
    python3 tools/check_docs.py
    sh build.sh --offline
    java -Djava.awt.headless=true -cp 'target/ESA390-0.73.0.jar:test:src:CICS/src:CICS/test' clojure.main -m esa390.core-test

To verify the original distribution before rebuilding, enter the extracted esa390 directory and run `shasum -a 256 -c SHA256SUMS` on macOS or `sha256sum -c SHA256SUMS` on Linux.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)


## Missing TCP or FORTRAN classes (0.70.1)

Extract into a new directory, without merging older source trees. Verify
`SHA256SUMS`, then run `sh build.sh --offline`. The Java stage now discovers
every Java source recursively, compiles all of them together using an argument
file, checks the required TCP and FORMAT source/class files, and packages only
the freshly compiled Java tree. Standalone stage 2 also recompiles Java.
If a required source is missing, the script names its path before invoking
javac. Do not select only changed files in an IDE build configuration.
