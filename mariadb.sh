#!/bin/sh
set -eu
umask 077
base=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
jar=ESA390-0.84.5.jar
if [ -s "$base/target/$jar" ]; then jar=target/$jar; fi
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$base/$jar:$base/runtime/jdbc/*" esa390.sql.MariaCli "$@"
