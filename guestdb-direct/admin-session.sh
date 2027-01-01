#!/bin/bash
# Use an existing MariaDB account for a single VM run. The password stays out of argv.
set -eu
[ "$#" -eq 3 ] && [ -s "$1/cp.edn" ] || { echo 'Usage: bash admin-session.sh STATE JDBC_URL DB_USER'; exit 2; }
state=$(cd "$1" && pwd -P)
export ESA390_MARIA_ADMIN=MAIN ESA390_MARIA_URL="$2" ESA390_MARIA_USER="$3"
read -r -s -p "MariaDB password for $3: " ESA390_MARIA_SECRET
echo
export ESA390_MARIA_SECRET
cd "$(dirname "$0")/.."
exec sh start.sh --state-dir "$state"
