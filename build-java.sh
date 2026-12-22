#!/bin/sh
# Stage 1. Compile the complete Java tree in one invocation.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; export PATH; fi
out=${1:-target/classes}
mkdir -p "$out" target
for source in esa390/cobol/Cobol72.java esa390/c/GuestC.java esa390/c/TcpConnection.java esa390/fortran/Fortran77.java esa390/fortran/F77Format.java esa390/dasd/HostIO.java; do
  test -s "java/$source" || { echo "Missing required Java source: java/$source. Extract the complete release ZIP into a new directory." >&2; exit 1; }
done
work=$(mktemp -d "$PWD/target/java.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir "$work/classes"
find java -type f -name '*.java' | LC_ALL=C sort | sed 's/^/"/;s/$/"/' > "$work/sources"
test -s "$work/sources"
compile_java() {
  if command -v javac >/dev/null 2>&1; then javac "$@"
  else java -m jdk.compiler/com.sun.tools.javac.Main "$@"; fi
}
echo "[1/3] Java -> $out ($(wc -l < "$work/sources" | tr -d ' ') sources)"
if compile_java --release 17 -version >/dev/null 2>&1; then
  compile_java --release 17 -encoding UTF-8 -d "$work/classes" @"$work/sources"
else
  echo "No release 17 signature data. Compiling Java 17 bytecode using installed JDK APIs." >&2
  compile_java -source 17 -target 17 -encoding UTF-8 -d "$work/classes" @"$work/sources"
fi
for class in esa390/cobol/Cobol72 esa390/c/GuestC esa390/c/TcpConnection esa390/fortran/Fortran77 esa390/fortran/F77Format esa390/dasd/HostIO; do
  test -s "$work/classes/$class.class" || { echo "Missing compiled class $class" >&2; exit 1; }
done
# The staged tree contains only classes from the current complete Java compilation.
rm -rf target/java-classes
mv "$work/classes" target/java-classes
cp -R target/java-classes/. "$out/"
