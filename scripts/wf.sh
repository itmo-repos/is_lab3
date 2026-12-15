set -euo pipefail

PORT="${PORT:-46701}"
WF="$HOME/wildfly"

case "${1:-}" in
    start)
        if curl -s --max-time 3 -o /dev/null "http://127.0.0.1:$((PORT + 1))/management"; then
            echo "WildFly уже запущен."
            exit 0
        fi

        unset _JAVA_OPTIONS JAVA_TOOL_OPTIONS
        # WildFly проверяет JDK отдельным вызовом java -version без JAVA_OPTS.
        export JDK_JAVA_OPTIONS="${JDK_JAVA_OPTIONS:+$JDK_JAVA_OPTIONS }-Xmx128m"
        export JAVA_OPTS="-Xms64m -Xmx512m -XX:MetaspaceSize=96m -XX:MaxMetaspaceSize=256m -XX:ActiveProcessorCount=2"

        database_env="$HOME/.config/is-lab3/database.env"
        if [[ -f "$database_env" ]]; then
            source "$database_env"
        fi
        : "${LAB3_JDBC_URL:?Задайте LAB3_JDBC_URL}"
        : "${LAB3_DB_USER:?Задайте LAB3_DB_USER}"
        : "${LAB3_DB_PASSWORD:?Задайте LAB3_DB_PASSWORD}"
        export LAB3_JDBC_URL LAB3_DB_USER LAB3_DB_PASSWORD
        export LAB3_CACHE_STATS_LOG="${LAB3_CACHE_STATS_LOG:-false}"
        export LAB3_IMPORT_DEMO="${LAB3_IMPORT_DEMO:-false}"

        storage_env="$HOME/.config/is-lab3/storage.env"
        if [[ -f "$storage_env" ]]; then
            source "$storage_env"
            export LAB3_S3_ENDPOINT LAB3_S3_BUCKET LAB3_S3_ACCESS_KEY LAB3_S3_SECRET_KEY
        fi

        mkdir -p "$WF/standalone/log"
        nohup "$WF/bin/standalone.sh" -b 127.0.0.1 -bmanagement 127.0.0.1 \
            -Djboss.http.port="$PORT" \
            -Djboss.management.http.port=$((PORT + 1)) \
            -Djboss.https.port=$((PORT + 2)) \
            >"$WF/standalone/log/stdout.log" 2>&1 </dev/null &
        echo "WildFly запускается, лог: $WF/standalone/log/stdout.log"
        ;;
    stop)
        unset _JAVA_OPTIONS JAVA_TOOL_OPTIONS
        export JAVA_OPTS="-Xms16m -Xmx128m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC"
        "$WF/bin/jboss-cli.sh" --connect --controller="127.0.0.1:$((PORT + 1))" --command=":shutdown"
        ;;
esac
