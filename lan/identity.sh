#!/bin/sh
# Run once on each machine. Exchange only identity.cer, never the PKCS12 private store.
set -eu
umask 077
dir=${ESA3270_HOME:-"$HOME/.esa3270"}
mkdir -p "$dir"
cd "$dir"
case "${1:-}" in
  server|client)
    name=${2:?Supply server DNS name, IPv4 address or client name}
    case "$name" in *[!A-Za-z0-9._-]*) echo "Invalid name" >&2;exit 2;; esac
    test ! -e identity.p12 && test ! -e identity.cer || { echo "Identity exists";exit 1; }
    case "$name" in *[!0-9.]*) san=dns:$name;; *) san=ip:$name;;esac
    openssl rand -hex 24 >store.pass
    keytool -genkeypair -alias terminal -keystore identity.p12 -storetype PKCS12 -storepass:file store.pass -keyalg RSA -keysize 3072 -dname "CN=$name" -ext "SAN=$san" -validity 365
    keytool -exportcert -alias terminal -keystore identity.p12 -storepass:file store.pass -rfc -file identity.cer
    keytool -printcert -file identity.cer
    echo "Public certificate: $dir/identity.cer";;
  trust)
    test -s store.pass
    keytool -importcert -alias "${2:?peer alias}" -file "${3:?absolute certificate path}" -keystore peers.p12 -storetype PKCS12 -storepass:file store.pass;;
  *) echo "Use server NAME, client NAME or trust ALIAS /absolute/path/to/peer.cer";exit 2;;
esac
