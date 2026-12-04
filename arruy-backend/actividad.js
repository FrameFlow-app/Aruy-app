// Ultimo acceso de cada usuario (usuarios.ultimo_acceso), para el panel de monitoreo.
// A lo sumo una escritura cada 10 minutos por usuario (Map en memoria) y sin hacer esperar a la peticion:
// se dispara la consulta y, si falla, solo se anota.
const INTERVALO_MS = 10 * 60 * 1000;
const ultimos = new Map(); // usuarioId -> momento de la ultima escritura

function registrarAcceso(usuarioId, ahora = Date.now()) {
  try {
    const id = String(usuarioId || '');
    if (!id) return;
    const previo = ultimos.get(id);
    if (previo !== undefined && ahora - previo < INTERVALO_MS) return;
    ultimos.set(id, ahora);
    if (ultimos.size > 5000) {
      for (const [k, t] of ultimos) if (ahora - t >= INTERVALO_MS) ultimos.delete(k);
    }
    const pool = require('./db'); // perezoso: asi el middleware se puede cargar sin base configurada
    Promise.resolve(pool.query('UPDATE usuarios SET ultimo_acceso = NOW() WHERE id = $1', [id])).catch((e) => {
      ultimos.delete(id); // se vuelve a intentar en el siguiente acceso
      console.warn('No se pudo guardar el ultimo acceso:', e && e.message);
    });
  } catch (e) {
    console.warn('No se pudo guardar el ultimo acceso:', e && e.message);
  }
}

const olvidarAccesos = () => ultimos.clear(); // solo para pruebas

module.exports = { registrarAcceso, olvidarAccesos, INTERVALO_MS };
