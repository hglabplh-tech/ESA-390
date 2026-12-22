#!/bin/sh
# Stage 1. Compile all Java adapters before the first Clojure namespace loads.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; export PATH; fi
out=${1:-target/classes}
mkdir -p "$out"
compile_java() {
  if command -v javac >/dev/null 2>&1; then javac "$@"
  else java -m jdk.compiler/com.sun.tools.javac.Main "$@"; fi
}
echo "[1/3] Java -> $out"
if compile_java --release 17 -version >/dev/null 2>&1; then
  compile_java --release 17 -encoding UTF-8 -d "$out" java/esa390/dasd/*.java java/esa390/c/*.java java/esa390/fortran/*.java
else
  echo "No release 17 signature data. Compiling Java 17 bytecode using installed JDK APIs." >&2
  compile_java -source 17 -target 17 -encoding UTF-8 -d "$out" java/esa390/dasd/*.java java/esa390/c/*.java java/esa390/fortran/*.java
fi
