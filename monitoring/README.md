# Monitoreo (Prometheus + Grafana) - demo en Render free

Este directorio contiene los dos servicios de observabilidad que se crean con el
Blueprint `render.yaml` ya desplegado:

| Servicio | Imagen | URL esperada |
|---|---|---|
| `piedrazul-prometheus` | `prom/prometheus:v3.2.1` | `https://piedrazul-prometheus.onrender.com` |
| `piedrazul-grafana` | `grafana/grafana-oss:11.6.0` | `https://piedrazul-grafana.onrender.com` |

Render puede agregar un sufijo aleatorio al subdominio si el nombre esta ocupado
(como paso con `-ssps`, `-l42o`, `-y2n7`). La URL real aparece en el dashboard.

## Que hay horneado en las imagenes

- `prometheus/prometheus.yml`: scrapea
  `https://piedrazul-api-l42o.onrender.com/actuator/prometheus` cada 30 s.
  El TSDB se guarda en `/tmp/prometheus` con retencion de 2 dias (filesystem
  efimero de Render free).
- `grafana/provisioning/datasources/prometheus.yml`: datasource Prometheus. La
  URL se inyecta con `${PROMETHEUS_URL}`, que Render rellena desde
  `RENDER_EXTERNAL_URL` del servicio Prometheus.
- `grafana/provisioning/dashboards/dashboards.yml` + `grafana/dashboards/`:
  dashboard "Piedra Azul - API (JVM + HTTP)" con estado, trafico, latencia,
  heap, hilos, CPU, pool HikariCP y GC.
- Grafana arranca con acceso anonimo `Viewer`, sin registro de usuarios.

## Pasos para desplegar con el Blueprint existente

1. **Merge a `main`.** El Blueprint sincroniza desde la rama configurada
   (normalmente `main`). El push a `main` tambien dispara el CI y el Deploy Hook
   del backend, que es lo que publica `/actuator/prometheus`.

2. **Comprobar que la API expone metricas**:

   ```bash
   curl -s https://piedrazul-api-l42o.onrender.com/actuator/prometheus | head
   ```

   Debe devolver texto tipo `# HELP jvm_memory_used_bytes ...`. Si devuelve
   401/404, el backend no se ha redesplegado o falta el cambio de
   `SecurityConfig`.

3. **Sincronizar el Blueprint.** En Render: **Blueprint** (el proyecto) →
   **Sync**. Render muestra dos recursos nuevos:
   `piedrazul-prometheus` y `piedrazul-grafana`. Durante el sync pide el valor de
   `GF_SECURITY_ADMIN_PASSWORD` (`sync: false`): escribe una contrasena para el
   usuario `admin` de Grafana (los clientes entran sin login como `Viewer`).

4. **Esperar el primer deploy.** Prometheus tarda poco; Grafana puede tardar
   1-3 minutos en el plan free. Estado esperado: **Live**.

5. **Comprobar Prometheus.** Abre
   `https://<url-real-de-prometheus>/-/healthy` (debe responder `Prometheus Server is Healthy.`)
   y luego `/targets`: el job `piedrazul-api` debe estar **UP**.

6. **Abrir Grafana.** `https://<url-real-de-grafana>` debe entrar directo al
   dashboard (o a Inicio; el dashboard esta en la carpeta **Piedra Azul**).

7. **Actualizar keep-warm (si hubo sufijo).** Si las URLs reales no son
   `piedrazul-prometheus.onrender.com` / `piedrazul-grafana.onrender.com`,
   crea las Repository variables `PROM_URL` y `GRAF_URL` en GitHub
   (Settings → Secrets and variables → Actions → Variables) con las URLs reales.
   El workflow `keep-warm.yml` las usa con fallback a las URLs sin sufijo.

## Redesplegar solo monitoreo

`autoDeployTrigger: "off"` aplica tambien a estos servicios. Tras cambiar algo en
`monitoring/`:

- Render → servicio `piedrazul-prometheus` o `piedrazul-grafana` →
  **Manual Deploy** → **Deploy latest commit**, o
- crear Deploy Hooks y anadirlos al CI (opcional).

## Troubleshooting rapido

| Sintoma | Causa probable |
|---|---|
| `/actuator/prometheus` da 401/404 | Backend no redesplegado o falta `permitAll` |
| Prometheus `/targets` en DOWN | API dormida (Render free) o URL/host mal escrito en `prometheus.yml` |
| Grafana sin datos | `PROMETHEUS_URL` vacia o Prometheus aun arrancando; revisar env var del servicio |
| Grafana tarda mucho | 0.1 CPU del plan free; el dashboard es deliberadamente pequeno |
| Metricas vacias tras un rato | Spin-down; revisar que `keep-warm.yml` este corriendo |
| Datos desaparecen | Sin disco persistente: el TSDB y la BD de Grafana son efimeros |

## Limpieza al terminar la demo

En Render, borrar `piedrazul-prometheus` y `piedrazul-grafana` (o suspenderlos)
para no seguir consumiendo las 750 h/mes. El resto del stack no cambia.

## Alternativa sin self-hosting

Si se prefiere no gastar 2 servicios de Render: dejar solo el endpoint
`/actuator/prometheus` y usar **Grafana Cloud free**, que scrapea la URL publica
de la API y ofrece un dashboard publico. Ver `contexto.opencode` seccion 7.
