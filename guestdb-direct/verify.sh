#!/bin/sh
set -eu
mariadb "$@" -e "SHOW CREATE TABLE esawork.customer; SHOW CREATE TABLE esawork.workitem; SELECT table_name,index_name,GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_order FROM information_schema.statistics WHERE table_schema='esawork' GROUP BY table_name,index_name"
