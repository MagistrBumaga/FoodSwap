#!/bin/sh
set -eu
# Each start takes a fresh base backup in a separate temporary directory.
export PGDATA="$(mktemp -d /tmp/standby.XXXXXX)"
pg_basebackup -h primary -U replicator -D "$PGDATA" -R -X stream -c fast -w
exec postgres -D "$PGDATA" -c listen_addresses='*' -c hot_standby=on
