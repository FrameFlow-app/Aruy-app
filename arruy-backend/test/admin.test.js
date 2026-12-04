const test = require('node:test');
const assert = require('node:assert/strict');
const { encender, agregarUsuario, crearPerfilDe, tokenDe, usuarios } = require('./ayuda');
const pool = require('../db');
const { fuentes } = require('../routes/admin');
const { promoverAdmins } = require('../administradores');
const { registrarAcceso, olvidarAccesos } = require('../actividad');

const MB = 1024 * 1024;
let red = 0;
const pedir = (url, ruta, token) =>
  fetch(`${url}${ruta}`, {
    headers: { 'X-Forwarded-For': `203.0.113.${(red = (red % 250) + 1)}`, ...(token ? { Authorization: `Bearer ${token}` } : {}) },
  });

const original = { ...fuentes };
function simular(t, { bd = 100, storage = { mb: 50, archivos: 10 }, memoria = 200, moderacion = true, estado = 'dormido' } = {}) {
  fuentes.tamanoBd = async () => bd * MB;
  fuentes.tamanoAlmacenamiento = async () => (storage ? { bytes: storage.mb * MB, archivos: storage.archivos } : null);
  fuentes.memoriaBytes = () => memoria * MB;
  fuentes.moderacionActiva = () => moderacion;
  fuentes.moderacionEstado = () => estado;
  t.after(() => Object.assign(fuentes, original));
}

const admin = () => tokenDe(agregarUsuario(`admin${++red}@ejemplo.com`, 'ClaveCorrecta123', { rol: 'ADMIN' }));

test('sin token es 401 y con token de CONTRATANTE o PRESTADOR es 403, en las dos rutas', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const contratante = tokenDe(agregarUsuario('adm-c@ejemplo.com', 'ClaveCorrecta123'));
  const prestador = tokenDe(agregarUsuario('adm-p@ejemplo.com', 'ClaveCorrecta123', { rol: 'PRESTADOR' }));
  for (const ruta of ['/admin/resumen', '/admin/usuarios']) {
    assert.equal((await pedir(url, ruta)).status, 401, ruta);
    assert.equal((await pedir(url, ruta, contratante)).status, 403, ruta);
    assert.equal((await pedir(url, ruta, prestador)).status, 403, ruta);
  }
});

test('un ADMIN recibe el resumen con la forma acordada', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simular(t);
  const r = await pedir(url, '/admin/resumen', admin());
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.deepEqual(Object.keys(j), ['usuarios', 'uso', 'recursos', 'alertas', 'generado']);
  assert.deepEqual(Object.keys(j.usuarios.por_rol), ['prestador', 'contratante', 'admin']);
  assert.ok(j.usuarios.total >= 1);
  assert.equal(j.usuarios.registros_por_dia.length, 30);
  assert.match(j.usuarios.registros_por_dia[0].fecha, /^\d{4}-\d{2}-\d{2}$/);
  const hoy = j.usuarios.registros_por_dia[29];
  assert.equal(hoy.cantidad, 7);
  assert.ok(j.usuarios.registros_por_dia.slice(0, 29).every((d) => d.cantidad === 0), 'los dias sin registros van en 0');
  assert.deepEqual(Object.keys(j.uso), ['servicios_publicados', 'fotos', 'solicitudes_7d', 'fotos_bloqueadas_30d']);
  assert.deepEqual(j.recursos.base_datos, { usado_mb: 100, limite_mb: 512, porcentaje: 20 });
  assert.deepEqual(j.recursos.almacenamiento, { usado_mb: 50, limite_mb: 1024, porcentaje: 5, archivos: 10 });
  assert.equal(j.recursos.servidor.memoria_mb, 200);
  assert.equal(j.recursos.servidor.limite_mb, 512);
  assert.equal(typeof j.recursos.servidor.encendido_horas, 'number');
  assert.equal(j.recursos.moderacion_activa, true);
  assert.equal(j.recursos.moderacion_estado, 'dormido');
  assert.deepEqual(j.alertas, []);
  assert.ok(!Number.isNaN(Date.parse(j.generado)));
});

test('alertas: aviso desde 80 %, critico desde 90 %, y moderacion inactiva', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simular(t, { bd: 440, storage: { mb: 950, archivos: 3 }, memoria: 300, moderacion: false });
  const j = await (await pedir(url, '/admin/resumen', admin())).json();
  const por = Object.fromEntries(j.alertas.map((a) => [a.recurso, a]));
  assert.equal(por.base_datos.nivel, 'aviso');
  assert.equal(
    por.base_datos.mensaje,
    'La base de datos está al 86 % (440 de 512 MB). Pronto se llenará: borra datos que ya no sirvan o pasa a un plan pago de Neon.'
  );
  assert.equal(por.almacenamiento.nivel, 'critico'); // 950/1024 = 93 %
  assert.match(por.almacenamiento.mensaje, /Supabase/);
  assert.equal(por.servidor, undefined, '59 % de memoria: sin alerta');
  assert.equal(por.moderacion.nivel, 'aviso');
  assert.match(por.moderacion.mensaje, /^El filtro de fotos para adultos no está funcionando/);
});

