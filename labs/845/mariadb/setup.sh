#!/bin/sh
# Run from the project root using the host MariaDB client. Arguments go to that client.
set -eu
umask 077
dir=${ESA390_LAB_DIR:-"$HOME/.esa390/guestlab"}
port=${ESA390_LAB_PORT:-3306}
mkdir -p "$(dirname "$dir")"
mkdir "$dir"
openssl rand -hex 24 >"$dir/password"
{
  cat labs/845/mariadb/schema.sql
  printf "CREATE USER 'cmslab'@'127.0.0.1' IDENTIFIED BY '%s';\n" "$(cat "$dir/password")"
  echo "GRANT SELECT, INSERT, UPDATE, DELETE ON esaguest.labrow TO 'cmslab'@'127.0.0.1';"
} | mariadb "$@"
sh mariadb.sh --define "$dir/guest.properties" LAB "jdbc:mariadb://127.0.0.1:$port/esaguest" cmslab ESA390_DB_LAB MAIN
echo "Created configuration in $dir. Keep this directory private."
