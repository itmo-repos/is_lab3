#!/usr/bin/env bash
set -e

cd "$(dirname "$0")/.."

mvn package -Phelios-deploy
mvn validate -Phelios-start
mvn validate -Phelios-db-reset
ssh helios 'psql -h pg -d studs -v ON_ERROR_STOP=1 -1 -f -' < jmeter/fixtures.sql
exec bash scripts/helios-tunnel.sh
