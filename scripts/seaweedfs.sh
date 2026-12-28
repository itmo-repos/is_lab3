#!/usr/bin/env bash
set -euo pipefail

umask 077
storage_env="$HOME/.config/is-lab3/storage.env"
if [[ -f "$storage_env" ]]; then
    source "$storage_env"
fi

weed="${LAB3_WEED_BIN:-$HOME/.local/bin/weed}"
data="${LAB3_WEED_DATA:-$HOME/.local/share/is-lab3/seaweedfs/data}"
port="${LAB3_S3_PORT:-46710}"
run_dir="$(dirname "$data")"
pid_file="$run_dir/weed.pid"

run() {
    : "${LAB3_S3_ACCESS_KEY:?Задайте LAB3_S3_ACCESS_KEY}"
    : "${LAB3_S3_SECRET_KEY:?Задайте LAB3_S3_SECRET_KEY}"
    : "${LAB3_S3_BUCKET:?Задайте LAB3_S3_BUCKET}"
    mkdir -p "$data"
    export AWS_ACCESS_KEY_ID="$LAB3_S3_ACCESS_KEY"
    export AWS_SECRET_ACCESS_KEY="$LAB3_S3_SECRET_KEY"
    export S3_BUCKET="$LAB3_S3_BUCKET"
    export GOMAXPROCS="${GOMAXPROCS:-2}"

    exec "$weed" mini -dir="$data" -ip=127.0.0.1 -ip.bind=127.0.0.1 \
    -master.volumeSizeLimitMB=128 -volume.max=0 \
    -s3.port="$port" -s3.port.grpc="$((port + 1))" \
    -master.port="$((port + 2))" -master.port.grpc="$((port + 3))" \
    -volume.port="$((port + 4))" -volume.port.grpc="$((port + 5))" \
    -filer.port="$((port + 6))" -filer.port.grpc="$((port + 7))" \
    -admin.port="$((port + 8))" -admin.port.grpc="$((port + 9))" -admin.port.legacy=0 \
    -webdav=false -s3.port.iceberg=0 -s3.port.lance=0 -mq.broker=false -vector=false
}

our_process() {
    [[ "$1" =~ ^[1-9][0-9]*$ ]] &&
        ps -p "$1" -o command= | grep -Fq -- "$weed mini -dir=$data "
}

case "${1:-run}" in
    run) run ;;
    start)
        if [[ -f "$pid_file" ]] && our_process "$(cat "$pid_file")"; then
            echo "SeaweedFS уже запущен."
            exit 0
        fi
        mkdir -p "$run_dir"
        (trap '' HUP; run) </dev/null >"$run_dir/weed.log" 2>&1 &
        pid=$!
        printf '%s\n' "$pid" > "$pid_file"
        for attempt in {1..30}; do
            if ! kill -0 "$pid" 2>/dev/null; then break; fi
            if our_process "$pid" && curl -s --max-time 1 -o /dev/null "http://127.0.0.1:$port/"; then
                echo "SeaweedFS запущен на 127.0.0.1:$port."
                exit 0
            fi
            sleep 1
        done
        if our_process "$pid"; then kill -TERM "$pid"; fi
        echo "SeaweedFS не запустился. Журнал: $run_dir/weed.log" >&2
        exit 1
        ;;
    stop)
        if [[ -f "$pid_file" ]]; then
            pid=$(cat "$pid_file")
            if our_process "$pid"; then
                kill -TERM "$pid"
                for attempt in {1..20}; do
                    if ! our_process "$pid"; then break; fi
                    sleep 1
                done
                if our_process "$pid"; then exit 1; fi
            fi
            unlink "$pid_file"
        fi
        echo "SeaweedFS остановлен."
        ;;
    *) echo "Использование: seaweedfs.sh [run|start|stop]" >&2; exit 2 ;;
esac
