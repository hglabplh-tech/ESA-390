#!/bin/sh
# Start a private recovery copy. See MAC-RECOVERY.md for the two recovery variants.
set -eu
umask 077
here=$(CDPATH= cd -- "$(dirname "$0")" && pwd -P)
jar="$here/ESA390-0.83.7.jar"
[ -f "$jar" ] || { echo "Missing release JAR" >&2; exit 1; }
if [ "$(uname -s)" = Darwin ]; then
    java_home=$(/usr/libexec/java_home -v 21)
    jvm="$java_home/bin/java"
else
    jvm=java
fi
"$jvm" -version
case "${1:-}" in
  --clone|--extended)
    [ "$#" -eq 3 ] || { echo "Use --clone or --extended followed by recovery/restore.py and shutdown.zip" >&2; exit 2; }
    [ -f "$2" ] && [ -f "$3" ] || { echo "Missing restore.py or shutdown.zip" >&2; exit 1; }
    parent=$(mktemp -d "$HOME/ESA390-Recovered.XXXXXXXX")
    state="$parent/state"
    if [ "$1" = --extended ]; then
        python3 "$2" "$3" "$state" --extended
    else
        python3 "$2" "$3" "$state"
    fi
    ;;
  --resume)
    [ "$#" -eq 2 ] || exit 2
    state=$2
    ;;
  *) echo "Use --clone, --extended or --resume as described in MAC-RECOVERY.md" >&2; exit 2 ;;
esac
python3 - "$state" <<'PY'
import os, pathlib, sys
p=pathlib.Path(sys.argv[1])
if not p.is_absolute() or p.resolve()!=p or p.parent.parent!=pathlib.Path.home().resolve() or not p.parent.name.startswith('ESA390-Recovered.') or p.name!='state':
    sys.exit('Choose a recovery clone created by this script.')
for name in ['cp.edn','cp249.ckd','state.edn']:
    f=p/name
    if not f.is_file() or f.is_symlink():sys.exit('Incomplete clone: '+name)
PY
# Parse the directory with the project's EDN reader before opening any device.
"$jvm" "-Dclone.root=$state" -cp "$jar" clojure.main -e '
(require (quote clojure.edn) (quote clojure.java.io))
(let [root (.getCanonicalFile (clojure.java.io/file (System/getProperty "clone.root")))
      db (clojure.edn/read-string (slurp (clojure.java.io/file root "cp.edn") :encoding "UTF-8"))]
  (when-not (and (= (str root) (:state-root db)) (seq (:volumes db))
                 (every? (fn [v] (let [p (clojure.java.io/file (:path v))]
                                   (and (.isAbsolute p) (.isFile p)
                                        (= root (.getParentFile (.getCanonicalFile p))))))
                         (vals (:volumes db))))
    (throw (ex-info "Unexpected external or missing volume. No VM started." {}))))'
printf 'Recovered VM state: %s\n' "$state"
cd "$here"
. ./scheme48/auto-env.sh
exec "$jvm" -jar "$jar" --state-dir "$state"
