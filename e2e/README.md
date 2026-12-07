# Pruebas E2E y de sistema – Piedrazul

Prueba E2E crítica: **paciente se registra → inicia sesión en Keycloak → agenda una cita**.

## Requisitos (todo corriendo)
1. Postgres (BD `piedrazul`)
2. Keycloak: `cd piedrazul && docker compose up -d keycloak` (:8180)
3. Backend: `cd piedrazul/backend && ./mvnw spring-boot:run` (:8080)
4. Frontend: `cd front && npm start` (:4200)

## Ejecutar
```
cd e2e
npm install
npx playwright install chromium
npm test
```
Variables locales opcionales: `FRONT_URL`, `API_URL`, `KEYCLOAK_URL`, `ADMIN_USER`, `ADMIN_PASS`.

## Prueba de sistema (`tests/sistema.spec.ts`)
12 casos de caja negra por HTTP (seguridad por roles, validaciones de registro y reglas de agendamiento).
No necesita el frontend: solo Postgres, Keycloak y backend.
```
npx playwright test sistema.spec.ts
```

## Automatización CI/CD

El workflow ejecuta las pruebas unitarias y de integración de Maven con PostgreSQL, las pruebas de sistema contra un backend y Keycloak efímeros, y la prueba E2E contra un entorno de pruebas configurado.

Para habilitar la E2E en GitHub Actions, el workflow lee estas variables existentes del repositorio:

- `WEB_URL`: URL del frontend (se pasa a Playwright como `FRONT_URL`).
- `API_URL`: URL base de la API, incluyendo `/api`.
- `KC_URL`: URL base de Keycloak (se pasa a Playwright como `KEYCLOAK_URL`).
- `ADMIN_USER`: usuario administrador de pruebas (opcional; por defecto `admin`).

Configura además `ADMIN_PASS` como secreto de GitHub con la contraseña de ese administrador.

Estos endpoints deben pertenecer a un entorno no productivo aislado. El flujo crea usuarios, un profesional y una cita sin limpiar esos datos al terminar. Debe existir al menos una especialidad y el administrador debe existir tanto en la API como en Keycloak. El cliente `piedrazul-frontend` de Keycloak debe permitir el redirect URI del `FRONT_URL`, y el frontend debe apuntar a los valores configurados de API y Keycloak.
