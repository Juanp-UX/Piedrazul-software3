# syntax=docker/dockerfile:1.7
# ---------------------------------------------------------------------------
# Keycloak 26 en modo produccion, con el realm "piedrazul" horneado.
#
# La imagen se AUMENTA (kc.sh build) en build-time y arranca con --optimized.
# En free tier esto importa: sin --optimized Keycloak re-aumenta la imagen en
# CADA arranque (~15 s y ~100 MB extra), y aqui no hay disco persistente.
# ---------------------------------------------------------------------------
FROM quay.io/keycloak/keycloak:26.0.7 AS builder

COPY --chown=keycloak:keycloak piedrazul-realm.prod.json \
     /opt/keycloak/data/import/piedrazul-realm.json

# Opciones de BUILD (quedan grabadas en la imagen; no se pueden cambiar en runtime):
#   --db=postgres      driver de Postgres (no H2)
#   --health/metrics   desactivados: ahorran memoria y no se usan
# El resto (http, proxy-headers, cache, hostname) es configuracion de RUNTIME
# y se inyecta con variables de entorno en el entrypoint.
RUN /opt/keycloak/bin/kc.sh build \
      --db=postgres \
      --health-enabled=false \
      --metrics-enabled=false

FROM quay.io/keycloak/keycloak:26.0.7

COPY --from=builder --chown=keycloak:keycloak /opt/keycloak/ /opt/keycloak/
COPY --chown=keycloak:keycloak docker-entrypoint.sh /opt/keycloak/bin/docker-entrypoint.sh

USER root
RUN chmod 0755 /opt/keycloak/bin/docker-entrypoint.sh
USER keycloak

EXPOSE 8080

ENTRYPOINT ["/opt/keycloak/bin/docker-entrypoint.sh"]