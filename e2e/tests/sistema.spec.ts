import { test, expect, request, APIRequestContext } from '@playwright/test';

/**
 * PRUEBA DE SISTEMA (caja negra, contra el sistema completo desplegado).
 *
 * A diferencia de la E2E (un flujo de usuario por la interfaz), aquí se verifican
 * los REQUISITOS del sistema: seguridad por roles, validaciones de registro y reglas
 * de negocio del agendamiento. Se ejecuta por HTTP real contra Keycloak + API + Postgres.
 *
 * Requiere corriendo: Postgres, Keycloak (:8180) y backend (:8080).
 */
const API_BASE = (process.env.API_URL ?? 'http://localhost:8080')
    .replace(/\/+$/, '');

const API = API_BASE.endsWith('/api')
    ? API_BASE
    : `${API_BASE}/api`;
const HEALTH = process.env.HEALTH_URL ?? 'http://localhost:8080/actuator/health';
const KEYCLOAK = process.env.KEYCLOAK_URL ?? 'http://localhost:8180';
const ADMIN_USER = process.env.ADMIN_USER ?? 'admin';
const ADMIN_PASS = process.env.ADMIN_PASS ?? 'PiedrazulS320262';

const sufijo = Date.now().toString().slice(-8);
const PASS = 'Paciente12345';

let http: APIRequestContext;
let adminAuth: Record<string, string>;
let medicoId: number;

async function token(username: string, password: string): Promise<Record<string, string>> {
  const res = await http.post(`${KEYCLOAK}/realms/piedrazul/protocol/openid-connect/token`, {
    form: { grant_type: 'password', client_id: 'piedrazul-frontend', username, password },
  });
  expect(res.ok(), `login de ${username} en Keycloak`).toBeTruthy();
  return { Authorization: `Bearer ${(await res.json()).access_token}` };
}

async function registrarPaciente(tag: string, extra: Record<string, unknown> = {}, password = PASS) {
  const login = `sis${tag}${sufijo}`;
  const res = await http.post(`${API}/users/registro/paciente`, {
    data: {
      usuario: { nombreCompleto: `Paciente ${tag}`, login, password, ...extra },
      paciente: {
        nombreCompleto: `Paciente ${tag}`,
        cedulaIdentidad: `8${tag.length}${sufijo}${Math.floor(Math.random() * 90 + 10)}`,
        telefono: '3000000000',
        email: `${login}@sistema.local`,
      },
    },
  });
  return { res, login };
}

/** Próximo día hábil (lun-vie) a partir de mañana, a las 09:00 hora Bogotá. */
function proximoDiaHabil0900(): string {
  const d = new Date(Date.now() - 5 * 3600_000); // "hoy" en Bogotá
  do d.setUTCDate(d.getUTCDate() + 1);
  while ([0, 6].includes(d.getUTCDay()));
  return `${d.toISOString().slice(0, 10)}T09:00:00-05:00`;
}

test.describe.configure({ mode: 'serial' });

test.beforeAll(async () => {
  http = await request.newContext();
  adminAuth = await token(ADMIN_USER, ADMIN_PASS);

  const esp = await (await http.get(`${API}/users/especialidades`, { headers: adminAuth })).json();
  const res = await http.post(`${API}/users/registro/profesional`, {
    headers: adminAuth,
    data: {
      usuario: {
        nombreCompleto: `Dr. Sistema ${sufijo}`,
        login: `medsis${sufijo}`,
        password: 'Medico12345',
        rol: 'profesional',
      },
      profesional: {
        nombreCompleto: `Dr. Sistema ${sufijo}`,
        tipo: 'medico',
        especialidadNombre: esp[0].nombre ?? esp[0],
        licenciaProfesional: `SIS${sufijo}`,
        duracionCitaMinutos: 30,
      },
    },
  });
  expect(res.status(), await res.text()).toBe(201);
  medicoId = (await res.json()).id;
  await new Promise((r) => setTimeout(r, 2000)); // disponibilidad por defecto (evento asíncrono)
});

test.afterAll(async () => http.dispose());

test('SIS-01 el sistema está arriba (health)', async () => {
  const res = await http.get(HEALTH);
  expect(res.status()).toBe(200);
  expect((await res.json()).status).toBe('UP');
});

