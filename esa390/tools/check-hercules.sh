#!/bin/sh
# Compare disposable images with the Hercules reference tools.
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
dasdinit "$tmp/ref.ckd" 3390 TEST01 2
dasdinit "$tmp/ref.fba" 3370 TEST01 128
runclj() {
  if [ -n "${CLOJURE_CP:-}" ]; then
    java -cp "$CLOJURE_CP" clojure.main "$@"
  else
    clojure -M "$@"
  fi
}
export CHECK_IMAGE_DIR="$tmp"
runclj -e '
(require (quote [esa390.classic :as d]))
(let [dir (System/getenv "CHECK_IMAGE_DIR")]
  (d/format! (str dir "/java.ckd") :ckd "TEST01" 2)
  (d/format! (str dir "/java.fba") :fba "TEST01" 128))'
cmp "$tmp/ref.ckd" "$tmp/java.ckd"
cmp "$tmp/ref.fba" "$tmp/java.fba"
runclj -e '
(require (quote [esa390.classic :as d]))
(let [dir (System/getenv "CHECK_IMAGE_DIR")]
  (with-open [x (d/mount (str dir "/java.ckd") :eckd true)
              y (d/mount (str dir "/java.fba") :fba true)]
    (d/record! x 1 4 1 [1 2] [255 7 11 19])
    (d/block! y 127 (repeat 512 15))))'
dasdcopy -q -o CKD "$tmp/java.ckd" "$tmp/copy.ckd"
dasdcopy -q -o FBA "$tmp/java.fba" "$tmp/copy.fba"
cmp "$tmp/java.ckd" "$tmp/copy.ckd"
cmp "$tmp/java.fba" "$tmp/copy.fba"
echo 'PASS: 3390 and 3370 format and modified-image copies'
