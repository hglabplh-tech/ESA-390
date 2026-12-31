#!/bin/sh
# Usage: sh check.sh /path/ESA390-0.83.8.jar "/path/New Archive.zip" NEW_WORK_DIR
# This is a dependency and assembly probe. Runs the guest compiler under the ESA monitor.
set -eu
umask 077
[ "$#" -ge 3 ] && [ "$#" -le 4 ] && [ -f "$1" ] && [ -f "$2" ] || { echo "Expected JAR, original ZIP, fresh output directory" >&2; exit 2; }
here=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
jar=$(CDPATH= cd -- "$(dirname "$1")" && pwd)/$(basename "$1")
mkdir "$3"
python3 - "$here/members.csv" "$2" "$3" <<'PY'
from pathlib import Path
import hashlib,csv,zipfile,sys
out=Path(sys.argv[3])
for d in ['src','syslib','units','objects']:(out/d).mkdir()
with zipfile.ZipFile(sys.argv[2]) as z:
 for info in csv.DictReader(open(sys.argv[1])):
  n=info['member']
  if Path(n).name!=n or z.namelist().count(n)!=1:sys.exit('Unexpected member '+n)
  data=z.read(n)
  if hashlib.sha256(data).hexdigest()!=info['sha256']:sys.exit('Changed input '+n)
  (out/'src'/n).write_bytes(data)
  (out/('units' if info['role']=='assemble' else 'syslib')/Path(n).stem).write_bytes(data)
PY
python3 "$here/recover.py" "$3/src" ${4:+"$4"}
for m in FSAREA DSTABLE; do cp "$3/src/$m.mac" "$3/syslib/$m"; done
cd "$3"
mkdir expanded
python3 "$here/inventory.py" src
python3 "$here/fix_for.py" src/IEX50002.asm
java -Xmx1g -cp "$jar" clojure.main "$here/probe.clj" src objects expanded >probe.txt
cat probe.txt
python3 "$here/verify.py" .
if grep -q ' FAILED ' probe.txt; then echo 'Incomplete assembly. Inspect probe.txt and references.csv.' >&2; exit 4; fi
for sample in minimal assign real loop; do
  java -Xmx1g -cp "$jar" clojure.main "$here/phases.clj" objects "$here/$sample.alg" "$sample" >"$sample.log"
  tail -5 "$sample.log"
done
java -Xmx1g -cp "$jar" clojure.main "$here/phases.clj" objects "$here/invalid.alg" invalid expect-error >invalid.log
tail -5 invalid.log
