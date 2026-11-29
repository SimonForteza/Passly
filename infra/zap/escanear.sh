#!/usr/bin/env bash
# Escaneos de OWASP ZAP contra Passly levantado con `docker compose up` (PAS-61):
#   1. baseline (pasivo, sin credenciales) de la web;
#   2. activo y autenticado con el JWT de organizador@passly.test (plan-autenticado.yaml).
# Los reportes quedan en infra/zap/reportes/. Uso: infra/zap/escanear.sh [http://localhost:3000]
set -euo pipefail

OBJETIVO="${1:-http://localhost:3000}"
DIR="$(cd "$(dirname "$0")" && pwd)"
IMAGEN="ghcr.io/zaproxy/zaproxy:stable"
MOTOR="$(command -v docker || command -v podman)"
# El proxy de ZAP escucha en el 18090: con --network host, el 8080 lo usa el backend.
mkdir -p "$DIR/reportes"
chmod 777 "$DIR/reportes"

echo "== Baseline de $OBJETIVO"
# -I: no cortar por WARN (se revisan a mano en el informe); el exit code sigue marcando los FAIL.
"$MOTOR" run --rm --network host -v "$DIR:/zap/wrk:rw,z" "$IMAGEN" \
  zap-baseline.py -t "$OBJETIVO" -j -I \
  -r reportes/zap-baseline.html -J reportes/zap-baseline.json || true

echo "== Login de organizador"
TOKEN="$(curl -fsS "$OBJETIVO/api/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"organizador@passly.test","password":"passly1234"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')"

echo "== Escaneo activo autenticado"
"$MOTOR" run --rm --network host -v "$DIR:/zap/wrk:rw,z" \
  -e PASSLY_ZAP_OBJETIVO="$OBJETIVO" \
  -e ZAP_AUTH_HEADER=Authorization -e ZAP_AUTH_HEADER_VALUE="Bearer $TOKEN" \
  "$IMAGEN" zap.sh -cmd -port 18090 -autorun /zap/wrk/plan-autenticado.yaml

echo "Reportes en $DIR/reportes"
