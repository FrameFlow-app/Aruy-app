// Panel de monitoreo para administradores (rol ADMIN). El control de acceso (exigirToken + exigirRol('ADMIN'))
// se aplica en app.js al registrar la ruta. Nunca devuelve correos ni telefonos.
const express = require('express');
const pool = require('../db');
const { registrarError } = require('../registro');
const almacenamiento = require('../almacenamiento');
const moderacion = require('../moderacion');

const router = express.Router();
router.use((req, res, next) => {
  res.set('Cache-Control', 'no-store');
  next();
});

const ZONA = 'America/Guayaquil';
const MB = 1024 * 1024;
const LIMITE_MEMORIA_MB = 512; // Render gratis

const limiteDe = (variable, porDefecto) => {
  const n = Number(process.env[variable]);
  return Number.isFinite(n) && n > 0 ? n : porDefecto;
};
const redondear = (n, decimales = 1) => {
  const f = 10 ** decimales;
  return Math.round(n * f) / f;
};

// Fuentes de las mediciones externas; las pruebas las reemplazan (fuentes.tamanoBd = async () => bytes, etc.)
const fuentes = {
  async tamanoBd() {
    const r = await pool.query('SELECT pg_database_size(current_database())::float8 AS bytes');
    return Number(r.rows[0].bytes);
  },
  tamanoAlmacenamiento: () => almacenamiento.tamanoAlmacenamiento(), // { bytes, archivos } o null
  memoriaBytes: () => process.memoryUsage().rss,
  encendidoSegundos: () => process.uptime(),
  moderacionActiva: () => moderacion.moderacionActiva(),
  moderacionEstado: () => moderacion.estadoModeracion(),
};

function recurso(usadoBytes, limiteMb) {
  const usadoMb = usadoBytes / MB;
  return { usado_mb: redondear(usadoMb), limite_mb: limiteMb, porcentaje: Math.round((usadoMb / limiteMb) * 100) };
}

const nivelDe = (porcentaje) => (porcentaje >= 90 ? 'critico' : porcentaje >= 80 ? 'aviso' : null);

// Dias (AAAA-MM-DD, hora de Ecuador) desde hace 29 dias hasta hoy
function ultimosDias(n, ahora = new Date()) {
  const dias = [];
  const ecuador = ahora.getTime() - 5 * 3600 * 1000; // Ecuador no tiene horario de verano: siempre UTC-5
  for (let i = n - 1; i >= 0; i--) dias.push(new Date(ecuador - i * 24 * 3600 * 1000).toISOString().slice(0, 10));
  return dias;
}

const seguro = async (promesa, porDefecto) => {
  try {
    return await promesa;
  } catch (e) {
    registrarError(e);
    return porDefecto;
  }
};

