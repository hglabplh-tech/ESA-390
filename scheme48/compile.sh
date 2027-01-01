#!/bin/sh
# Compile each unchanged input separately to collect diagnostics for all members.
set -eu
cd "$(dirname "$0")/.."
jar=${ESA_C_JAR:-ESA390-0.84.5.jar}
java -XX:-UsePerfData -cp "$jar" clojure.main scheme48/decl.clj
java -XX:-UsePerfData -cp "$jar" scheme48/Probe.java scheme48/deck
