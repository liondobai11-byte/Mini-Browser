#!/bin/sh
# Gradle start up script for POSIX / Termux / Linux / macOS
APP_HOME=$(cd "$(dirname "$0")" && pwd -P)
WRAPPER_JAR="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

if [ ! -f "$WRAPPER_JAR" ]; then
    if command -v gradle >/dev/null 2>&1; then
        exec gradle "$@"
    else
        echo "Lade gradle-wrapper.jar herunter..."
        mkdir -p "$APP_HOME/gradle/wrapper"
        curl -sSL -o "$WRAPPER_JAR" "https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradle/wrapper/gradle-wrapper.jar"
    fi
fi

exec java -Xmx2048m -jar "$WRAPPER_JAR" "$@"
