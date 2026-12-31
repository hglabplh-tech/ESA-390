#!/bin/sh
# Use a dedicated test desktop. Robot sends real key events.
set -eu
cd "$(dirname "$0")"
jar=ESA390-0.83.7.jar
cp="$jar:test:CICS/test"
case "${1:-all}" in
  all) HEADLESS=false; export HEADLESS; sh verification/suite837.sh
       sh regression837.sh compiler
       sh regression837.sh graphics
       sh regression837.sh tape ;;
  suite) HEADLESS=false; export HEADLESS; sh verification/suite837.sh ;;
  compiler)
       sh verification/c837.sh
       for t in batch837 reuse837; do java -cp "$cp" clojure.main verification/$t.clj; done ;;
  graphics)
       for t in cli-gui filelist-robot robot logins837; do
         java -Djava.awt.headless=false -cp "admin:$cp" clojure.main verification/$t.clj
       done ;;
  scheme48)
       . ./scheme48/auto-env.sh
       export S48_HOME="${2:-${S48_HOME:-$PWD/s48ref}}"
       java -cp "$cp" clojure.main scheme48/parallel.clj
       sh regression837.sh tape "$S48_HOME" ;;
  tape)
       python3 scheme48/verify.py scheme48/scheme48-1.9.3.tgz
       if [ "$#" -gt 1 ]; then
          . ./scheme48/auto-env.sh
          export S48_HOME="$2"
          java -Desa390.tcpip.allow=127.0.0.1:7048 -cp "$cp" clojure.main scheme48/tape-test.clj scheme48/ESA837-Scheme48.het "$2"
       else
          java -cp "$cp" clojure.main scheme48/tape-test.clj scheme48/ESA837-Scheme48.het
       fi ;;
  *) echo 'Usage: sh regression837.sh [all|suite|compiler|graphics|scheme48|tape [host-build-dir]]' >&2; exit 2 ;;
esac
