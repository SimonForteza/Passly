#!/bin/sh
set -eu

if [ -n "${AFIP_TLS_CERT:-}" ] || [ -n "${AFIP_TLS_KEY:-}" ]; then
    : "${AFIP_TLS_CERT:?Falta el certificado HTTPS de AFIP}"
    : "${AFIP_TLS_KEY:?Falta la clave HTTPS de AFIP}"
else
    export AFIP_TLS_CERT=/run/afip-private/afip.pem
    export AFIP_TLS_KEY=/run/afip-private/afip.key
    if [ ! -s "$AFIP_TLS_CERT" ] || [ ! -s "$AFIP_TLS_KEY" ]; then
        umask 077
        openssl req -x509 -newkey rsa:2048 -sha256 -noenc -days 365 \
            -subj /CN=afip-mock \
            -addext 'subjectAltName=DNS:afip-mock,DNS:localhost,DNS:afip-mock.railway.internal,IP:127.0.0.1' \
            -addext 'basicConstraints=critical,CA:FALSE' \
            -keyout "$AFIP_TLS_KEY" -out "$AFIP_TLS_CERT"
    fi
    cp "$AFIP_TLS_CERT" /run/afip-trust/afip.pem
    chmod 0644 /run/afip-trust/afip.pem
fi

exec python -u /mock/infra/afip-mock/server.py
