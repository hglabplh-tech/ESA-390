#!/bin/sh
# Exercise mutual TLS on loopback with an ephemeral self-signed test identity.
set -eu
cd "$(dirname "$0")/.."
# Use the same JDK for keytool and the test VM.
if [ -n "${JAVA_HOME:-}" ]; then
  PATH="$JAVA_HOME/bin:$PATH"
  export PATH
fi
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
jar=$(awk -F'"' '/^  :uberjar-name / {print $2; exit}' project.clj)
if [ -f "target/$jar" ]; then jar="target/$jar"; fi
keytool -genkeypair -alias ephemeral -keyalg RSA -keysize 2048 -validity 1 -storetype PKCS12 \
  -keystore "$tmp/test.p12" -storepass testonly -dname CN=localhost -ext SAN=ip:127.0.0.1
# All dependencies of extensions-test are compiled in the release JAR.
# A newer loose storage.clj would define Frames again in a second loader.
java -Djava.awt.headless=true -Desa390.tls=true \
  -Djavax.net.ssl.keyStore="$tmp/test.p12" -Djavax.net.ssl.keyStorePassword=testonly \
  -Djavax.net.ssl.trustStore="$tmp/test.p12" -Djavax.net.ssl.trustStorePassword=testonly \
  -cp "$jar:test:CICS/test" clojure.main -e \
  "(require 'esa390.extensions-test) (let [r (clojure.test/run-tests 'esa390.extensions-test)] (System/exit (+ (:fail r) (:error r))))"