test('SIS-02 sin token las rutas protegidas responden 401', async () => {
  const res = await http.get(`${API}/scheduling/citas/paciente/1`);
  expect(res.status()).toBe(401);
});

test('SIS-03 el registro público no permite elegir un rol privilegiado', async () => {
  const { res, login } = await registrarPaciente('rol', { rol: 'administrador' });
  expect(res.status(), await res.text()).toBe(201);

  const yo = await http.get(`${API}/users/usuarios/me`, { headers: await token(login, PASS) });
  expect((await yo.json()).rol).toBe('paciente');
});

test('SIS-04 la política de contraseña rechaza claves débiles', async () => {
  const { res } = await registrarPaciente('debil', {}, 'abc');
  expect(res.status()).not.toBe(201);
  expect(res.status()).toBeGreaterThanOrEqual(400);
});

test('SIS-05 un paciente no puede crear profesionales (solo administrador)', async () => {
  const { res, login } = await registrarPaciente('perm');
  expect(res.status()).toBe(201);

  const intento = await http.post(`${API}/users/registro/profesional`, {
    headers: await token(login, PASS),
    data: { usuario: { nombreCompleto: 'X', login: `x${sufijo}`, password: 'Medico12345', rol: 'profesional' }, profesional: {} },
  });
  expect(intento.status()).toBe(403);
});

test.describe('agendamiento (reglas de negocio)', () => {
  let authA: Record<string, string>;
  let authB: Record<string, string>;
  let idA: number;
  let idB: number;
  const fecha = proximoDiaHabil0900();

  test.beforeAll(async () => {
    const a = await registrarPaciente('a');
    const b = await registrarPaciente('b');
    expect(a.res.status()).toBe(201);
    expect(b.res.status()).toBe(201);
    idA = (await a.res.json()).id;
    idB = (await b.res.json()).id;
    authA = await token(a.login, PASS);
    authB = await token(b.login, PASS);
  });

  test('SIS-06 un paciente agenda su cita y queda "programada"', async () => {
    const res = await http.post(`${API}/scheduling/citas`, {
      headers: authA,
      data: { pacienteId: idA, profesionalId: medicoId, fechaHora: fecha },
    });
    expect(res.status(), await res.text()).toBe(201);
    expect((await res.json()).estado).toBe('programada');
  });

  test('SIS-07 un horario ocupado no se puede reservar de nuevo (409)', async () => {
    const res = await http.post(`${API}/scheduling/citas`, {
      headers: authB,
      data: { pacienteId: idB, profesionalId: medicoId, fechaHora: fecha },
    });
    expect(res.status()).toBe(409);
  });

  test('SIS-08 un paciente no puede agendar a nombre de otro paciente (403)', async () => {
    const res = await http.post(`${API}/scheduling/citas`, {
      headers: authB,
      data: { pacienteId: idA, profesionalId: medicoId, fechaHora: fecha },
    });
    expect(res.status()).toBe(403);
  });

  test('SIS-09 un paciente no puede ver las citas de otro paciente (403)', async () => {
    const res = await http.get(`${API}/scheduling/citas/paciente/${idA}`, { headers: authB });
    expect(res.status()).toBe(403);
  });

  test('SIS-10 el paciente sí ve sus propias citas', async () => {
    const res = await http.get(`${API}/scheduling/citas/paciente/${idA}`, { headers: authA });
    expect(res.status()).toBe(200);
    expect((await res.json()).length).toBeGreaterThanOrEqual(1);
  });

  test('SIS-11 no se agenda fuera de la ventana permitida (422)', async () => {
    const lejos = new Date(Date.now() + 400 * 86400_000).toISOString().slice(0, 10);
    const res = await http.post(`${API}/scheduling/citas`, {
      headers: authA,
      data: { pacienteId: idA, profesionalId: medicoId, fechaHora: `${lejos}T09:00:00-05:00` },
    });
    expect(res.status()).toBe(422);
  });

  test('SIS-12 no se agenda en fechas pasadas', async () => {
    const res = await http.post(`${API}/scheduling/citas`, {
      headers: authA,
      data: { pacienteId: idA, profesionalId: medicoId, fechaHora: '2020-01-06T09:00:00-05:00' },
    });
    expect(res.status()).not.toBe(201);
    expect(res.status()).toBeGreaterThanOrEqual(400);
  });
});
