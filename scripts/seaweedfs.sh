#!/usr/bin/env bash
set -euo pipefail

umask 077
storage_env="$HOME/.config/is-lab3/storage.env"
if [[ -f "$storage_env" ]]; then
    source "$storage_env"
fi

: "${LAB3_S3_ACCESS_KEY:?Задайте LAB3_S3_ACCESS_KEY}"
: "${LAB3_S3_SECRET_KEY:?Задайте LAB3_S3_SECRET_KEY}"
: "${LAB3_S3_BUCKET:?Задайте LAB3_S3_BUCKET}"

weed="${LAB3_WEED_BIN:-$HOME/.local/bin/weed}"
data="${LAB3_WEED_DATA:-$HOME/.local/share/is-lab3/seaweedfs/data}"
port="${LAB3_S3_PORT:-46710}"
mkdir -p "$data"

export AWS_ACCESS_KEY_ID="$LAB3_S3_ACCESS_KEY"
export AWS_SECRET_ACCESS_KEY="$LAB3_S3_SECRET_KEY"
export S3_BUCKET="$LAB3_S3_BUCKET"

exec "$weed" mini -dir="$data" -ip=127.0.0.1 -ip.bind=127.0.0.1 \
    -s3.port="$port" -s3.port.grpc="$((port + 1))" \
    -master.port="$((port + 2))" -master.port.grpc="$((port + 3))" \
    -volume.port="$((port + 4))" -volume.port.grpc="$((port + 5))" \
    -filer.port="$((port + 6))" -filer.port.grpc="$((port + 7))" \
    -admin.port="$((port + 8))" -admin.port.grpc="$((port + 9))" -admin.port.legacy=0 \
    -webdav=false -s3.port.iceberg=0 -s3.port.lance=0 -mq.broker=false -vector=false
