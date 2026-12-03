// Cuentas administradoras: ADMIN_EMAILS (correos separados por coma) se promueven a rol ADMIN al arrancar.
// Es idempotente. En el log solo va la cantidad, nunca los correos.
async function promoverAdmins(pool, { emails = process.env.ADMIN_EMAILS, log = console.log } = {}) {
  const lista = String(emails || '')
    .split(',')
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  if (lista.length === 0) return 0;
  const r = await pool.query("UPDATE usuarios SET rol = 'ADMIN' WHERE lower(email) = ANY($1) AND rol <> 'ADMIN'", [lista]);
  const cambiados = r.rowCount || 0;
  log(`Administradores: ${cambiados} usuario(s) promovido(s) a ADMIN (${lista.length} correo(s) en ADMIN_EMAILS)`);
  return cambiados;
}

module.exports = { promoverAdmins };
