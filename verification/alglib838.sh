#!/bin/sh
# A private temporary state and guest build from the two original L210 archives.
set -eu
cd "$(dirname "$0")/.."
[ "$#" -le 1 ] || exit 2
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export LAB="$work/lab" L210_LIB="$work/IHIFSAIN.TEXT"
mkdir "$LAB"
python3 guest/L210/recover.py "$work/source"
cp guest/cmsbuild/ALGLIB.EXEC guest/cmsbuild/IHIFSAIN.BIND "$work/source/"
run_guest_test() { java -Xmx1400m -cp ESA390-0.84.1.jar:test:CICS/test clojure.main "$@"; }
run_guest_test -e '(require (quote esa390.lab)) (esa390.lab/create! (System/getenv "LAB"))'
run_guest_test tools/guest/install.clj "$LAB" "$work/source"
run_guest_test verification/alglib838.clj
run_guest_test verification/long832.clj
run_guest_test verification/extra832.clj
sh verification/mvs832.sh
if [ "$#" -eq 1 ]; then
    # Export to a new directory only. Never overwrite an installed library.
    mkdir "$1"
    cp "$L210_LIB" "$1/IHIFSAIN.TEXT"
fi
