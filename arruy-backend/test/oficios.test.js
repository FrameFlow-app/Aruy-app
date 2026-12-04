const test = require('node:test');
const assert = require('node:assert/strict');
const { encender, agregarUsuario, crearPerfilDe, tokenDe } = require('./ayuda');
const { CATEGORIAS } = require('../validar');

let red = 0;
const llamar = (url, metodo, ruta, cuerpo, token) =>
  fetch(`${url}${ruta}`, {
    method: metodo,
    headers: {
      'Content-Type': 'application/json',
      'X-Forwarded-For': `203.0.113.${(red = (red % 250) + 1)}`,
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify(cuerpo),
  });

const registro = (url, extra) =>
  llamar(url, 'POST', '/auth/registro', {
    nombre: 'Prueba', password: 'ClaveCorrecta123', rol: 'PRESTADOR', fecha_nacimiento: '1990-01-01', zona_cobertura: 'Norte', ...extra,
  });

function prestador(correo) {
  const u = agregarUsuario(correo, 'ClaveCorrecta123', { rol: 'PRESTADOR' });
  const perfil = crearPerfilDe(u);
  Object.assign(perfil, { oficio_principal: 'Plomero', zona_cobertura: 'Norte', disponible: true });
  return { u, perfil, token: tokenDe(u) };
}

const servicio = (extra) => ({ titulo: 'Arreglo', descripcion: 'Descripcion', categoria: 'PLOMERIA', ...extra });

test('la lista de categorias tiene las 19 en orden', () => {
  assert.equal(CATEGORIAS.length, 19);
  assert.equal(CATEGORIAS[0], 'PLOMERIA');
  assert.equal(CATEGORIAS[18], 'OTROS');
});

test('una categoria nueva se acepta y categoria_otro queda null', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const { token } = prestador('of-cat@ejemplo.com');
  const r = await llamar(url, 'POST', '/servicios', servicio({ categoria: 'MASCOTAS', categoria_otro: 'ignorado' }), token);
  assert.equal(r.status, 201);
  const s = await r.json();
  assert.equal(s.categoria, 'MASCOTAS');
  assert.equal(s.categoria_otro, null);
});

test('OTROS sin texto (vacio o solo espacios) es 400; con texto se guarda recortado', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const { token } = prestador('of-otros@ejemplo.com');
  assert.equal((await llamar(url, 'POST', '/servicios', servicio({ categoria: 'OTROS' }), token)).status, 400);
  assert.equal((await llamar(url, 'POST', '/servicios', servicio({ categoria: 'OTROS', categoria_otro: '   ' }), token)).status, 400);
  assert.equal((await llamar(url, 'POST', '/servicios', servicio({ categoria: 'OTROS', categoria_otro: 'x'.repeat(61) }), token)).status, 400);
  const r = await llamar(url, 'POST', '/servicios', servicio({ categoria: 'OTROS', categoria_otro: '  Fotografia  ' }), token);
  assert.equal(r.status, 201);
  assert.equal((await r.json()).categoria_otro, 'Fotografia');
});

test('editar: cambiar a OTROS exige texto; el texto solo se acepta si la categoria actual es OTROS', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const { token } = prestador('of-editar@ejemplo.com');
  const creado = await (await llamar(url, 'POST', '/servicios', servicio(), token)).json();
  const ruta = `/servicios/${creado.id}`;
  assert.equal((await llamar(url, 'PATCH', ruta, { categoria: 'OTROS' }, token)).status, 400);
  assert.equal((await llamar(url, 'PATCH', ruta, { categoria_otro: 'Algo' }, token)).status, 200); // PLOMERIA: se guarda null
  const r = await llamar(url, 'PATCH', ruta, { categoria: 'OTROS', categoria_otro: 'Drones' }, token);
  assert.equal(r.status, 200);
  assert.equal((await r.json()).categoria_otro, 'Drones');
  assert.equal((await llamar(url, 'PATCH', ruta, { categoria_otro: '' }, token)).status, 400);
  const vuelta = await llamar(url, 'PATCH', ruta, { categoria: 'COCINA' }, token);
  assert.equal((await vuelta.json()).categoria_otro, null);
});

