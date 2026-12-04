const test = require('node:test');
const assert = require('node:assert/strict');
const { asegurarEsquema, SENTENCIAS } = require('../esquema');

test('el esquema solo agrega cosas (IF NOT EXISTS) y nunca borra datos; los ajustes son idempotentes', () => {
  for (const { nombre, sql, ajuste } of SENTENCIAS) {
    if (ajuste) continue; // revisados abajo
    assert.match(sql, /IF NOT EXISTS/i, nombre);
    // ("ON DELETE CASCADE" es una regla de la tabla nueva, no un borrado de datos)
    assert.doesNotMatch(sql, /(DROP|TRUNCATE)|DELETE\s+FROM|UPDATE\s+\w+\s+SET/i, nombre);
  }
  for (const { nombre, sql, ajuste } of SENTENCIAS.filter((x) => x.ajuste)) {
    assert.doesNotMatch(sql, /TRUNCATE|DELETE\s+FROM|DROP\s+(TABLE|COLUMN)/i, nombre);
    if (/DROP\s+CONSTRAINT/i.test(sql)) assert.match(sql, /DROP CONSTRAINT IF EXISTS[\s\S]*ADD CONSTRAINT/i, nombre); // se vuelve a crear
    if (/UPDATE/i.test(sql)) assert.match(sql, /WHERE\s+oficios IS NULL/i, nombre); // solo rellena lo que falta
    assert.ok(ajuste);
  }
});

test('ejecuta todas las preparaciones en orden', async () => {
  const hechas = [];
  const pool = { query: async (sql) => { hechas.push(sql); return { rows: [] }; } };
  const r = await asegurarEsquema(pool, { log: () => {} });
  assert.equal(hechas.length, SENTENCIAS.length);
  assert.ok(r.every((x) => x.ok));
});

test('si una preparacion falla (por permisos, por ejemplo) se anota y las demas siguen', async () => {
  const avisos = [];
  const pool = {
    query: async (sql) => {
      if (sql.includes('CREATE TABLE IF NOT EXISTS solicitudes')) throw new Error('permiso denegado');
      return { rows: [] };
    },
  };
  const r = await asegurarEsquema(pool, { log: (m) => avisos.push(m) });
  assert.equal(r.filter((x) => !x.ok).length, 1);
  assert.equal(r.filter((x) => x.ok).length, SENTENCIAS.length - 1);
  assert.match(avisos[0], /permiso denegado/);
});
