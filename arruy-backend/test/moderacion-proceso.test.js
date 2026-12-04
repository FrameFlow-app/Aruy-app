const test = require('node:test');
const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const sharp = require('sharp');
const moderacion = require('../moderacion');

const BUENOS = { Neutral: 0.9, Drawing: 0.05, Sexy: 0.03, Porn: 0.01, Hentai: 0.01 };
const espera = (ms) => new Promise((r) => setTimeout(r, ms));
const jpg = () => sharp({ create: { width: 64, height: 48, channels: 3, background: { r: 200, g: 120, b: 40 } } }).jpeg().toBuffer();

// "Hijo" falso: imita lo que usa moderacion.js (send, kill, on('message'|'exit'|'error')).
// 'comportamiento(hijo, mensaje)' decide como responde.
function montar(t, comportamiento, env = {}) {
  const anteriores = {};
  for (const [k, v] of Object.entries(env)) { anteriores[k] = process.env[k]; process.env[k] = v; }
  const hijos = [];
  moderacion.usarClasificador(null);
  moderacion.usarFabricaProceso(() => {
    const h = new EventEmitter();
    h.matado = false;
    h.mensajes = [];
    h.kill = () => { h.matado = true; };
    h.send = (m) => { h.mensajes.push(m); setImmediate(() => comportamiento(h, m)); return true; };
    hijos.push(h);
    setImmediate(() => h.emit('message', { listo: true, backend: 'wasm' }));
    return h;
  });
  t.after(() => {
    moderacion.apagarModeracion();
    moderacion.usarFabricaProceso(null);
    for (const [k, v] of Object.entries(anteriores)) { if (v === undefined) delete process.env[k]; else process.env[k] = v; }
  });
  return hijos;
}

const responder = (h, m) => h.emit('message', { id: m.id, puntajes: BUENOS });

test('el hijo se lanza bajo demanda con la primera foto y se reutiliza', async (t) => {
  const hijos = montar(t, responder);
  assert.equal(hijos.length, 0);
  assert.equal(moderacion.estadoModeracion(), 'dormido');
  const r = await moderacion.revisarImagen(await jpg());
  assert.equal(r.apta, true);
  assert.equal(r.motivo, 'ok');
  assert.equal(hijos.length, 1);
  assert.equal(moderacion.estadoModeracion(), 'activo');
  // La imagen llega preprocesada: RGB crudo de 224 x 224
  assert.equal(hijos[0].mensajes[0].imagen.length, 224 * 224 * 3);
  await moderacion.revisarImagen(await jpg());
  assert.equal(hijos.length, 1, 'la segunda foto reutiliza el mismo hijo');
});

test('el hijo se apaga solo tras NSFW_INACTIVIDAD_MS sin fotos y se relanza con la siguiente', async (t) => {
  const hijos = montar(t, responder, { NSFW_INACTIVIDAD_MS: '60' });
  await moderacion.revisarImagen(await jpg());
  assert.equal(hijos[0].matado, false);
  await espera(250);
  assert.equal(hijos[0].matado, true);
  assert.equal(moderacion.estadoModeracion(), 'dormido');
  assert.equal(moderacion.moderacionActiva(), true, 'apagarse por inactividad no es un fallo');
  const r = await moderacion.revisarImagen(await jpg());
  assert.equal(r.motivo, 'ok');
  assert.equal(hijos.length, 2);
});

test('una foto nueva reinicia el plazo de inactividad', async (t) => {
  const hijos = montar(t, responder, { NSFW_INACTIVIDAD_MS: '200' });
  await moderacion.revisarImagen(await jpg());
  await espera(120);
  await moderacion.revisarImagen(await jpg());
  await espera(120); // 240 ms desde la primera, pero solo 120 desde la ultima
  assert.equal(hijos[0].matado, false);
  await espera(250);
  assert.equal(hijos[0].matado, true);
});

test('si el hijo muere: la foto se acepta (fail-open) y la siguiente foto lo relanza', async (t) => {
  let n = 0;
  const hijos = montar(t, (h, m) => {
    n += 1;
    if (n === 1) h.emit('exit', 1, null); // muere sin responder
    else responder(h, m);
  });
  const r1 = await moderacion.revisarImagen(await jpg());
  assert.equal(r1.apta, true);
  assert.equal(r1.motivo, 'moderacion_inactiva');
  assert.equal(moderacion.moderacionActiva(), false);
  assert.equal(moderacion.estadoModeracion(), 'inactivo');
  const r2 = await moderacion.revisarImagen(await jpg());
  assert.equal(r2.motivo, 'ok');
  assert.equal(hijos.length, 2, 'se lanzo un hijo nuevo');
  assert.equal(moderacion.moderacionActiva(), true);
  assert.equal(moderacion.estadoModeracion(), 'activo');
});

test('si el hijo responde con error: fail-open y el filtro queda inactivo', async (t) => {
  montar(t, (h, m) => h.emit('message', { id: m.id, error: 'boom' }));
  const r = await moderacion.revisarImagen(await jpg());
  assert.equal(r.motivo, 'moderacion_inactiva');
  assert.equal(moderacion.estadoModeracion(), 'inactivo');
});

test('timeout: si el hijo no responde, la foto se acepta y el hijo se descarta', async (t) => {
  let n = 0;
  const hijos = montar(t, (h, m) => { n += 1; if (n > 1) responder(h, m); }, { NSFW_TIMEOUT_MS: '80' });
  const t0 = Date.now();
  const r = await moderacion.revisarImagen(await jpg());
  assert.ok(Date.now() - t0 < 1500);
  assert.equal(r.apta, true);
  assert.equal(r.motivo, 'moderacion_inactiva');
  assert.equal(hijos[0].matado, true);
  assert.equal(moderacion.moderacionActiva(), false);
  const r2 = await moderacion.revisarImagen(await jpg());
  assert.equal(r2.motivo, 'ok');
  assert.equal(hijos.length, 2);
});

test('cola: una foto a la vez, hasta 6 en espera y 503 si hay mas', async (t) => {
  let enCurso = 0;
  let maximo = 0;
  const hijos = montar(t, (h, m) => {
    enCurso += 1;
    maximo = Math.max(maximo, enCurso);
    setTimeout(() => { enCurso -= 1; responder(h, m); }, 20);
  });
  const foto = await jpg();
  const lote = Array.from({ length: 8 }, () => moderacion.revisarImagen(foto).then((r) => r, (e) => e));
  const resultados = await Promise.all(lote);
  const rechazadas = resultados.filter((x) => x instanceof Error);
  assert.equal(rechazadas.length, 1);
  assert.equal(rechazadas[0].status, 503);
  assert.equal(resultados.filter((x) => x.motivo === 'ok').length, 7);
  assert.equal(maximo, 1, 'el hijo nunca recibe dos fotos a la vez');
  assert.equal(hijos.length, 1);
});

test('apagarModeracion mata el hijo (cierre del servidor)', async (t) => {
  const hijos = montar(t, responder);
  await moderacion.revisarImagen(await jpg());
  moderacion.apagarModeracion();
  assert.equal(hijos[0].matado, true);
  assert.equal(moderacion.estadoModeracion(), 'dormido');
});
