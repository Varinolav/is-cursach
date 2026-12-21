#!/bin/sh
# Управление приложением на Helios: sh ~/fuel-app.sh start | stop | restart | status | log
# Работает с уже созданной БД этапа 2 в схеме пользователя (база studs), сама схему не меняет.
# Пароль БД берётся из ~/.pgpass. Приложение слушает только 127.0.0.1, доступ — через SSH-туннель.
JAR="$HOME/fuel-app.jar"
LOG="$HOME/fuel-app.log"
PID="$HOME/fuel-app.pid"
PORT="${PORT:-24781}"
DB_LOGIN="$(id -un)"

running() { [ -f "$PID" ] && ps -p "$(cat "$PID")" -o command= 2>/dev/null | grep -q fuel-app.jar; }

start() {
    if running; then echo "Уже работает, PID $(cat "$PID")"; return 0; fi
    DB_PASSWORD="$(grep -m1 "$DB_LOGIN" "$HOME/.pgpass" | cut -d: -f5)"
    [ -n "$DB_PASSWORD" ] || { echo "Нет пароля для $DB_LOGIN в ~/.pgpass"; return 1; }
    export PORT DB_PASSWORD DB_USER="$DB_LOGIN" SERVER_ADDRESS=127.0.0.1
    export DB_URL="jdbc:postgresql://pg:5432/studs?currentSchema=$DB_LOGIN&stringtype=unspecified"
    # без -Xmx JVM пытается занять около 30 ГБ и не стартует
    nohup java -Xmx512m -Duser.timezone=Europe/Moscow -jar "$JAR" > "$LOG" 2>&1 < /dev/null &
    echo $! > "$PID"
    i=0
    while [ $i -lt 60 ]; do
        if grep -q "Started FuelDeliveryApplication" "$LOG"; then echo "Запущено, PID $(cat "$PID"), порт $PORT"; return 0; fi
        running || break
        sleep 1; i=$((i + 1))
    done
    echo "Не запустилось, последние строки лога:"; tail -20 "$LOG"; return 1
}

stop() {
    if ! running; then echo "Не запущено"; return 0; fi
    kill "$(cat "$PID")"
    i=0
    while running && [ $i -lt 40 ]; do sleep 1; i=$((i + 1)); done
    if running; then echo "Ещё останавливается, PID $(cat "$PID")"; return 1; fi
    echo "Остановлено"
}

case "$1" in
    start) start ;;
    stop) stop ;;
    restart) stop && start ;;
    status) if running; then echo "Работает, PID $(cat "$PID")"; else echo "Не запущено"; fi ;;
    log) tail -50 "$LOG" ;;
    *) echo "Использование: sh $0 start | stop | restart | status | log"; exit 1 ;;
esac
