# ES9000 for macOS · ESA/390 0.80.1

Extract this add-on into the complete 0.80.1 project beside project.clj.
Compare or back up local edits to start.sh and src/esa390/es9000.clj first.
The original release checksums refer to the unmodified files. The add-on
does not contain a prebuilt Mac application or a JDK.

## Start from Terminal

Use a full JDK 21 for the architecture of your Mac. From the project root run

```sh
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
chmod +x start.sh build-mac.sh
./start.sh --offline --state-dir "$HOME/vm-state"
```

The first command to start.sh rebuilds the JAR. Later you can omit --offline.
On macOS start.sh uses -Xdock:name and -Xdock:icon with icons/es9000.icns.
On other platforms it keeps the normal Java launcher. The direct JAR fallback
in src/esa390/es9000.clj uses the PNG bundled from src/icons/es9000.png.
The native launcher and the shell script disable that fallback to keep their
own icon. Replace both files and rebuild to change the artwork.

## Build the Finder application

```sh
./build-mac.sh
open target/mac/ES9000.app
```

The script performs the offline build and uses jpackage to include a Java
runtime. It saves any previous target/mac/ES9000.app under a new previous.*
directory before moving the validated bundle into place. Copy the complete
app to Applications if desired. Build separately on Apple Silicon and Intel
with the matching JDK. This local build is not Developer ID signed or notarized.

## VM state

Without an override the packaged JAR uses ~/.esa390/cp-home. To open another
existing state once, quit other sessions using it and run

```sh
open target/mac/ES9000.app --args --state-dir "$HOME/vm-state"
```

For Finder launches, put the absolute directory path on a single line in
~/.esa390/state-dir.txt. Do not use a literal tilde or shell variables in that
file. This setting also affects other ESA/390 launches without an override.
The build script never modifies that file or copies VM state into the bundle.
