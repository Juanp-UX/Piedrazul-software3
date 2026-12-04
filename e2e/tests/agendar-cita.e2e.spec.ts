import { test, expect, request, type Locator, type Page } from '@playwright/test';

/**
 * E2E de Piedrazul.
 *
 * Todas las pruebas usan datos ficticios y únicos (pacientes E2E con cédula,
 * login y correo propios). Nunca se usan datos reales de clientes.
 *
 * Requiere el stack completo corriendo:
 * Postgres, Keycloak (:8180), backend (:8080) y frontend (:4200).
 */
const FRONT = process.env.FRONT_URL ?? 'http://localhost:4200';
const API = process.env.API_URL ?? 'http://localhost:8080/api';
const KEYCLOAK = process.env.KEYCLOAK_URL ?? 'http://localhost:8180';
const ADMIN_USER = process.env.ADMIN_USER ?? 'admin';
const ADMIN_PASS = process.env.ADMIN_PASS ?? 'Admin12345';

interface PacienteE2E {
  nombre: string;
  cedula: string;
  email: string;
  login: string;
  telefono: string;
  password: string;
}

let medico = { nombre: '', login: '' };
let contadorPaciente = 0;

/** Fecha local yyyy-MM-dd (evita el desfase de toISOString en Colombia). */
function aISOLocal(d: Date): string {
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${d.getFullYear()}-${mm}-${dd}`;
}

/** Datos de prueba únicos para cada recorrido. */
function crearPaciente(): PacienteE2E {
  const id = `${Date.now().toString().slice(-6)}${++contadorPaciente}`;
  return {
    nombre: `Paciente E2E ${id}`,
    cedula: `9${id}`,
    email: `paciente${id}@e2e.local`,
    login: `paciente${id}`,
    telefono: '3001234567',
    password: 'Paciente123',
  };
}

/** Precondición: el sistema no trae médicos, así que el admin crea uno por API. */
test.beforeAll(async () => {
  const sufijo = Date.now().toString().slice(-8);
  medico = {
    nombre: `Dr. E2E ${sufijo}`,
    login: `medico${sufijo}`,
  };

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

  const espRes = await ctx.get(`${API}/users/especialidades`, { headers });
  expect(espRes.ok(), 'listar especialidades').toBeTruthy();
  const especialidades = await espRes.json();
  expect(especialidades.length, 'debe existir al menos una especialidad').toBeGreaterThan(0);
  const especialidad = especialidades[0].nombre ?? especialidades[0];

  // Al crear el profesional, el backend le genera disponibilidad lun-vie 7:00-14:00.
  const medRes = await ctx.post(`${API}/users/registro/profesional`, {
    headers,
    data: {
      usuario: {
        nombreCompleto: medico.nombre,
        login: medico.login,
        password: 'Medico12345',
        rol: 'profesional',
      },
      profesional: {
        nombreCompleto: medico.nombre,
        tipo: 'medico',
        especialidadNombre: especialidad,
        licenciaProfesional: `LIC${sufijo}`,
        duracionCitaMinutos: 30,
      },
    },
  });
  expect(medRes.status(), `crear médico: ${await medRes.text()}`).toBe(201);

  // El listener de disponibilidad es asíncrono: damos un margen corto.
  await new Promise((r) => setTimeout(r, 2000));
  await ctx.dispose();
});

async function fechaDelDia(page: Page, boton: Locator): Promise<string> {
  const mes = Number(await page.getByLabel('Mes', { exact: true }).inputValue());
  const anio = Number(await page.getByLabel('Año', { exact: true }).inputValue());
  const dia = Number((await boton.textContent())?.trim());
  return aISOLocal(new Date(anio, mes, dia));
}

/**
 * Recorre el calendario desde la fecha mínima indicada hasta encontrar un día
 * con horarios. Para cancelar se usa desdeDias=3, porque la regla exige al
 * menos 2 días completos de anticipación.
 */
async function elegirFechaConHorarios(page: Page, desdeDias = 0): Promise<void> {
  const franja = page.locator('#franja');
  const hoy = new Date();
  const minimo = aISOLocal(new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() + desdeDias));

  for (let mes = 0; mes < 2; mes++) {
    const dias = page.locator('.calendario .dia:not(.otroMes):not([disabled])');
    const total = await dias.count();

    for (let i = 0; i < total; i++) {
      const boton = dias.nth(i);
      if ((await fechaDelDia(page, boton)) < minimo) continue;

      await boton.click();
      await expect(franja).not.toContainText('Cargando horarios', { timeout: 10_000 });
      if ((await franja.locator('option').count()) > 1) return;
    }

    await page.getByRole('button', { name: 'Mes siguiente' }).click();
  }

  throw new Error('No se encontró ninguna fecha con horarios disponibles');
}

async function registrarEIniciarSesion(page: Page, paciente: PacienteE2E): Promise<void> {
  await page.goto(`${FRONT}/registro`);
  await page.fill('#nombreCompleto', paciente.nombre);
  await page.fill('#cedulaIdentidad', paciente.cedula);
  await page.fill('#email', paciente.email);
  await page.fill('#login', paciente.login);
  await page.fill('#telefono', paciente.telefono);
  await page.fill('#password', paciente.password);
  await page.getByRole('button', { name: 'Crear cuenta' }).click();
  await expect(page.getByText('¡Cuenta creada con éxito!')).toBeVisible({ timeout: 20_000 });

  // El registro navega solo a /login, que redirige a Keycloak.
  await page.waitForURL(/\/realms\/piedrazul\//, { timeout: 25_000 });
  await page.fill('#username', paciente.login);
  await page.fill('#password', paciente.password);
  await page.click('#kc-login');
  await page.waitForURL(`${FRONT}/**`, { timeout: 25_000 });
}

async function agendarCita(page: Page, desdeDias = 0): Promise<void> {
  await page.goto(`${FRONT}/agendar-cita`);
  await expect(page.getByRole('heading', { name: 'Agendar cita médica' })).toBeVisible();

  const opcion = page.locator('#profesionalId option', { hasText: medico.nombre });
  await expect(opcion).toHaveCount(1, { timeout: 10_000 });
  await page.selectOption('#profesionalId', (await opcion.getAttribute('value'))!);

  await elegirFechaConHorarios(page, desdeDias);
  await page.locator('#franja').selectOption({ index: 1 });
  await expect(page.getByText('Resumen de tu cita')).toBeVisible();
  await page.getByRole('button', { name: 'Agendar cita' }).click();

  await expect(page.getByRole('heading', { name: '¡Cita agendada con éxito!' })).toBeVisible({
    timeout: 15_000,
  });
  await expect(page.getByText(medico.nombre)).toBeVisible();
}

test('E2E-01: paciente se registra, inicia sesión y agenda una cita', async ({ page }) => {
  const paciente = crearPaciente();

  await registrarEIniciarSesion(page, paciente);
  await agendarCita(page);
});

test('E2E-02: la cita agendada sigue visible después de recargar', async ({ page }) => {
  const paciente = crearPaciente();

  await registrarEIniciarSesion(page, paciente);
  await agendarCita(page);

  await page.goto(`${FRONT}/mis-citas`);
  await expect(page.getByRole('heading', { name: 'Mis citas' })).toBeVisible();

  const fila = page.locator('tbody tr', { hasText: medico.nombre });
  await expect(fila).toHaveCount(1, { timeout: 10_000 });
  await expect(fila.getByText('Programada')).toBeVisible();

  // El cambio (cita creada) debe sobrevivir a una recarga completa.
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Mis citas' })).toBeVisible({ timeout: 20_000 });

  const filaRecargada = page.locator('tbody tr', { hasText: medico.nombre });
  await expect(filaRecargada).toHaveCount(1, { timeout: 20_000 });
  await expect(filaRecargada.getByText('Programada')).toBeVisible();
});

test('E2E-03: el paciente cancela una cita y el estado persiste tras recargar', async ({ page }) => {
  const paciente = crearPaciente();

  await registrarEIniciarSesion(page, paciente);
  await agendarCita(page, 3);

  await page.goto(`${FRONT}/mis-citas`);
  await expect(page.getByRole('heading', { name: 'Mis citas' })).toBeVisible();

  const fila = page.locator('tbody tr', { hasText: medico.nombre });
  await expect(fila).toHaveCount(1, { timeout: 10_000 });
  await expect(fila.getByText('Programada')).toBeVisible();

  await fila.getByRole('button', { name: 'Cancelar' }).click();
  await expect(page.getByRole('heading', { name: 'Cancelar cita' })).toBeVisible();
  await page.fill('#motivo', 'Motivo de prueba E2E: viaje imprevisto');
  await page.getByRole('button', { name: 'Confirmar cancelación' }).click();

  await expect(
    page.getByText('La cita fue cancelada correctamente y el horario quedó disponible.'),
  ).toBeVisible({ timeout: 10_000 });
  await expect(fila.getByText('Cancelada')).toBeVisible();
  await expect(fila.getByText('Motivo: Motivo de prueba E2E: viaje imprevisto')).toBeVisible();

  // La cancelación debe sobrevivir a una recarga completa.
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Mis citas' })).toBeVisible({ timeout: 20_000 });

  const filaRecargada = page.locator('tbody tr', { hasText: medico.nombre });
  await expect(filaRecargada).toHaveCount(1, { timeout: 20_000 });
  await expect(filaRecargada.getByText('Cancelada')).toBeVisible();
  await expect(filaRecargada.getByText('Motivo: Motivo de prueba E2E: viaje imprevisto')).toBeVisible();
});
