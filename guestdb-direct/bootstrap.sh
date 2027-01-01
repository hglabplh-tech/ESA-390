#!/bin/sh
# A host administrator provisions two separate accounts. MAIN never receives the DBA secret.
set -eu
umask 077
cd "$(dirname "$0")"
dir="$HOME/.esa390/esawork-direct"
port=${ESA_WORK_PORT:-3306}
case "$port" in ''|*[!0-9]*) exit 2;; esac
test "$port" -gt 0 && test "$port" -le 65535 || exit 2
test ! -e "$dir" || { echo "Existing configuration at $dir. Stopped."; exit 1; }
busy=$(mariadb "$@" -N -B -e "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='esawork'; SELECT COUNT(*) FROM mysql.user WHERE User IN ('esa_work','esa_ddl'); SELECT @@port;")
[ "$busy" = "$(printf '0\n0\n%s' "$port")" ] || { echo 'Existing esawork or accounts, or port mismatch. No changes.'; exit 1; }
mkdir -p "$HOME/.esa390"
mkdir "$dir"
openssl rand -hex 24 >"$dir/ddl"
openssl rand -hex 24 >"$dir/work"
{
  printf "CREATE USER 'esa_ddl'@'127.0.0.1' IDENTIFIED BY '%s';\n" "$(cat "$dir/ddl")"
  printf "CREATE USER 'esa_work'@'127.0.0.1' IDENTIFIED BY '%s';\n" "$(cat "$dir/work")"
  echo "GRANT ALL PRIVILEGES ON esawork.* TO 'esa_ddl'@'127.0.0.1' WITH GRANT OPTION;"
  echo "GRANT SELECT, INSERT, UPDATE, DELETE ON esawork.* TO 'esa_work'@'127.0.0.1';"
} | mariadb "$@"
cat >"$dir/work.properties" <<END
WORK.url=jdbc:mariadb://127.0.0.1:$port/esawork
WORK.user=esa_work
WORK.passwordEnv=ESA390_DB_WORK
WORK.users=MAIN,HGLABPLH,ABBY,S48DEV,TOLL
END
echo "Ready for EXEC DBALL under MAIN. No application database has been created yet."
echo "jdbc:mariadb://127.0.0.1:$port/" >"$dir/url"
