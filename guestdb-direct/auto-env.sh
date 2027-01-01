# Source from the project root. Only a provisioned installation enables JDBC.
# Explicit caller settings always take precedence, including an admin-session launch.
db_tmp=
db_home=${HOME:-}/.esa390
db_work="$db_home/esawork-direct"
db_lab=${ESA390_LAB_DIR:-"$db_home/guestlab"}
if [ "${ESA390_AUTO_DB:-1}" = 1 ] && [ -n "${HOME:-}" ] &&
   [ -z "${ESA390_SQL_CONFIG:-}" ] && [ -z "${ESA390_MARIA_ADMIN:-}" ]; then
  if [ -s "$db_lab/five.properties" ] && [ -s "$db_lab/password" ]; then
    ESA390_DB_LAB=$(cat "$db_lab/password")
    ESA390_SQL_CONFIG="$db_lab/five.properties"
    export ESA390_DB_LAB ESA390_SQL_CONFIG
    echo "MariaDB: LAB configured"
  fi
  if [ -s "$db_work/work.properties" ] && [ -s "$db_work/work" ] &&
     [ -s "$db_work/url" ] && [ -s "$db_work/ddl" ]; then
    if [ -n "${ESA390_SQL_CONFIG:-}" ] && grep -Eq '^[[:space:]]*WORK[.]' "$ESA390_SQL_CONFIG"; then
      echo 'MariaDB: existing WORK alias kept. Automatic DDL account disabled.' >&2
    else
      if [ -n "${ESA390_SQL_CONFIG:-}" ]; then
        db_tmp=$(mktemp "$db_work/session.XXXXXX")
        trap 'rm -f "$db_tmp" "${tls_args:-}"' EXIT
        { cat "$ESA390_SQL_CONFIG"; echo; cat "$db_work/work.properties"; } >"$db_tmp"
        ESA390_SQL_CONFIG=$db_tmp
      else
        ESA390_SQL_CONFIG="$db_work/work.properties"
      fi
      ESA390_DB_WORK=$(cat "$db_work/work")
      ESA390_MARIA_URL=$(cat "$db_work/url")
      ESA390_MARIA_SECRET=$(cat "$db_work/ddl")
      export ESA390_SQL_CONFIG ESA390_DB_WORK ESA390_MARIA_URL ESA390_MARIA_SECRET
      export ESA390_MARIA_USER=esa_ddl ESA390_MARIA_ADMIN=MAIN
      echo 'MariaDB: WORK and RACF-controlled administration configured. JDBC connects on demand.'
    fi
  elif [ -d "$db_work" ]; then
    echo 'MariaDB: incomplete WORK configuration. Skipping automatic WORK setup.' >&2
  elif [ -z "${ESA390_SQL_CONFIG:-}" ]; then
    echo 'MariaDB: no profile. Starting without SQL. See LAN-START.md for first-time setup.'
  fi
fi
