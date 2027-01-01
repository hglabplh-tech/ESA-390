#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
java -Djava.awt.headless=true -cp 'target/ESA390-0.84.5.jar:test:CICS/test:.' clojure.main -e '
(require (quote clojure.test))
(let [tests (quote [esa390.batch-languages-test esa390.rexx-conditions-test esa390.rexx-test esa390.rexx-compiler-test esa390.cobol-test esa390.fortran-test esa390.pli-test esa390.language-edges-test cics.region-test])]
 (apply require tests)
 (let [results (apply clojure.test/run-tests tests)]
   (shutdown-agents)
   (System/exit (if (clojure.test/successful? results) 0 1))))'
