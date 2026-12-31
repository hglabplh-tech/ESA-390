#!/bin/sh
# Run from the project root. Always use a new output directory.
set -eu
[ "$#" = 3 ] || { echo 'Expected compiler ZIP, tape ZIP and fresh output folder'; exit 2; }
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
jar="$root/ESA390-0.83.8.jar"
tape=$(cd "$(dirname "$2")" && pwd)/$(basename "$2")
sh "$here/check.sh" "$jar" "$1" "$3" "$tape"
cd "$3"
mkdir rt830 upload
python3 -B "$here/runtime.py" "$tape"
test "$(find rt830 -name '*.ASSEMBLE' | wc -l)" -eq 33
test "$(find rt830 -name '*.MACRO' | wc -l)" -eq 4
python3 -B "$here/port.py" >upload/IHIFSA.ASSEMBLE
cp "$root/guest/algol/"*.ASSEMBLE upload/
java -cp "$jar" clojure.main "$root/tools/guest/link.clj" "$root/guest/algol" objects upload
