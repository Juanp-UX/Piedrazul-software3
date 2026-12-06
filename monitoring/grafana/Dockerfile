# syntax=docker/dockerfile:1.7
# Grafana con datasource y dashboard horneados (Render free no tiene disco).
FROM grafana/grafana-oss:11.6.0

COPY provisioning /etc/grafana/provisioning
COPY dashboards /var/lib/grafana/dashboards
