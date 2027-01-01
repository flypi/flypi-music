#!/bin/sh
# Necesita Java 17 o más nuevo y VLC instalados en el sistema
cd "$(dirname "$0")" || exit 1
exec java -Xmx256m -cp "lib/*" flypi.MainKt "$@"
