# E2E crítica – Piedrazul

Una sola prueba: **paciente se registra → inicia sesión en Keycloak → agenda una cita**.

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
Variables opcionales: `FRONT_URL`, `API_URL`, `KEYCLOAK_URL`, `ADMIN_USER`, `ADMIN_PASS`.

## Prueba de sistema (`tests/sistema.spec.ts`)
12 casos de caja negra por HTTP (seguridad por roles, validaciones de registro y reglas de agendamiento).
No necesita el frontend: solo Postgres, Keycloak y backend.
```
npx playwright test sistema.spec.ts
```
