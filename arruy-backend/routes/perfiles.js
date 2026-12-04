const express = require('express');
const crypto = require('crypto');
const pool = require('../db');
const { registrarError } = require('../registro');
const { exigirToken, exigirRol, firmarToken } = require('../middleware/auth');
const { textoValido, esUuid, limpiarOficios } = require('../validar');
const { urlPublica } = require('../almacenamiento');
const { aWhatsapp } = require('../whatsapp');
const router = express.Router();

const COLUMNAS =
  'id, usuario_id, oficio_principal, oficios, descripcion_profesional, zona_cobertura, anios_experiencia, disponible';

const COLUMNAS_USUARIO = 'id, nombre, telefono, rol, estado_verificacion, foto_perfil, activo';

// "oficios" puede ser null en perfiles anteriores a esta columna: se completa con el oficio principal
const aPerfil = (p) => ({ ...p, id: String(p.id), usuario_id: String(p.usuario_id), oficios: p.oficios || [p.oficio_principal] });
const aniosValidos = (v) => Number.isInteger(v) && v >= 0 && v <= 80;

// Mi propio perfil de prestador
router.get('/yo', exigirToken, exigirRol('PRESTADOR'), async (req, res) => {
  try {
    const r = await pool.query(`SELECT ${COLUMNAS} FROM perfiles_prestadores WHERE usuario_id = $1`, [req.usuario.id]);
    if (r.rows.length === 0) return res.status(404).json({ error: 'Todavia no tienes perfil de prestador' });
    res.json(aPerfil(r.rows[0]));
  } catch (e) {
    registrarError(e);
    res.status(500).json({ error: 'Error al consultar el perfil' });
  }
});

// Editar mi perfil: solo se cambian los campos que se envian (el perfil no se borra)
router.patch('/yo', exigirToken, exigirRol('PRESTADOR'), async (req, res) => {
  const b = req.body || {};
  const sets = [];
  const vals = [];
  const poner = (columna, valor) => { vals.push(valor); sets.push(`${columna} = $${vals.length}`); };

  if (b.oficios !== undefined || b.oficio_principal !== undefined) {
    const o = limpiarOficios(b);
    if (o.error) return res.status(400).json({ error: o.error, campo: 'oficios' });
    poner('oficio_principal', o.oficios[0]);
    poner('oficios', o.oficios);
  }
  if (b.zona_cobertura !== undefined) {
    if (!textoValido(b.zona_cobertura, 100)) return res.status(400).json({ error: 'zona_cobertura invalida' });
    poner('zona_cobertura', b.zona_cobertura.trim());
  }
  if (b.descripcion_profesional !== undefined) {
    if (b.descripcion_profesional !== null && !textoValido(b.descripcion_profesional, 2000)) {
      return res.status(400).json({ error: 'descripcion_profesional invalida' });
    }
    poner('descripcion_profesional', b.descripcion_profesional === null ? null : b.descripcion_profesional.trim());
  }
  if (b.anios_experiencia !== undefined) {
    if (b.anios_experiencia !== null && !aniosValidos(b.anios_experiencia)) {
      return res.status(400).json({ error: 'anios_experiencia debe ser un entero entre 0 y 80' });
    }
    poner('anios_experiencia', b.anios_experiencia);
  }
  if (b.disponible !== undefined) {
    if (typeof b.disponible !== 'boolean') return res.status(400).json({ error: 'disponible debe ser true o false' });
    poner('disponible', b.disponible);
  }
  if (sets.length === 0) return res.status(400).json({ error: 'No enviaste ningun campo para cambiar' });

  try {
    vals.push(req.usuario.id);
    const r = await pool.query(
      `UPDATE perfiles_prestadores SET ${sets.join(', ')} WHERE usuario_id = $${vals.length} RETURNING ${COLUMNAS}`,
      vals
    );
    if (r.rows.length === 0) return res.status(404).json({ error: 'Todavia no tienes perfil de prestador' });
    res.json(aPerfil(r.rows[0]));
  } catch (e) {
    registrarError(e);
    res.status(500).json({ error: 'Error al editar el perfil' });
  }
});

// Perfil PUBLICO de un prestador. El id es el prestador_id de los servicios (el id del PERFIL).
// No pide token: la app lo usa para mostrar el nombre, la foto, la calificacion y el boton de WhatsApp.
router.get('/:id', async (req, res) => {
  if (!esUuid(req.params.id)) return res.status(400).json({ error: 'Id invalido' });
  try {
    const r = await pool.query(
      `SELECT pp.id, pp.usuario_id, pp.oficio_principal, pp.oficios, pp.descripcion_profesional, pp.zona_cobertura,
              pp.anios_experiencia, pp.disponible, u.nombre, u.telefono, u.foto_perfil, u.estado_verificacion
       FROM perfiles_prestadores pp JOIN usuarios u ON u.id = pp.usuario_id
       WHERE pp.id = $1 AND u.activo = true`,
      [req.params.id]
    );
    if (r.rows.length === 0) return res.status(404).json({ error: 'Prestador no encontrado' });
    const c = await pool.query(
      'SELECT COUNT(*)::int AS total, AVG(puntuacion)::float8 AS promedio FROM calificaciones WHERE perfil_prestador_id = $1',
      [req.params.id]
    );
    const p = r.rows[0];
    res.json({
      id: String(p.id),
      usuario_id: String(p.usuario_id),
      nombre: p.nombre,
      telefono: p.telefono ?? '',
      whatsapp: aWhatsapp(p.telefono),
      foto_perfil: urlPublica(p.foto_perfil),
      estado_verificacion: p.estado_verificacion,
      oficio_principal: p.oficio_principal,
      oficios: p.oficios || [p.oficio_principal],
      descripcion_profesional: p.descripcion_profesional,
      zona_cobertura: p.zona_cobertura,
      anios_experiencia: p.anios_experiencia,
      disponible: p.disponible,
      calificacion_promedio: c.rows[0].total ? Math.round(Number(c.rows[0].promedio) * 10) / 10 : null,
      total_calificaciones: c.rows[0].total,
    });
  } catch (e) {
    registrarError(e);
    res.status(500).json({ error: 'Error al consultar el prestador' });
  }
});

