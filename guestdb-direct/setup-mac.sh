#!/bin/sh
# Explicit one-time installation on the emulator host. No guest disk access.
set -eu
cd "$(dirname "$0")/.."
if ! command -v mariadb >/dev/null; then
  command -v brew >/dev/null || { echo "Install Homebrew or supply MariaDB first."; exit 2; }
  brew install mariadb
fi
if command -v brew >/dev/null && brew list --versions mariadb >/dev/null 2>&1; then
  brew services start mariadb
  count=0
  until nc -z 127.0.0.1 3306 >/dev/null 2>&1; do
    count=$((count+1))
    [ "$count" -lt 30 ] || { echo "MariaDB did not start on loopback port 3306";exit 1; }
    sleep 1
  done
fi
if [ "$#" -eq 0 ]; then set -- --protocol=socket;fi
exec sh guestdb-direct/bootstrap.sh "$@"
