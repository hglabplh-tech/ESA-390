#!/bin/sh
# Use only against a fresh local lab instance. CREATE DATABASE fails if esalab already exists.
set -eu
cd "$(dirname "$0")/.."
: "${ESA390_DB_LAB:?Set the password for the lab-only testapp account}"
export ESA390_SQL_CONFIG="$PWD/sql/lab.properties"
ESA390_SQL_PASSWORD="$ESA390_DB_LAB" sh mariadb.sh --url jdbc:mariadb://127.0.0.1:33919/ -u testapp <sql/demo.sql
java -Djava.awt.headless=true -cp 'target/ESA390-0.84.1.jar:test:CICS/test:.' clojure.main sql/test.clj
