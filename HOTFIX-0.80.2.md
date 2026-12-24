# ESA/390 0.80.2 · Offline AOT and macOS launch

Use Java 21. For a fresh install extract the complete ZIP into a new directory.
For an upgrade extract the patch beside project.clj in 0.80.1. Back up changes
to project.clj and build-uberjar.sh first. The patch keeps your existing
macOS icon files and Clojure source. It leaves the old 0.80.1 JAR in place.
The new project settings select 0.80.2 and avoid stale 0.80.1 target builds.
The original 0.80.1 checksum list no longer describes the patched installation.

## Run without compiling

Double-click ES9000.command on macOS, or use Terminal in the project directory.
For your existing state, use the same path you previously supplied.

```sh
sh start.sh --state-dir "$HOME/vm-state"
sh start.sh --text --state-dir "$HOME/vm-state"
```

Choose one launch mode. Close any running instance using the same state first.
Without an explicit path the existing state selection rules apply. To test
with a new state, supply a new, empty directory. To launch the packaged JAR
directly, use `java -jar ESA390-0.80.2.jar --text`.

## Optional rebuild

Use a full JDK 21. Run `sh build.sh --offline` to rebuild from local source.
The launcher prefers target/ESA390-0.80.2.jar after a successful build.
Use `sh build-mac.sh` on macOS to create target/mac/ES9000.app with the
macOS add-on installed. The complete ZIP includes the add-on.

The offline build normalizes modification times of staged Clojure sources
and bytecode before compilation. It checks pprint and writes compiler errors
directly to stderr. This avoids a PrettyFlush class-loader collision hiding
the first error. If compilation fails, capture the complete log with
`sh build.sh --offline > build.log 2>&1` and inspect the first exception
and its Caused by lines. The original runtime archive is unchanged.

[Documentation index](DOCUMENTATION.md) · [Build guide](BUILD.md)
