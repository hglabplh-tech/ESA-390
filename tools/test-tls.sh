#!/bin/sh
# Exercise mutual TLS on loopback with an ephemeral self-signed test identity.
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
jar=$(awk -F'"' '/^  :uberjar-name / {print $2; exit}' project.clj)
if [ -f "target/$jar" ]; then jar="target/$jar"; fi
keytool -genkeypair -alias ephemeral -keyalg RSA -keysize 2048 -validity 1 -storetype PKCS12 \
  -keystore "$tmp/test.p12" -storepass testonly -dname CN=localhost -ext SAN=ip:127.0.0.1
java -Djava.awt.headless=true -Desa390.tls=true \
  -Djavax.net.ssl.keyStore="$tmp/test.p12" -Djavax.net.ssl.keyStorePassword=testonly \
  -Djavax.net.ssl.trustStore="$tmp/test.p12" -Djavax.net.ssl.trustStorePassword=testonly \
  -cp "$jar:test:CICS/test:src:CICS/src" clojure.main -e \
  "(require 'esa390.extensions-test) (let [r (clojure.test/run-tests 'esa390.extensions-test)] (System/exit (+ (:fail r) (:error r))))"
