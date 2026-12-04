const test = require('node:test');
const assert = require('node:assert/strict');
const { encender, agregarUsuario, tokenDe, eventosModeracion } = require('./ayuda');

let red = 0;
const enviar = (url, cuerpo, token) =>
  fetch(`${url}/moderacion/eventos`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Forwarded-For': `198.51.100.${(red = (red % 250) + 1)}`,
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify(cuerpo),
  });

test('sin token es 401 y no inserta', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const antes = eventosModeracion.length;
  assert.equal((await enviar(url, { origen: 'perfil' })).status, 401);
  assert.equal(eventosModeracion.length, antes);
});

test('origen no valido es 400 con campo origen', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const token = tokenDe(agregarUsuario('mod-400@ejemplo.com', 'ClaveCorrecta123'));
  const antes = eventosModeracion.length;
  for (const cuerpo of [{ origen: 'otro' }, {}, { origen: 5 }, { origen: ['perfil'] }]) {
    const r = await enviar(url, cuerpo, token);
    assert.equal(r.status, 400);
    const j = await r.json();
    assert.equal(j.campo, 'origen');
    assert.ok(j.error);
  }
  assert.equal(eventosModeracion.length, antes);
});

test('caso normal: 204 sin cuerpo e inserta el evento', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const u = agregarUsuario('mod-204@ejemplo.com', 'ClaveCorrecta123');
  const antes = eventosModeracion.length;
  for (const origen of ['servicio', 'portafolio', 'perfil', 'registro']) {
    const r = await enviar(url, { origen }, tokenDe(u));
    assert.equal(r.status, 204);
    assert.equal(await r.text(), '');
  }
  const nuevos = eventosModeracion.slice(antes);
  assert.equal(nuevos.length, 4);
  assert.deepEqual(nuevos.map((e) => e.origen), ['servicio', 'portafolio', 'perfil', 'registro']);
  assert.ok(nuevos.every((e) => e.usuario_id === u.id && e.motivo === 'adulto'));
});

test('limite: el evento 31 en una hora responde 204 pero no inserta', async (t) => {
  const { servidor, url } = await encender();
  t.after(() => servidor.close());
  const u = agregarUsuario('mod-limite@ejemplo.com', 'ClaveCorrecta123');
  const token = tokenDe(u);
  const antes = eventosModeracion.length;
  for (let i = 1; i <= 30; i++) assert.equal((await enviar(url, { origen: 'perfil' }, token)).status, 204);
  assert.equal(eventosModeracion.length - antes, 30);
  const r = await enviar(url, { origen: 'perfil' }, token);
  assert.equal(r.status, 204);
  assert.equal(eventosModeracion.length - antes, 30, 'el 31 no se inserta');
  // otro usuario no se ve afectado
  const otro = agregarUsuario('mod-otro@ejemplo.com', 'ClaveCorrecta123');
  assert.equal((await enviar(url, { origen: 'perfil' }, tokenDe(otro))).status, 204);
  assert.equal(eventosModeracion.length - antes, 31);
});
