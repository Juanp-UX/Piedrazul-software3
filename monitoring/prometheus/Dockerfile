# syntax=docker/dockerfile:1.7
# Prometheus con configuracion horneada. Sin volumen: el TSDB vive en /tmp
# porque en Render free el filesystem es efimero y /tmp siempre es escribible.
FROM prom/prometheus:v3.2.1

COPY prometheus.yml /etc/prometheus/prometheus.yml

# Sobrescribe el CMD por defecto de la imagen. El ENTRYPOINT (/bin/prometheus)
# se conserva.
CMD ["--config.file=/etc/prometheus/prometheus.yml", \
     "--storage.tsdb.path=/tmp/prometheus", \
     "--storage.tsdb.retention.time=2d", \
     "--web.listen-address=:9090"]
