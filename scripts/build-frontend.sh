#!/bin/sh
# Compila a interface com Node via Docker; o vite grava em src/main/resources/static.
set -e
cd "$(dirname "$0")/.."
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp -v "$PWD":/app -w /app/frontend \
  node:24-bookworm-slim sh -c "npm install && npm run build && npm test"
