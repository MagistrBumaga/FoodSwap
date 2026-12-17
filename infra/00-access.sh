#!/bin/sh
set -e
echo 'host replication replicator all scram-sha-256' >> "$PGDATA/pg_hba.conf"
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
CREATE ROLE replicator LOGIN REPLICATION PASSWORD 'repl-local-demo';
CREATE ROLE foodswap LOGIN PASSWORD 'foodswap';
SQL
