#!/usr/bin/env bash
set -Eeuo pipefail

REPO_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/backend"
MVN_BIN="$(command -v mvn || true)"

if [[ -n "${1:-}" ]]; then
    FRONTEND_DIR="$1"
elif [[ -n "${FRONTEND_DIR:-}" ]]; then
    FRONTEND_DIR="$FRONTEND_DIR"
elif [[ -d "$REPO_ROOT/../clinica-piedra-azul" ]]; then
    FRONTEND_DIR="$REPO_ROOT/../clinica-piedra-azul"
else
    FRONTEND_DIR="$HOME/Documentos/pryIngSoft3/clinica-piedra-azul"
fi

if [[ -z "$MVN_BIN" ]]; then
    echo "ERROR: Maven no está instalado." >&2
    exit 1
fi
if [[ ! -f "$FRONTEND_DIR/package.json" ]]; then
    echo "ERROR: No se encontró el frontend en: $FRONTEND_DIR" >&2
    echo "Pasa su ruta como argumento: $0 /ruta/al/frontend" >&2
    exit 1
fi
if [[ ! -x "$FRONTEND_DIR/node_modules/.bin/ng" ]]; then
    echo "ERROR: Faltan dependencias del frontend. Ejecuta npm ci en: $FRONTEND_DIR" >&2
    exit 1
fi

if [[ -z "${CHROME_BIN:-}" ]]; then
    CHROME_BIN="$(cd "$FRONTEND_DIR" && node -e \
        'require("puppeteer").executablePath().then((path) => process.stdout.write(path))')"
fi
if [[ ! -x "$CHROME_BIN" ]]; then
    echo "ERROR: No se encontró Chrome para Karma en: $CHROME_BIN" >&2
    echo "Instálalo con: cd \"$FRONTEND_DIR\" && npx puppeteer browsers install chrome" >&2
    exit 1
fi
export CHROME_BIN

echo "==> Backend: pruebas y reporte JaCoCo"
(
    cd "$BACKEND_DIR"
    "$MVN_BIN" clean test jacoco:report
)
echo "OK: reporte backend -> backend/target/site/jacoco/index.html"

echo "==> Frontend: pruebas y reporte Karma"
(
    cd "$FRONTEND_DIR"
    npm run test:coverage
)
echo "OK: reporte frontend -> $FRONTEND_DIR/coverage/clinica-piedra-azul/index.html"


echo "Todas las suites configuradas para este entorno terminaron correctamente."
