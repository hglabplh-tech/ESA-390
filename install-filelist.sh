#!/bin/sh
# Run from the ESA-390 project root after extracting the patch elsewhere.
set -eu
patch=$(CDPATH= cd "$(dirname "$0")" && pwd -P)
root=$(pwd -P)
[ "$patch" != "$root" ] || { echo "Extract to a temporary directory first." >&2; exit 1; }
for file in project.clj Build.java src/esa390/cp.clj src/esa390/xedit/filelist.clj; do
  [ -f "$file" ] || { echo "Wrong project directory: missing $root/$file" >&2; exit 1; }
done
jar=ESA390-0.82.4.jar
(cd "$patch" && shasum -a 256 -c FILELIST.sha256)
backup=$(mktemp -d "$root/.filelist-backup.XXXXXXXX")
echo "Backup: $backup"
files="src/esa390/cp.clj src/esa390/cmsfs.clj src/esa390/xedit/filelist.clj FILELIST.md SHA256SUMS $jar"
for file in $files target/$jar; do
  if [ -f "$file" ]; then
    mkdir -p "$backup/$(dirname "$file")"
    cp -p "$file" "$backup/$file"
  fi
done
for file in $files; do
  cp "$patch/$file" "$file"
done
if [ -f "target/$jar" ]; then
  cp "$jar" "target/$jar"
  cmp "$jar" "target/$jar"
fi
shasum -a 256 -c "$patch/FILELIST.sha256"
grep -nF 'RECFM LRECL' src/esa390/xedit/filelist.clj
echo "Verified FILELIST in $root. Restart using $root/$jar with your usual state directory."
