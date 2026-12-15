#!/bin/bash

LOCAL_PORT="${LOCAL_PORT:-8080}"
PORT="${PORT:-46701}"
PORT_2=$((PORT + 1))
S3_PORT="${LAB3_S3_PORT:-46710}"
FILER_PORT=$((S3_PORT + 6))
LOCAL_FILER_PORT="${LOCAL_FILER_PORT:-8888}"

echo "Приложение:     http://localhost:$LOCAL_PORT/is_lab2/"
echo "Консоль WildFly: http://localhost:9990/"
echo "SeaweedFS Filer: http://localhost:$LOCAL_FILER_PORT/buckets/lab3-imports/"
echo "Ctrl+C для остановки."

exec ssh -N -o ExitOnForwardFailure=yes \
    -L "127.0.0.1:$LOCAL_PORT:127.0.0.1:$PORT" \
    -L "127.0.0.1:9990:127.0.0.1:$PORT_2" \
    -L "127.0.0.1:$LOCAL_FILER_PORT:127.0.0.1:$FILER_PORT" helios