test('registro con varios oficios: se guardan y oficio_principal es el primero', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const r = await registro(url, { email: 'of-varios@ejemplo.com', telefono: '0990000001', oficios: ['  Plomero ', 'Electricista', 'Pintor'] });
  assert.equal(r.status, 201);
  const cuerpo = await r.json();
  const yo = await llamar(url, 'GET', '/perfiles/yo', undefined, cuerpo.token);
  const perfil = await yo.json();
  assert.deepEqual(perfil.oficios, ['Plomero', 'Electricista', 'Pintor']);
  assert.equal(perfil.oficio_principal, 'Plomero');
});

test('registro con mas de 3 oficios, repetidos, vacios o demasiado cortos/largos es 400', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const casos = [
    ['a1', 'b1', 'c1', 'd1'].map((x) => `Oficio ${x}`),
    [],
    ['Plomero', 'plomero'],
    ['P'],
    ['x'.repeat(61)],
    'Plomero',
  ];
  let n = 10;
  for (const oficios of casos) {
    const r = await registro(url, { email: `of-malo${n}@ejemplo.com`, telefono: `09900000${n++}`, oficios });
    assert.equal(r.status, 400, JSON.stringify(oficios));
  }
});

test('compatibilidad: solo oficio_principal (apps viejas) => oficios = [oficio_principal]', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const r = await registro(url, { email: 'of-viejo@ejemplo.com', telefono: '0990000002', oficio_principal: 'Albañil' });
  assert.equal(r.status, 201);
  const perfil = await (await llamar(url, 'GET', '/perfiles/yo', undefined, (await r.json()).token)).json();
  assert.deepEqual(perfil.oficios, ['Albañil']);
  assert.equal(perfil.oficio_principal, 'Albañil');
  assert.equal((await registro(url, { email: 'of-sin@ejemplo.com', telefono: '0990000003' })).status, 400);
});

test('PATCH /perfiles/yo: cambia los oficios, y solo oficio_principal tambien funciona', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const { token } = prestador('of-patch@ejemplo.com');
  const r = await llamar(url, 'PATCH', '/perfiles/yo', { oficios: ['Gasfitero', 'Soldador'] }, token);
  assert.equal(r.status, 200);
  const p = await r.json();
  assert.deepEqual(p.oficios, ['Gasfitero', 'Soldador']);
  assert.equal(p.oficio_principal, 'Gasfitero');
  assert.equal((await llamar(url, 'PATCH', '/perfiles/yo', { oficios: ['a', 'b', 'c', 'd'] }, token)).status, 400);
  const viejo = await (await llamar(url, 'PATCH', '/perfiles/yo', { oficio_principal: 'Pintor' }, token)).json();
  assert.deepEqual(viejo.oficios, ['Pintor']);
});

test('activar un perfil con varios oficios (misma cuenta) y POST /perfiles', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const u = agregarUsuario('of-activar@ejemplo.com', 'ClaveCorrecta123');
  const r = await llamar(url, 'POST', '/perfiles/activar', { oficios: ['Cerrajero', 'Mecanico'], zona_cobertura: 'Sur' }, tokenDe(u));
  assert.equal(r.status, 201);
  const nuevo = await (await llamar(url, 'GET', '/perfiles/yo', undefined, (await r.json()).token)).json();
  assert.deepEqual(nuevo.oficios, ['Cerrajero', 'Mecanico']);
  assert.equal(nuevo.oficio_principal, 'Cerrajero');
  const malo = agregarUsuario('of-activar2@ejemplo.com', 'ClaveCorrecta123');
  assert.equal((await llamar(url, 'POST', '/perfiles/activar', { oficios: [], zona_cobertura: 'Sur' }, tokenDe(malo))).status, 400);
});
