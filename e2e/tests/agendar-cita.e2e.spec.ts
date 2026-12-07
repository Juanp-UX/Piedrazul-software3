import { test, expect, request, Page } from '@playwright/test';

/**
 * E2E crítica: un paciente nuevo se registra, inicia sesión (Keycloak) y agenda una cita.
 * Cruza todo el sistema: Angular -> API Spring Boot -> Postgres, con Keycloak en el login.
 *
 * Requiere corriendo: Postgres, Keycloak (:8180), backend (:8080) y frontend (:4200).
 */
const FRONT = process.env.FRONT_URL ?? 'http://localhost:4200';

const API_BASE = (process.env.API_URL ?? 'http://localhost:8080')
    .replace(/\/+$/, '');

const API = API_BASE.endsWith('/api')
    ? API_BASE
    : `${API_BASE}/api`;

const KEYCLOAK = process.env.KEYCLOAK_URL ?? 'http://localhost:8180';
const ADMIN_USER = process.env.ADMIN_USER ?? 'admin';
const ADMIN_PASS = process.env.ADMIN_PASS ?? 'PiedrazulS320262';

const sufijo = Date.now().toString().slice(-8);
let medicoNombre: string;
let medicoOpcion: string;
const paciente = {
  nombre: `Paciente E2E ${sufijo}`,
  cedula: `9${sufijo}`,
  email: `paciente${sufijo}@e2e.local`,
  login: `paciente${sufijo}`,
  telefono: '3001234567',
  password: 'Paciente123',
};

/** Selecciona un médico existente con disponibilidad configurada. */
test.beforeAll(async () => {
  const ctx = await request.newContext();

  const tokenRes = await ctx.post(`${KEYCLOAK}/realms/piedrazul/protocol/openid-connect/token`, {
    form: {
      grant_type: 'password',
      client_id: 'piedrazul-frontend',
      username: ADMIN_USER,
      password: ADMIN_PASS,
    },
  });
  expect(tokenRes.ok(), 'login del admin en Keycloak').toBeTruthy();
  const { access_token } = await tokenRes.json();
  const headers = { Authorization: `Bearer ${access_token}` };

  const medicosRes = await ctx.get(`${API}/users/profesionales`, { headers });
  expect(medicosRes.ok(), 'listar profesionales').toBeTruthy();
  const profesionales: Array<{
    id: number;
    nombreCompleto: string;
    especialidadNombre: string;
    tipo: string;
  }> = await medicosRes.json();

  for (const profesional of profesionales.filter(({ tipo }) => tipo === 'medico')) {
    const disponibilidadRes = await ctx.get(
      `${API}/scheduling/disponibilidad/profesional/${profesional.id}`,
      { headers },
    );
    expect(disponibilidadRes.ok(), `consultar disponibilidad del médico ${profesional.id}`).toBeTruthy();
    const disponibilidad: unknown[] = await disponibilidadRes.json();
    if (disponibilidad.length > 0) {
      medicoNombre = profesional.nombreCompleto;
      medicoOpcion = `${profesional.nombreCompleto} — ${profesional.especialidadNombre}`;
      break;
    }
  }

  expect(medicoNombre, 'debe existir un médico activo con disponibilidad configurada').toBeTruthy();
  await ctx.dispose();
});

/** Recorre los días habilitados del calendario hasta encontrar uno con horarios. */
async function elegirFechaConHorarios(page: Page) {
  const franja = page.locator('#franja');
  for (let mes = 0; mes < 2; mes++) {
    const dias = page.locator('.calendario .dia:not(.otroMes):not([disabled])');
    const total = await dias.count();
    for (let i = 0; i < total; i++) {
      await dias.nth(i).click();
      await expect(franja).not.toContainText('Cargando horarios', { timeout: 10_000 });
      if ((await franja.locator('option').count()) > 1) return;
    }
    await page.getByRole('button', { name: 'Mes siguiente' }).click();
  }
  throw new Error('No se encontró ninguna fecha con horarios disponibles');
}

test('paciente se registra, inicia sesión y agenda una cita', async ({ page }) => {
  // 1. Registro (front -> POST /api/users/registro/paciente -> Keycloak + BD)
  await page.goto(`${FRONT}/registro`);
  await page.fill('#nombreCompleto', paciente.nombre);
  await page.fill('#cedulaIdentidad', paciente.cedula);
  await page.fill('#email', paciente.email);
  await page.fill('#login', paciente.login);
  await page.fill('#telefono', paciente.telefono);
  await page.fill('#password', paciente.password);
  await page.getByRole('button', { name: 'Crear cuenta' }).click();
  await expect(page.getByText('¡Cuenta creada con éxito!')).toBeVisible({ timeout: 20_000 });

  // 2. Login en Keycloak (la app redirige sola a /login -> Keycloak)
  await page.waitForURL(/\/realms\/piedrazul\//, { timeout: 20_000 });
  await page.fill('#username', paciente.login);
  await page.fill('#password', paciente.password);
  await page.click('#kc-login');
  await page.waitForURL(`${FRONT}/**`);

  // 3. Agendar cita
  await page.goto(`${FRONT}/agendar-cita`);
  await expect(page.getByRole('heading', { name: 'Agendar cita médica' })).toBeVisible();

  const opcion = page.getByRole('option', { name: medicoOpcion, exact: true });
  await expect(opcion).toHaveCount(1, { timeout: 10_000 });
  await page.selectOption('#profesionalId', { label: medicoOpcion });
  await elegirFechaConHorarios(page);
  await page.locator('#franja').selectOption({ index: 1 });
  await expect(page.getByText('Resumen de tu cita')).toBeVisible();
  await page.getByRole('button', { name: 'Agendar cita' }).click();

  // 4. Resultado: la cita quedó creada en el backend y el front lo refleja
  await expect(page.getByRole('heading', { name: '¡Cita agendada con éxito!' })).toBeVisible({
    timeout: 15_000,
  });
  await expect(page.locator('.confirmacionCita dd').first()).toHaveText(medicoNombre);
});
