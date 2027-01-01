#!/bin/sh
# Provision a fresh lab once, or reuse the original guestlab without changing its files.
set -eu
umask 077
cd "$(dirname "$0")/../../.."
dir=${ESA390_LAB_DIR:-"$HOME/.esa390/guestlab"}
export ESA390_LAB_DIR="$dir"
if [ ! -e "$dir" ]; then
  sh labs/845/mariadb/setup.sh "$@"
fi
cfg="$dir/guest.properties"
test -s "$dir/password" && test -s "$cfg" || { echo "Incomplete guestlab. Inspect $dir before continuing." >&2; exit 1; }
grep -qx 'LAB.user=cmslab' "$cfg" && grep -qx 'LAB.passwordEnv=ESA390_DB_LAB' "$cfg" && grep -Eq '^LAB.url=jdbc:mariadb://127\.0\.0\.1:[0-9]+/esaguest$' "$cfg" || { echo 'Unexpected guestlab connection. Stopping.' >&2; exit 1; }
tmp=$(mktemp "$dir/config.XXXXXX")
trap 'rm -f "$tmp"' EXIT
grep -E '^LAB\.(url|user|passwordEnv)=' "$cfg" >"$tmp"
test "$(wc -l <"$tmp")" -eq 3
echo 'LAB.users=MAIN,HGLABPLH,ABBY,S48DEV,TOLL' >>"$tmp"
if [ -e "$dir/five.properties" ]; then
  cmp -s "$tmp" "$dir/five.properties" || { echo 'Existing five.properties differs. No overwrite.' >&2; exit 1; }
else
  ln "$tmp" "$dir/five.properties"
fi
url=$(sed -n 's/^LAB.url=//p' "$tmp")
ESA390_SQL_PASSWORD=$(cat "$dir/password"); export ESA390_SQL_PASSWORD
sh mariadb.sh --url "$url" -u cmslab -e 'SELECT COUNT(*) AS visible_rows FROM labrow;'
echo 'Ready for MAIN,HGLABPLH,ABBY,S48DEV,TOLL'