// Crear mi perfil (para prestadores que se registraron sin perfil)
router.post('/', exigirToken, exigirRol('PRESTADOR'), async (req, res) => {
  const { zona_cobertura, descripcion_profesional, anios_experiencia } = req.body || {};
  const o = limpiarOficios(req.body || {});
  if (o.error) return res.status(400).json({ error: o.error, campo: 'oficios' });
  if (!textoValido(zona_cobertura, 100)) return res.status(400).json({ error: 'zona_cobertura es obligatoria' });
  if (descripcion_profesional != null && !textoValido(descripcion_profesional, 2000)) {
    return res.status(400).json({ error: 'descripcion_profesional invalida' });
  }
  if (anios_experiencia != null && !aniosValidos(anios_experiencia)) {
    return res.status(400).json({ error: 'anios_experiencia debe ser un entero entre 0 y 80' });
  }
  try {
    const r = await pool.query(
      `INSERT INTO perfiles_prestadores
         (id, usuario_id, oficio_principal, descripcion_profesional, zona_cobertura, anios_experiencia, disponible, oficios)
       VALUES ($1, $2, $3, $4, $5, $6, true, $7)
       RETURNING ${COLUMNAS}`,
      [
        crypto.randomUUID(), req.usuario.id, o.oficios[0],
        descripcion_profesional == null ? null : descripcion_profesional.trim(),
        zona_cobertura.trim(), anios_experiencia ?? null, o.oficios,
      ]
    );
    res.status(201).json(aPerfil(r.rows[0]));
  } catch (e) {
    if (e.code === '23505') return res.status(409).json({ error: 'Ya tienes un perfil de prestador' });
    registrarError(e);
    res.status(500).json({ error: 'Error al crear el perfil' });
  }
});

// "Quiero ofrecer servicios": una persona que se registro como CONTRATANTE pasa a PRESTADOR con la MISMA cuenta
// (mismo correo y contrasena; no hace falta crear otra). Se crea su perfil y se cambia su rol en una sola
// transaccion. Devuelve un token NUEVO, porque el rol viaja dentro del token.
router.post('/activar', exigirToken, async (req, res) => {
  const { zona_cobertura, descripcion_profesional, anios_experiencia } = req.body || {};
  const o = limpiarOficios(req.body || {});
  if (o.error) return res.status(400).json({ error: o.error, campo: 'oficios' });
  if (!textoValido(zona_cobertura, 100)) return res.status(400).json({ error: 'zona_cobertura es obligatoria' });
  if (descripcion_profesional != null && !textoValido(descripcion_profesional, 2000)) {
    return res.status(400).json({ error: 'descripcion_profesional invalida' });
  }
  if (anios_experiencia != null && !aniosValidos(anios_experiencia)) {
    return res.status(400).json({ error: 'anios_experiencia debe ser un entero entre 0 y 80' });
  }
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const u = await client.query(
      `SELECT ${COLUMNAS_USUARIO} FROM usuarios WHERE id = $1 FOR UPDATE`,
      [req.usuario.id]
    );
    if (u.rows.length === 0 || !u.rows[0].activo) {
      await client.query('ROLLBACK');
      return res.status(404).json({ error: 'Usuario no encontrado' });
    }
    const existente = await client.query('SELECT id FROM perfiles_prestadores WHERE usuario_id = $1', [req.usuario.id]);
    if (existente.rows.length > 0) {
      await client.query('ROLLBACK');
      return res.status(409).json({ error: 'Ya ofreces servicios con esta cuenta' });
    }
    const perfilId = crypto.randomUUID();
    await client.query(
      `INSERT INTO perfiles_prestadores
         (id, usuario_id, oficio_principal, descripcion_profesional, zona_cobertura, anios_experiencia, disponible, oficios)
       VALUES ($1, $2, $3, $4, $5, $6, true, $7)`,
      [
        perfilId, req.usuario.id, o.oficios[0],
        descripcion_profesional == null ? null : descripcion_profesional.trim(),
        zona_cobertura.trim(), anios_experiencia ?? null, o.oficios,
      ]
    );
    const actualizado = await client.query(
      `UPDATE usuarios SET rol = 'PRESTADOR' WHERE id = $1 RETURNING ${COLUMNAS_USUARIO}`,
      [req.usuario.id]
    );
    await client.query('COMMIT');
    const usuario = actualizado.rows[0];
    res.status(201).json({
      token: firmarToken(usuario),
      usuario: { ...usuario, id: String(usuario.id), telefono: usuario.telefono ?? '', foto_perfil: urlPublica(usuario.foto_perfil) },
      perfil_prestador_id: perfilId,
    });
  } catch (e) {
    await client.query('ROLLBACK').catch(() => {});
    if (e.code === '23505') return res.status(409).json({ error: 'Ya ofreces servicios con esta cuenta' });
    registrarError(e);
    res.status(500).json({ error: 'Error al activar tu perfil de prestador' });
  } finally {
    client.release();
  }
});

module.exports = router;
