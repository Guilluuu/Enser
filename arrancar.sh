#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
project_dir=$PWD
certificate="$project_dir/frontend/localhost.pem"
private_key="$project_dir/frontend/localhost-key.pem"

if [[ ! -s $certificate || ! -s $private_key ]]; then
    if ! command -v mkcert >/dev/null; then
        printf 'Instala mkcert y libnss3-tools: sudo apt install mkcert libnss3-tools\n' >&2
        exit 1
    fi
    mkcert -install
    mkcert -cert-file "$certificate" -key-file "$private_key" localhost
fi

if [[ ! -d frontend/node_modules || frontend/package-lock.json -nt frontend/node_modules/.package-lock.json ]]; then
    npm --prefix frontend ci
fi

./gradlew bootRun &
backend_pid=$!
trap 'kill "$backend_pid" 2>/dev/null || true' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

for ((attempt = 0; attempt < 90; attempt++)); do
    if ! kill -0 "$backend_pid" 2>/dev/null; then
        printf 'Spring Boot se cerró antes de completar el arranque.\n' >&2
        exit 1
    fi
    if curl --silent --fail --max-time 1 --output /dev/null http://localhost:18080/auth/providers; then
        ENSER_DEV_TLS_CERT="$certificate" ENSER_DEV_TLS_KEY="$private_key" \
            npm --prefix frontend run dev -- --strictPort
        exit
    fi
    sleep 1
done

printf 'Spring Boot no respondió en http://localhost:18080. Revisa el registro de arranque.\n' >&2
exit 1
