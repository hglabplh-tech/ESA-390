#!/bin/sh
# HTTP.md — Requires Python with the h2 and aioquic packages, OpenSSL and a JDK.
set -eu
cd "$(dirname "$0")/.."
project=$PWD
tmp=$(mktemp -d)
server=
trap 'if [ -n "$server" ]; then kill "$server" 2>/dev/null || true; fi; rm -rf "$tmp"' EXIT
cd "$tmp"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj '/CN=127.0.0.1' -addext 'subjectAltName=IP:127.0.0.1,DNS:127.0.0.1' -keyout key.pem -out cert.pem 2>/dev/null
keytool -importcert -alias lab -noprompt -file cert.pem -keystore test.jks -storepass changeit
python3 "$project/verification/web-server.py" &
server=$!
sleep 1
kill -0 "$server"
cd "$project"
export ESA390_TCPIP_ALLOWED=127.0.0.1:17441,127.0.0.1:17442,127.0.0.1:17443,127.0.0.1:17444
export ESA390_QUIC_ALLOWED=127.0.0.1:17443,127.0.0.1:17444
java -Djavax.net.ssl.trustStore="$tmp/test.jks" -Djavax.net.ssl.trustStorePassword=changeit -cp ESA390-0.84.1.jar:test:CICS/test clojure.main verification/web832.clj
java -Djavax.net.ssl.trustStore="$tmp/test.jks" -Djavax.net.ssl.trustStorePassword=changeit -cp ESA390-0.84.1.jar:test:CICS/test clojure.main verification/web832.clj quic
java -Djavax.net.ssl.trustStore="$tmp/test.jks" -Djavax.net.ssl.trustStorePassword=changeit -cp ESA390-0.84.1.jar:test:CICS/test clojure.main verification/web832.clj 2
java -Djavax.net.ssl.trustStore="$tmp/test.jks" -Djavax.net.ssl.trustStorePassword=changeit -cp ESA390-0.84.1.jar:test:CICS/test clojure.main verification/web832.clj 3
