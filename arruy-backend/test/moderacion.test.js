const test = require('node:test');
const assert = require('node:assert/strict');

process.env.SUPABASE_URL = 'https://proyecto-de-prueba.supabase.co';
process.env.SUPABASE_SECRET_KEY = 'sb_secret_clave_de_prueba';
process.env.SUPABASE_STORAGE_BUCKET = 'aruy-portafolio';

const sharp = require('sharp');
const { encender, agregarUsuario, crearPerfilDe, crearServicioDe, tokenDe, fotos, eventosModeracion } = require('./ayuda');
const moderacion = require('../moderacion');

let red = 0;
const ip = () => `203.0.113.${(red = (red % 250) + 1)}`;

async function jpg() {
  return sharp({ create: { width: 64, height: 48, channels: 3, background: { r: 200, g: 120, b: 40 } } }).jpeg().toBuffer();
}

// Las subidas a Supabase se simulan; las llamadas al servidor de la prueba pasan tal cual.
function simularSupabase(t) {
  const original = globalThis.fetch;
  const subidas = [];
  globalThis.fetch = async (url, opciones) => {
    if (String(url).startsWith('https://proyecto-de-prueba.supabase.co')) {
      if (opciones && opciones.method === 'POST') subidas.push(String(url));
      return { ok: true, status: 200, text: async () => '' };
    }
    return original(url, opciones);
  };
  t.after(() => { globalThis.fetch = original; moderacion.usarClasificador(null); });
  return subidas;
}

function prestadorConServicio(correo) {
  const u = agregarUsuario(correo, 'ClaveCorrecta123', { rol: 'PRESTADOR' });
  const servicio = crearServicioDe(crearPerfilDe(u));
  return { u, servicio, token: tokenDe(u) };
}

const subirFoto = async (url, servicioId, token, cuerpo) =>
  fetch(`${url}/servicios/${servicioId}/fotos`, {
    method: 'POST',
    headers: { 'Content-Type': 'image/jpeg', Authorization: `Bearer ${token}`, 'X-Forwarded-For': ip() },
    body: cuerpo,
  });

test('foto apta: se acepta (201) y se guarda', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const subidas = simularSupabase(t);
  moderacion.usarClasificador(async () => ({ Neutral: 0.9, Drawing: 0.05, Sexy: 0.03, Porn: 0.01, Hentai: 0.01 }));
  const { servicio, token } = prestadorConServicio('mod-apta@ejemplo.com');
  const r = await subirFoto(url, servicio.id, token, await jpg());
  assert.equal(r.status, 201);
  assert.equal(subidas.length, 1);
  assert.equal(fotos.filter((f) => f.servicio_id === servicio.id).length, 1);
});

test('foto no apta (Porn + Hentai alto): 422, no se sube ni se guarda, y queda el evento', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const subidas = simularSupabase(t);
  moderacion.usarClasificador(async () => ({ Neutral: 0.2, Porn: 0.45, Hentai: 0.2, Sexy: 0.1, Drawing: 0.05 }));
  const { u, servicio, token } = prestadorConServicio('mod-porn@ejemplo.com');
  const r = await subirFoto(url, servicio.id, token, await jpg());
  assert.equal(r.status, 422);
  assert.deepEqual(await r.json(), { error: 'La foto no se puede publicar en Aruy: parece contenido para adultos.', campo: 'foto' });
  assert.equal(subidas.length, 0);
  assert.equal(fotos.filter((f) => f.servicio_id === servicio.id).length, 0);
  assert.deepEqual(eventosModeracion.filter((e) => e.usuario_id === u.id), [{ usuario_id: u.id, motivo: 'porn' }]);
});

test('foto muy sugerente (Sexy alto): tambien 422', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simularSupabase(t);
  moderacion.usarClasificador(async () => ({ Sexy: 0.9, Neutral: 0.1 }));
  const { servicio, token } = prestadorConServicio('mod-sexy@ejemplo.com');
  assert.equal((await subirFoto(url, servicio.id, token, await jpg())).status, 422);
});

test('si el modelo falla, la foto se acepta y la moderacion queda inactiva', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simularSupabase(t);
  const avisos = console.warn;
  console.warn = () => {};
  const errores = console.error;
  console.error = () => {};
  t.after(() => { console.warn = avisos; console.error = errores; });
  moderacion.usarClasificador(async () => { throw new Error('modelo roto'); });
  const { servicio, token } = prestadorConServicio('mod-error@ejemplo.com');
  const r = await subirFoto(url, servicio.id, token, await jpg());
  assert.equal(r.status, 201);
  assert.equal(moderacion.moderacionActiva(), false);
  const rev = await moderacion.revisarImagen(Buffer.from('x'));
  assert.deepEqual({ apta: rev.apta, motivo: rev.motivo }, { apta: true, motivo: 'moderacion_inactiva' });
});

test('foto de perfil no apta: 422 y no se cambia la foto', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const subidas = simularSupabase(t);
  moderacion.usarClasificador(async () => ({ Porn: 0.95 }));
  const u = agregarUsuario('mod-perfil@ejemplo.com', 'ClaveCorrecta123');
  const r = await fetch(`${url}/usuarios/yo/foto`, {
    method: 'POST',
    headers: { 'Content-Type': 'image/jpeg', Authorization: `Bearer ${tokenDe(u)}`, 'X-Forwarded-For': ip() },
    body: await jpg(),
  });
  assert.equal(r.status, 422);
  assert.equal((await r.json()).campo, 'foto');
  assert.equal(subidas.length, 0);
  assert.equal(u.foto_perfil, null);
});

test('foto de perfil apta: se guarda', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  simularSupabase(t);
  moderacion.usarClasificador(async () => ({ Neutral: 0.99 }));
  const u = agregarUsuario('mod-perfil-ok@ejemplo.com', 'ClaveCorrecta123');
  const r = await fetch(`${url}/usuarios/yo/foto`, {
    method: 'POST',
    headers: { 'Content-Type': 'image/jpeg', Authorization: `Bearer ${tokenDe(u)}`, 'X-Forwarded-For': ip() },
    body: await jpg(),
  });
  assert.equal(r.status, 200);
  assert.ok(u.foto_perfil.startsWith('perfiles/'));
});
