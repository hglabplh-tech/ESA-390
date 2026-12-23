#!/bin/sh
# Build the application from source and stage a self-contained macOS bundle.
set -eu
cd "$(dirname "$0")"
if [ "$(uname -s)" != Darwin ]; then
    echo "Build ES9000.app on macOS with a full JDK 21." >&2
    exit 1
fi
if [ -z "${JAVA_HOME:-}" ]; then
    JAVA_HOME=$(/usr/libexec/java_home -v 21)
fi
export JAVA_HOME
PATH="$JAVA_HOME/bin:$PATH"
export PATH
for tool in java javac jpackage jlink; do
    test -x "$JAVA_HOME/bin/$tool" || { echo "Missing $tool in $JAVA_HOME/bin" >&2; exit 1; }
done
icon="$PWD/icons/es9000.icns"
test -s "$icon" && test -s src/icons/es9000.png || { echo "Extract both ES9000 icons first." >&2; exit 1; }
name=$(awk -F'"' '/^  :uberjar-name / {print $2; exit}' project.clj)
version=$(awk -F'"' '/^\(defproject / {print $2; exit}' project.clj)
test -n "$name" && test -n "$version" || exit 1
sh build.sh --offline
test -s "target/$name"
dest="$PWD/target/mac"
mkdir -p "$dest"
work=$(mktemp -d "$dest/.build.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir "$work/input"
cp "target/$name" "$work/input/"
echo "[3/3] Packaging ES9000.app"
jpackage --type app-image --name ES9000 --app-version "$version" \
    --mac-package-identifier org.esa390.es9000 \
    --input "$work/input" --main-jar "$name" --main-class esa390.es9000 \
    --java-options "-Desa390.dock.configured=true" \
    --icon "$icon" --dest "$work"
app=ES9000.app
test -x "$work/$app/Contents/MacOS/ES9000"
test -s "$work/$app/Contents/app/$name"
test -s "$work/$app/Contents/Resources/ES9000.icns"
if [ -e "$dest/$app" ] || [ -L "$dest/$app" ]; then
    backup=$(mktemp -d "$dest/previous.XXXXXXXX")
    mv "$dest/$app" "$backup/"
    echo "Previous app saved in $backup"
fi
mv "$work/$app" "$dest/"
echo "Ready: $dest/$app"
