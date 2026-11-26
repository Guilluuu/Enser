#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
if [[ -e .env || -L .env ]]; then
    printf 'Ya existe .env. Edita ese archivo para configurar Google.\n' >&2
    exit 1
fi

read -r -p 'ID de cliente OAuth: ' client_id
if [[ ! $client_id =~ ^[a-zA-Z0-9_-]+\.apps\.googleusercontent\.com$ ]]; then
    printf 'El ID debe terminar en .apps.googleusercontent.com.\n' >&2
    exit 1
fi

read -r -s -p 'Secreto de cliente OAuth: ' client_secret
printf '\n'
if [[ ! $client_secret =~ ^[a-zA-Z0-9_-]+$ ]]; then
    printf 'El secreto está vacío o contiene caracteres inesperados.\n' >&2
    exit 1
fi

umask 077
set -o noclobber
printf '%s\n' \
    'ENSER_GOOGLE_ENABLED=true' \
    "ENSER_GOOGLE_CLIENT_ID=$client_id" \
    "ENSER_GOOGLE_CLIENT_SECRET=$client_secret" \
    'ENSER_GOOGLE_REDIRECT_URI=https://localhost:5173/api/auth/oauth2/callback/google' > .env

printf 'Archivo .env creado. Arranca Spring Boot con ./gradlew bootRun.\n'
