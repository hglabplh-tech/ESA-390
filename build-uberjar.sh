#!/bin/sh
# Stage 2. Package an isolated AOT build, or explicitly invoke Leiningen.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; export PATH; fi
name=$(awk -F'"' '/^  :uberjar-name / {print $2; exit}' project.clj)
test -n "$name"
if [ "${ESA390_JAVA_READY:-0}" != 1 ]; then sh build-java.sh; fi
for class in esa390/cobol/Cobol72 esa390/c/GuestC esa390/c/TcpConnection esa390/fortran/Fortran77 esa390/fortran/F77Format esa390/dasd/HostIO; do
  test -s "target/java-classes/$class.class" || { echo "Missing current Java class $class" >&2; exit 1; }
done
mode=${1:-auto}
echo "[2/3] AOT + $name"
if [ "$mode" = --lein ] || { [ "$mode" = auto ] && [ ! -f "runtime/clojure.jar" ] && [ ! -f "$name" ]; }; then
  command -v lein >/dev/null || { echo "Install Leiningen or provide runtime/clojure.jar" >&2; exit 1; }
  lein uberjar
  test -s "target/$name"
  exit 0
fi
case "$mode" in auto|--offline) ;; *) echo "Use --offline or --lein" >&2; exit 2;; esac
archive() {
  if command -v jar >/dev/null 2>&1; then jar "$@"
  else java -m jdk.jartool/sun.tools.jar.Main "$@"; fi
}
runtime="$PWD/runtime/clojure.jar"
if [ ! -f "$runtime" ]; then runtime="$PWD/$name"; fi
test -f "$runtime" || { echo "Offline runtime missing" >&2; exit 1; }
work=$(mktemp -d "$PWD/target/aot.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir "$work/classes"
(cd "$work/classes" && archive xf "$runtime" clojure)
# Clojure selects source over bytecode when the source has a newer mtime.
# Normalize only staged copies, even on coarse-resolution external volumes.
# Keep the Clojure runtime sources available for introspection.
find "$work/classes/clojure" -type f \( -name '*.clj' -o -name '*.cljc' \) -exec touch -t 200001010000 {} +
find "$work/classes/clojure" -type f -name '*.class' -exec touch -t 200101010000 {} +
cp -R target/java-classes/. "$work/classes/"
# Exercise the exact writer used by clojure.main before compiling. Report
# exceptions directly so an error in the pretty printer cannot hide the cause.
java -Dfile.encoding=UTF-8 -Dclojure.compile.path="$work/classes" -cp "$work/classes:src:CICS/src:CMS:native:examples:CICS:VSE:MVS" clojure.main -e "
(try
  (let [pp (requiring-resolve 'clojure.pprint/pprint)]
    (with-out-str (pp {:stage :aot})))
  (compile 'esa390.es9000)
  (catch Throwable t
    (.printStackTrace t System/err)
    (System/exit 1)))"
for dir in src CICS/src CMS native examples CICS VSE MVS; do
  if [ -d "$dir" ]; then
    (cd "$dir"; find . -type f ! -name '._*' ! -name '*.clj' ! -name '*.py' ! -name '.DS_Store' -exec sh -c '
      dest=$1; shift
      for f do
        case "$f" in *.md|system.3390) continue ;; esac
        if [ -e "$dest/$f" ]; then echo "Duplicate resource $f" >&2; exit 1; fi
        mkdir -p "$dest/$(dirname "$f")"; cp "$f" "$dest/$f"
      done
    ' sh "$work/classes" {} +)
  fi
done
version=$(awk -F'"' '/^\(defproject / {print $2; exit}' project.clj)
printf '%s\n' 'Manifest-Version: 1.0' 'Main-Class: esa390.es9000' "Implementation-Version: $version" 'Implementation-Title: ESA 390' 'Implementation-Vendor: Harald Glab-Plhak' 'Author: Harald Glab-Plhak' 'Repository-URL: https://github.com/hglabplh-tech/ESA-390' 'Description: ESA/390 assembler and VM guest systems' > "$work/manifest"
archive cfm "$work/app.jar" "$work/manifest" -C "$work/classes" .
test -f "$work/classes/esa390/es9000.class"
mv "$work/app.jar" "target/$name"
