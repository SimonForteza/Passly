#!/bin/sh
set -eu

# Railway monta el volumen como root. El broker siempre se ejecuta con el usuario artemis.
if [ "$(id -u)" -eq 0 ]; then
    chown 1001:1001 /var/lib/artemis-instance/data
    exec su-exec 1001:1001 /docker-run.sh "$@"
fi

exec /docker-run.sh "$@"
