// Aviso de la app cuando bloquea una foto para adultos en el celular (filtro TFLite). La foto NO se envia:
// solo se anota el evento para el contador del panel de administracion.
const express = require('express');
const pool = require('../db');
const { registrarError } = require('../registro');
const { exigirToken } = require('../middleware/auth');

const router = express.Router();

const ORIGENES = ['servicio', 'portafolio', 'perfil', 'registro'];

// Limite en memoria: 30 eventos por usuario por hora. Pasado el limite se responde igual (204) pero no se guarda,
// para no darle pistas a nadie.
const MAX_POR_HORA = 30;
const VENTANA_MS = 60 * 60 * 1000;
const contadores = new Map(); // usuario_id -> { inicio, cantidad }

function permitido(usuarioId) {
  const ahora = Date.now();
  const c = contadores.get(usuarioId);
  if (!c || ahora - c.inicio >= VENTANA_MS) {
    contadores.set(usuarioId, { inicio: ahora, cantidad: 1 });
    return true;
  }
  c.cantidad += 1;
  return c.cantidad <= MAX_POR_HORA;
}

// Limpieza de ventanas vencidas para que el mapa no crezca sin fin
setInterval(() => {
  const ahora = Date.now();
  for (const [id, c] of contadores) if (ahora - c.inicio >= VENTANA_MS) contadores.delete(id);
}, VENTANA_MS).unref();

router.post('/eventos', exigirToken, async (req, res) => {
  const origen = req.body && req.body.origen;
  if (typeof origen !== 'string' || !ORIGENES.includes(origen)) {
    return res.status(400).json({ error: `origen invalido (use: ${ORIGENES.join(', ')})`, campo: 'origen' });
  }
  if (permitido(req.usuario.id)) {
    try {
      await pool.query('INSERT INTO moderacion_eventos (usuario_id, motivo, origen) VALUES ($1, $2, $3)', [
        req.usuario.id,
        'adulto',
        origen,
      ]);
    } catch (e) {
      registrarError(e); // el aviso es secundario: la app no debe enterarse de un fallo
    }
  }
  res.status(204).end();
});

module.exports = router;