test('alerta de memoria del servidor, y almacenamiento null si Supabase falla', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simular(t, { memoria: 480, storage: null });
  const j = await (await pedir(url, '/admin/resumen', admin())).json();
  assert.equal(j.recursos.almacenamiento, null);
  const memoria = j.alertas.find((a) => a.recurso === 'servidor');
  assert.equal(memoria.nivel, 'critico'); // 94 %
  assert.equal(j.alertas.some((a) => a.recurso === 'almacenamiento'), false);
});

test('el limite de la base se puede cambiar con LIMITE_BD_MB', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simular(t, { bd: 100 });
  process.env.LIMITE_BD_MB = '110';
  t.after(() => { delete process.env.LIMITE_BD_MB; });
  const j = await (await pedir(url, '/admin/resumen', admin())).json();
  assert.equal(j.recursos.base_datos.porcentaje, 91);
  assert.equal(j.alertas[0].nivel, 'critico');
});

test('/admin/usuarios: limite por defecto 20, maximo 50, sin correo ni telefono, mas nuevos primero', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const token = admin();
  for (let i = 0; i < 4; i++) agregarUsuario(`lista${i}@ejemplo.com`, 'ClaveCorrecta123');
  const j = await (await pedir(url, '/admin/usuarios?limite=3', token)).json();
  assert.equal(j.length, 3);
  assert.deepEqual(Object.keys(j[0]), ['nombre', 'rol', 'fecha_registro', 'ultimo_acceso']);
  assert.ok(Date.parse(j[0].fecha_registro) >= Date.parse(j[1].fecha_registro));
  const muchos = await (await pedir(url, '/admin/usuarios?limite=9999', token)).json();
  assert.ok(muchos.length <= 50);
  assert.ok((await (await pedir(url, '/admin/usuarios?limite=abc', token)).json()).length <= 20);
});

test('registrarse con rol ADMIN es 400', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const r = await fetch(`${url}/auth/registro`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '198.51.100.7' },
    body: JSON.stringify({ nombre: 'X', telefono: '0997770001', email: 'quiere-admin@ejemplo.com', password: 'ClaveCorrecta123', rol: 'ADMIN', fecha_nacimiento: '1990-01-01' }),
  });
  assert.equal(r.status, 400);
  assert.equal(usuarios.has('quiere-admin@ejemplo.com'), false);
});

test('promoverAdmins cambia el rol por correo (sin importar mayusculas), es idempotente y no imprime correos', async () => {
  const a = agregarUsuario('jefe@ejemplo.com', 'ClaveCorrecta123');
  const b = agregarUsuario('otro@ejemplo.com', 'ClaveCorrecta123');
  const registro = [];
  const n = await promoverAdmins(pool, { emails: ' Jefe@Ejemplo.com , ,nadie@ejemplo.com', log: (m) => registro.push(m) });
  assert.equal(n, 1);
  assert.equal(a.rol, 'ADMIN');
  assert.equal(b.rol, 'CONTRATANTE');
  assert.equal(await promoverAdmins(pool, { emails: 'jefe@ejemplo.com', log: () => {} }), 0);
  assert.ok(registro.every((m) => !m.includes('@')));
  assert.equal(await promoverAdmins(pool, { emails: '', log: () => {} }), 0);
});

test('ultimo_acceso: se guarda en el login y a lo sumo una vez cada 10 minutos', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  olvidarAccesos();
  const u = agregarUsuario('acceso@ejemplo.com', 'ClaveCorrecta123');
  const r = await fetch(`${url}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '198.51.100.9' },
    body: JSON.stringify({ email: 'acceso@ejemplo.com', password: 'ClaveCorrecta123' }),
  });
  assert.equal(r.status, 200);
  await new Promise((x) => setImmediate(x));
  assert.ok(u.ultimo_acceso instanceof Date);
  const primero = u.ultimo_acceso;
  registrarAcceso(u.id); // dentro de los 10 minutos: no escribe
  await new Promise((x) => setImmediate(x));
  assert.equal(u.ultimo_acceso, primero);
  registrarAcceso(u.id, Date.now() + 11 * 60 * 1000); // pasados 10 minutos: escribe
  await new Promise((x) => setImmediate(x));
  assert.notEqual(u.ultimo_acceso, primero);
});

test('si guardar el ultimo acceso falla, la peticion sigue funcionando', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  olvidarAccesos();
  const u = agregarUsuario('acceso-falla@ejemplo.com', 'ClaveCorrecta123');
  const consulta = pool.query;
  const avisos = console.warn;
  console.warn = () => {};
  pool.query = async (sql, ...resto) => {
    if (sql.startsWith('UPDATE usuarios SET ultimo_acceso')) throw new Error('base caida');
    return consulta(sql, ...resto);
  };
  t.after(() => { pool.query = consulta; console.warn = avisos; });
  const r = await fetch(`${url}/usuarios/yo`, { headers: { Authorization: `Bearer ${tokenDe(u)}` } });
  assert.equal(r.status, 200);
});

test('resumen: moderacion_estado refleja el estado del filtro (dormido, cargando, activo, inactivo)', async (t) => {
  for (const estado of ['dormido', 'cargando', 'activo', 'inactivo']) {
    simular(t, { moderacion: estado !== 'inactivo', estado });
    const { servidor, url } = await encender();
    const r = await pedir(url, '/admin/resumen', admin());
    servidor.close();
    assert.equal(r.status, 200);
    const j = await r.json();
    assert.equal(j.recursos.moderacion_estado, estado);
    assert.equal(j.recursos.moderacion_activa, estado !== 'inactivo');
  }
});
