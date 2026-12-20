#!/bin/sh
# Compile the DASD adapter before loading Clojure namespaces that import it.
set -eu
cd "$(dirname "$0")"
mkdir -p target/classes
javac --release 17 -encoding UTF-8 -d target/classes java/esa390/dasd/*.java