router.get('/resumen', async (req, res) => {
  try {
    const [u, porDia, uso, bytesBd, alm] = await Promise.all([
      pool.query(
        `SELECT COUNT(*)::int AS total,
                COUNT(*) FILTER (WHERE rol = 'PRESTADOR')::int AS prestador,
                COUNT(*) FILTER (WHERE rol = 'CONTRATANTE')::int AS contratante,
                COUNT(*) FILTER (WHERE rol = 'ADMIN')::int AS admin,
                COUNT(*) FILTER (WHERE (fecha_registro AT TIME ZONE '${ZONA}')::date = (NOW() AT TIME ZONE '${ZONA}')::date)::int AS nuevos_hoy,
                COUNT(*) FILTER (WHERE fecha_registro >= NOW() - INTERVAL '7 days')::int AS nuevos_7d,
                COUNT(*) FILTER (WHERE fecha_registro >= NOW() - INTERVAL '30 days')::int AS nuevos_30d,
                COUNT(*) FILTER (WHERE ultimo_acceso >= NOW() - INTERVAL '24 hours')::int AS activos_24h,
                COUNT(*) FILTER (WHERE ultimo_acceso >= NOW() - INTERVAL '7 days')::int AS activos_7d
         FROM usuarios`
      ),
      pool.query(
        `SELECT to_char(fecha_registro AT TIME ZONE '${ZONA}', 'YYYY-MM-DD') AS fecha, COUNT(*)::int AS cantidad
         FROM usuarios WHERE fecha_registro >= NOW() - INTERVAL '31 days' GROUP BY 1`
      ),
      seguro(
        pool.query(
          `SELECT (SELECT COUNT(*)::int FROM servicios) AS servicios_publicados,
                  (SELECT COUNT(*)::int FROM fotos_portafolio) AS fotos,
                  (SELECT COUNT(*)::int FROM solicitudes WHERE fecha_creacion >= NOW() - INTERVAL '7 days') AS solicitudes_7d,
                  (SELECT COUNT(*)::int FROM moderacion_eventos WHERE fecha >= NOW() - INTERVAL '30 days') AS fotos_bloqueadas_30d`
        ),
        { rows: [{}] }
      ),
      seguro(fuentes.tamanoBd(), null),
      seguro(fuentes.tamanoAlmacenamiento(), null),
    ]);

    const cuentas = u.rows[0];
    const porFecha = new Map(porDia.rows.map((x) => [x.fecha, Number(x.cantidad)]));
    const limiteBd = limiteDe('LIMITE_BD_MB', 512);
    const limiteStorage = limiteDe('LIMITE_STORAGE_MB', 1024);
    const memoria = fuentes.memoriaBytes();
    const baseDatos = bytesBd === null ? null : recurso(bytesBd, limiteBd);
    const almacenamientoRes = alm ? { ...recurso(alm.bytes, limiteStorage), archivos: alm.archivos } : null;
    const servidor = {
      ...(({ usado_mb, limite_mb, porcentaje }) => ({ memoria_mb: usado_mb, limite_mb, porcentaje }))(recurso(memoria, LIMITE_MEMORIA_MB)),
      encendido_horas: redondear(fuentes.encendidoSegundos() / 3600),
    };
    const moderacionActiva = Boolean(fuentes.moderacionActiva());

    const alertas = [];
    const avisar = (porcentaje, recursoNombre, mensaje) => {
      const nivel = nivelDe(porcentaje);
      if (nivel) alertas.push({ nivel, recurso: recursoNombre, mensaje: mensaje() });
    };
    if (baseDatos) {
      avisar(baseDatos.porcentaje, 'base_datos', () =>
        `La base de datos está al ${baseDatos.porcentaje} % (${Math.round(baseDatos.usado_mb)} de ${limiteBd} MB). Pronto se llenará: borra datos que ya no sirvan o pasa a un plan pago de Neon.`);
    }
    if (almacenamientoRes) {
      avisar(almacenamientoRes.porcentaje, 'almacenamiento', () =>
        `El almacenamiento de fotos está al ${almacenamientoRes.porcentaje} % (${Math.round(almacenamientoRes.usado_mb)} de ${limiteStorage} MB). Pronto se llenará: borra fotos que ya no sirvan o pasa a un plan pago de Supabase.`);
    }
    avisar(servidor.porcentaje, 'servidor', () =>
      `La memoria del servidor está al ${servidor.porcentaje} % (${Math.round(servidor.memoria_mb)} de ${LIMITE_MEMORIA_MB} MB). Si llega al límite el servidor se reiniciará: reinícialo desde Render o pasa a un plan con más memoria.`);
    if (!moderacionActiva) {
      alertas.push({
        nivel: 'aviso',
        recurso: 'moderacion',
        mensaje: 'El filtro de fotos para adultos no está funcionando: las fotos se están aceptando sin revisar. Revisa los registros del servidor en Render.',
      });
    }

    const usoFila = uso.rows[0] || {};
    res.json({
      usuarios: {
        total: cuentas.total,
        por_rol: { prestador: cuentas.prestador, contratante: cuentas.contratante, admin: cuentas.admin },
        nuevos_hoy: cuentas.nuevos_hoy,
        nuevos_7d: cuentas.nuevos_7d,
        nuevos_30d: cuentas.nuevos_30d,
        activos_24h: cuentas.activos_24h,
        activos_7d: cuentas.activos_7d,
        registros_por_dia: ultimosDias(30).map((fecha) => ({ fecha, cantidad: porFecha.get(fecha) || 0 })),
      },
      uso: {
        servicios_publicados: usoFila.servicios_publicados ?? 0,
        fotos: usoFila.fotos ?? 0,
        solicitudes_7d: usoFila.solicitudes_7d ?? 0,
        fotos_bloqueadas_30d: usoFila.fotos_bloqueadas_30d ?? 0,
      },
      recursos: { base_datos: baseDatos, almacenamiento: almacenamientoRes, servidor, moderacion_activa: moderacionActiva, moderacion_estado: fuentes.moderacionEstado() },
      alertas,
      generado: new Date().toISOString(),
    });
  } catch (e) {
    registrarError(e);
    res.status(500).json({ error: 'Error al armar el resumen' });
  }
});

// Ultimas cuentas creadas: sin correo ni telefono
router.get('/usuarios', async (req, res) => {
  const pedido = Number.parseInt(req.query.limite, 10);
  const limite = Number.isInteger(pedido) && pedido > 0 ? Math.min(pedido, 50) : 20;
  try {
    const r = await pool.query(
      'SELECT nombre, rol, fecha_registro, ultimo_acceso FROM usuarios ORDER BY fecha_registro DESC LIMIT $1',
      [limite]
    );
    res.json(
      r.rows.map((x) => ({
        nombre: x.nombre,
        rol: x.rol,
        fecha_registro: x.fecha_registro ? new Date(x.fecha_registro).toISOString() : null,
        ultimo_acceso: x.ultimo_acceso ? new Date(x.ultimo_acceso).toISOString() : null,
      }))
    );
  } catch (e) {
    registrarError(e);
    res.status(500).json({ error: 'Error al consultar los usuarios' });
  }
});

module.exports = router;
module.exports.fuentes = fuentes;
