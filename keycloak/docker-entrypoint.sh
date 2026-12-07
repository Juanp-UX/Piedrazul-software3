#!/bin/sh
# ---------------------------------------------------------------------------
# Entrypoint de Keycloak (free tier / docker compose).
#
# KC_HOSTNAME es la URL con la que el NAVEGADOR ve Keycloak. Debe coincidir con
# el claim "iss" de los tokens y con lo que el backend valida.
#
#   Caso A (recomendado en free tier): Keycloak publico directo
#       KC_HOSTNAME=https://piedrazul-keycloak-y2n7.onrender.com
#
#   Caso B (gateway nginx, requiere servicio extra): Keycloak detras de /auth
#       PUBLIC_BASE_URL=https://piedrazul-web-ssps.onrender.com
#       KC_PUBLIC_PATH=/auth
#
# Si no se define KC_HOSTNAME se calcula PUBLIC_BASE_URL + KC_PUBLIC_PATH.
# ---------------------------------------------------------------------------
set -eu

if [ -z "${KC_HOSTNAME:-}" ]; then
  if [ -z "${PUBLIC_BASE_URL:-}" ]; then
    echo "ERROR: define KC_HOSTNAME o PUBLIC_BASE_URL." >&2
    echo "Ejemplo: KC_HOSTNAME=https://piedrazul-keycloak-y2n7.onrender.com" >&2
    exit 1
  fi
  KC_HOSTNAME="${PUBLIC_BASE_URL%/}${KC_PUBLIC_PATH:-}"
fi

export KC_HOSTNAME
export KC_PROXY_HEADERS="${KC_PROXY_HEADERS:-xforwarded}"
export KC_HTTP_ENABLED="${KC_HTTP_ENABLED:-true}"
export KC_HTTP_PORT="${KC_HTTP_PORT:-8080}"

echo "Keycloak: hostname publico = ${KC_HOSTNAME}"
echo "Keycloak: base de datos = ${KC_DB:-postgres} @ ${KC_DB_URL_HOST:-?}:${KC_DB_URL_PORT:-?}/${KC_DB_URL_DATABASE:-?}"

# --optimized: la imagen ya fue aumentada en el Dockerfile.
# --import-realm: solo importa si el realm no existe (IGNORE_EXISTING).
exec /opt/keycloak/bin/kc.sh start --optimized --import-realm "$@"