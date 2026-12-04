// Ayuda para las pruebas: una base de datos falsa (en memoria) y un servidor en un puerto libre.
// Las pruebas NO tocan Neon ni Supabase.
process.env.JWT_SECRET = 'clave-de-prueba-solo-para-tests';
process.env.DATABASE_URL = 'postgresql://x:y@localhost/z';
process.env.TRUST_PROXY = '1'; // para poder simular redes distintas con X-Forwarded-For

const bcrypt = require('bcryptjs');

const usuarios = new Map(); // correo -> usuario
const perfiles = []; // { id, usuario_id }
const servicios = []; // { id, prestador_id, titulo, ... }
const calificaciones = []; // { contratante_id, perfil_prestador_id }
const solicitudes = []; // filas de la tabla solicitudes
const mensajes = []; // filas de la tabla mensajes
const codigos = []; // filas de la tabla codigos_recuperacion
const fotos = []; // filas de fotos_portafolio
const eventosModeracion = []; // filas de moderacion_eventos
let contador = 0;

function agregarUsuario(email, password, { rol = 'CONTRATANTE' } = {}) {
  const usuario = {
    id: `00000000-0000-4000-8000-${String(++contador).padStart(12, '0')}`,
    nombre: 'Prueba',
    telefono: '0991234567',
    rol,
    estado_verificacion: 'NO_SOLICITADA',
    foto_perfil: null,
    activo: true,
    password_hash: bcrypt.hashSync(password, 4),
  };
  usuarios.set(email, usuario);
  return usuario;
}

function crearPerfilDe(usuario) {
  const perfil = { id: `00000000-0000-4000-9000-${String(++contador).padStart(12, '0')}`, usuario_id: usuario.id };
  perfiles.push(perfil);
  return perfil;
}

function crearServicioDe(perfil, { titulo = 'Servicio de prueba', disponible = true } = {}) {
  const servicio = { id: `00000000-0000-4000-a000-${String(++contador).padStart(12, '0')}`, prestador_id: perfil.id, titulo, disponible };
  servicios.push(servicio);
  return servicio;
}

const porId = (id) => [...usuarios.values()].find((u) => u.id === id);
const sinHash = (u) => {
  const { password_hash: _oculto, ...resto } = u;
  return resto;
};

async function consulta(sql, parametros = []) {
  sql = sql.replace(/\s+/g, ' ').trim();
  const [p0, p1, p2, p3, p4, p5, p6, p7] = parametros;
  if (['BEGIN', 'COMMIT', 'ROLLBACK'].includes(sql)) return { rows: [] };
  if (sql.includes('password_hash FROM usuarios WHERE lower(email)')) {
    const u = usuarios.get(p0);
    return { rows: u ? [{ ...u }] : [] };
  }
  if (sql.startsWith('SELECT 1 FROM information_schema.columns')) {
    // AYUDA_SIN_COLUMNA_FECHA=1 simula una base a la que todavia no se le aplico db/001_fecha_nacimiento.sql
    return { rows: process.env.AYUDA_SIN_COLUMNA_FECHA ? [] : [{ '?column?': 1 }] };
  }
  if (sql.startsWith('SELECT id, nombre') && sql.endsWith('FROM usuarios WHERE id = $1')) {
    const u = porId(p0);
    return { rows: u ? [sinHash(u)] : [] };
  }
  if (sql.startsWith('SELECT 1 FROM usuarios WHERE lower(email)')) {
    return { rows: usuarios.has(p0) ? [{ '?column?': 1 }] : [] };
  }
  if (sql.startsWith('SELECT 1 FROM usuarios WHERE telefono')) {
    return { rows: [...usuarios.values()].some((u) => u.telefono === p0) ? [{ '?column?': 1 }] : [] };
  }
  if (sql.startsWith('INSERT INTO usuarios')) {
    const nuevo = {
      id: p0, nombre: p1, telefono: p2, rol: p3, estado_verificacion: 'NO_SOLICITADA', foto_perfil: p4, activo: true, password_hash: p6,
    };
    if (sql.includes('fecha_nacimiento')) nuevo.fecha_nacimiento = p7;
    usuarios.set(p5, nuevo);
    return { rows: [sinHash(nuevo)] };
  }
  if (sql.startsWith('SELECT id FROM perfiles_prestadores WHERE usuario_id')) {
    return { rows: perfiles.filter((x) => x.usuario_id === p0).map((x) => ({ id: x.id })) };
  }
  if (sql.includes('FROM usuarios WHERE id = $1 FOR UPDATE')) {
    const u = porId(p0);
    return { rows: u ? [sinHash(u)] : [] };
  }
  if (sql.startsWith('INSERT INTO perfiles_prestadores')) {
    const nuevo = { id: p0, usuario_id: p1, oficio_principal: p2, descripcion_profesional: p3, zona_cobertura: p4, anios_experiencia: p5, disponible: true, oficios: p6 };
    perfiles.push(nuevo);
    return { rows: [{ ...nuevo }] };
  }
  if (sql.startsWith('SELECT id, usuario_id, oficio_principal, oficios') && sql.includes('FROM perfiles_prestadores WHERE usuario_id = $1')) {
    return { rows: perfiles.filter((x) => x.usuario_id === p0).map((x) => ({ ...x })) };
  }
  if (sql.startsWith('UPDATE perfiles_prestadores SET')) {
    // "col = $n, col = $m ... WHERE usuario_id = $k"
    const perfil = perfiles.find((x) => x.usuario_id === parametros[parametros.length - 1]);
    if (!perfil) return { rows: [] };
    for (const [, col, n] of sql.matchAll(/(\w+) = \$(\d+)/g)) if (col !== 'usuario_id') perfil[col] = parametros[Number(n) - 1];
    return { rows: [{ ...perfil }] };
  }
  if (sql.startsWith('SELECT categoria FROM servicios WHERE id')) {
    const sv = servicios.find((x) => x.id === p0);
    return { rows: sv ? [{ categoria: sv.categoria }] : [] };
  }
  if (sql.startsWith('UPDATE servicios SET')) {
    const sv = servicios.find((x) => x.id === parametros[parametros.length - 1]);
    for (const [, col, n] of sql.matchAll(/(\w+) = \$(\d+)/g)) if (col !== 'id') sv[col] = parametros[Number(n) - 1];
    return { rows: [{ ...sv }] };
  }
  if (sql.startsWith("UPDATE usuarios SET rol = 'PRESTADOR'")) {
    const u = porId(p0);
    u.rol = 'PRESTADOR';
    return { rows: [sinHash(u)] };
  }
  if (sql.startsWith('SELECT usuario_id FROM perfiles_prestadores WHERE id')) {
    const x = perfiles.find((f) => f.id === p0);
    return { rows: x ? [{ usuario_id: x.usuario_id }] : [] };
  }
  if (sql.startsWith('INSERT INTO calificaciones')) {
    if (calificaciones.some((c) => c.contratante_id === p1 && c.perfil_prestador_id === p2)) {
      throw Object.assign(new Error('duplicado'), { code: '23505' });
    }
    calificaciones.push({ contratante_id: p1, perfil_prestador_id: p2 });
    return { rows: [{ id: p0, perfil_prestador_id: p2, puntuacion: p3, comentario: p4, fecha_creacion: new Date() }] };
  }
  // ---------------- solicitudes ----------------
  const perfilPorId = (id) => perfiles.find((x) => x.id === id);
  if (sql.startsWith('SELECT s.id, s.titulo, s.disponible')) {
    const s = servicios.find((x) => x.id === p0);
    const perfil = s && perfilPorId(s.prestador_id);
    const dueno = perfil && porId(perfil.usuario_id);
    return {
      rows: s && dueno
        ? [{ id: s.id, titulo: s.titulo, disponible: s.disponible, prestador_id: s.prestador_id, usuario_id: perfil.usuario_id, perfil_disponible: perfil.disponible ?? true, prestador_nombre: dueno.nombre, prestador_foto: null }]
        : [],
    };
  }
  if (sql.startsWith('SELECT COUNT(*) AS n FROM solicitudes')) {
    return { rows: [{ n: String(solicitudes.filter((x) => x.contratante_id === p0 && x.estado === 'PENDIENTE').length) }] };
  }
  if (sql.startsWith('INSERT INTO solicitudes')) {
    if (solicitudes.some((x) => x.contratante_id === p3 && x.servicio_id === p1 && x.estado === 'PENDIENTE')) {
      throw Object.assign(new Error('duplicado'), { code: '23505' });
    }
    const fila = {
      id: p0, servicio_id: p1, perfil_prestador_id: p2, contratante_id: p3, mensaje: p4, estado: 'PENDIENTE', respuesta: null,
      visto_prestador: false, visto_contratante: true, whatsapp_compartido: false, fecha_creacion: new Date(), fecha_actualizacion: new Date(),
    };
    solicitudes.push(fila);
    return { rows: [{ ...fila }] };
  }
  if (sql.startsWith('SELECT sol.id, sol.servicio_id')) {
    const enviadas = sql.includes('WHERE sol.contratante_id = $1');
    const mias = solicitudes.filter((x) => (enviadas ? x.contratante_id === p0 : x.perfil_prestador_id === p0));
    return {
      rows: mias
        .map((x) => {
          const delChat = mensajes.filter((m) => m.solicitud_id === x.id);
          const ultimo = delChat[delChat.length - 1];
          const otra = enviadas ? porId((perfilPorId(x.perfil_prestador_id) || {}).usuario_id) : porId(x.contratante_id);
          const s = servicios.find((y) => y.id === x.servicio_id);
          return {
            ...x, servicio_titulo: s ? s.titulo : null,
            mensajes_sin_leer: delChat.filter((m) => m.autor_id !== p1 && !m.leido).length,
            ultimo_mensaje_texto: ultimo ? ultimo.texto : null, ultimo_mensaje_fecha: ultimo ? ultimo.fecha_creacion : null,
            contraparte_nombre: otra ? otra.nombre : null, contraparte_foto: null, contraparte_telefono: otra ? otra.telefono : null,
          };
        })
        .reverse(),
    };
  }
  if (sql.startsWith('SELECT sol.id, sol.estado, sol.contratante_id')) {
    const x = solicitudes.find((y) => y.id === p0);
    return { rows: x ? [{ id: x.id, estado: x.estado, contratante_id: x.contratante_id, prestador_usuario_id: (perfilPorId(x.perfil_prestador_id) || {}).usuario_id }] : [] };
  }
  if (sql.startsWith('UPDATE solicitudes SET estado = $2')) {
    const x = solicitudes.find((y) => y.id === p0);
    x.estado = p1;
    if (p2 != null) x.respuesta = p2;
    x.visto_contratante = p3;
    x.visto_prestador = p4;
    x.fecha_actualizacion = new Date();
    return { rows: [{ ...x }] };
  }
  if (sql.startsWith('SELECT COUNT(*) FILTER')) {
    const n = (f) => String(solicitudes.filter(f).length);
    return {
      rows: [{
        recibidas_nuevas: n((x) => x.perfil_prestador_id === p1 && !x.visto_prestador),
        recibidas_pendientes: n((x) => x.perfil_prestador_id === p1 && x.estado === 'PENDIENTE'),
        enviadas_novedades: n((x) => x.contratante_id === p0 && !x.visto_contratante),
      }],
    };
  }
  if (sql.startsWith('UPDATE solicitudes SET visto_contratante = true')) {
    const afectadas = solicitudes.filter((x) => x.contratante_id === p0 && !x.visto_contratante);
    afectadas.forEach((x) => { x.visto_contratante = true; });
    return { rows: [], rowCount: afectadas.length };
  }
  if (sql.startsWith('UPDATE solicitudes SET visto_prestador = true')) {
    const mios = perfiles.filter((x) => x.usuario_id === p0).map((x) => x.id);
    const afectadas = solicitudes.filter((x) => mios.includes(x.perfil_prestador_id) && !x.visto_prestador);
    afectadas.forEach((x) => { x.visto_prestador = true; });
    return { rows: [], rowCount: afectadas.length };
  }
  if (sql.startsWith('SELECT COUNT(*)::int AS n FROM servicios WHERE prestador_id')) {
    return { rows: [{ n: servicios.filter((x) => x.prestador_id === p0).length }] };
  }
  if (sql.startsWith('INSERT INTO servicios')) {
    const fila = { id: p0, prestador_id: p1, titulo: p2, descripcion: p3, categoria: p4, categoria_otro: p5, precio_referencial: p6, disponible: p7 };
    servicios.push(fila);
    return { rows: [{ ...fila }] };
  }
  // ---------------- chat ----------------
  if (sql.startsWith('SELECT sol.id, sol.estado, sol.whatsapp_compartido')) {
    const x = solicitudes.find((y) => y.id === p0);
    const dueno = x && porId((perfilPorId(x.perfil_prestador_id) || {}).usuario_id);
    return {
      rows: x
        ? [{ id: x.id, estado: x.estado, whatsapp_compartido: x.whatsapp_compartido, contratante_id: x.contratante_id, prestador_usuario_id: dueno && dueno.id, prestador_telefono: dueno && dueno.telefono }]
        : [],
    };
  }
  if (sql.startsWith('SELECT id, autor_id, texto, tipo, fecha_creacion FROM mensajes')) {
    let filas = mensajes.filter((m) => m.solicitud_id === p0);
    if (sql.includes("tipo = 'WHATSAPP'")) return { rows: filas.filter((m) => m.tipo === 'WHATSAPP').slice(0, 1).map((m) => ({ ...m })) };
    if (p1) filas = filas.filter((m) => m.fecha_creacion > new Date(p1));
    return { rows: filas.map((m) => ({ ...m })).reverse() };
  }
  if (sql.startsWith('UPDATE mensajes SET leido = true')) {
    mensajes.filter((m) => m.solicitud_id === p0 && m.autor_id !== p1).forEach((m) => { m.leido = true; });
    return { rows: [] };
  }
  if (sql.startsWith('INSERT INTO mensajes')) {
    const fila = { id: `00000000-0000-4000-b000-${String(++contador).padStart(12, '0')}`, solicitud_id: p0, autor_id: p1, texto: p2, tipo: sql.includes("'WHATSAPP'") ? 'WHATSAPP' : 'TEXTO', leido: false, fecha_creacion: new Date(Date.now() + mensajes.length) };
    mensajes.push(fila);
    return { rows: [{ ...fila }] };
  }
  if (sql.startsWith('UPDATE solicitudes SET whatsapp_compartido = true')) {
    solicitudes.find((y) => y.id === p0).whatsapp_compartido = true;
    return { rows: [] };
  }
  if (sql.startsWith('SELECT COUNT(*)::int AS n FROM mensajes')) {
    const mias = solicitudes.filter((x) => x.contratante_id === p0 || x.perfil_prestador_id === p1).map((x) => x.id);
    return { rows: [{ n: mensajes.filter((m) => mias.includes(m.solicitud_id) && m.autor_id !== p0 && !m.leido).length }] };
  }
  // ---------------- fotos y moderacion ----------------
  if (sql.startsWith('SELECT pp.usuario_id FROM servicios s JOIN perfiles_prestadores pp')) {
    const sv = servicios.find((x) => x.id === p0);
    const perfil = sv && perfilPorId(sv.prestador_id);
    return { rows: perfil ? [{ usuario_id: perfil.usuario_id }] : [] };
  }
  if (sql.startsWith('SELECT COUNT(*)::int AS n FROM fotos_portafolio')) {
    return { rows: [{ n: fotos.filter((f) => f.servicio_id === p0).length }] };
  }
  if (sql.startsWith('SELECT COUNT(*)::int AS n, COALESCE(MAX(orden)')) {
    const mias = fotos.filter((f) => f.servicio_id === p0);
    return { rows: [{ n: mias.length, maximo: mias.reduce((m, f) => Math.max(m, f.orden), -1) }] };
  }
  if (sql.startsWith('INSERT INTO fotos_portafolio')) {
    fotos.push({ id: p0, servicio_id: p1, referencia_imagen: p2, descripcion: p3, orden: p4 });
    return { rows: [] };
  }
  if (sql.startsWith('INSERT INTO moderacion_eventos')) {
    eventosModeracion.push({ usuario_id: p0, motivo: p1, origen: p2 });
    return { rows: [] };
  }
  if (sql.startsWith('SELECT foto_perfil FROM usuarios WHERE id')) {
    const u = porId(p0);
    return { rows: u ? [{ foto_perfil: u.foto_perfil }] : [] };
  }
  if (sql.startsWith('UPDATE usuarios SET foto_perfil = $1 WHERE id = $2')) {
    const u = porId(p1);
    if (u) u.foto_perfil = p0;
    return { rows: u ? [sinHash(u)] : [] };
  }
  // ---------------- administracion ----------------
  if (sql.startsWith('UPDATE usuarios SET ultimo_acceso = NOW() WHERE id = $1')) {
    const u = porId(p0);
    if (u) u.ultimo_acceso = new Date();
    return { rows: [], rowCount: u ? 1 : 0 };
  }
  if (sql.startsWith("UPDATE usuarios SET rol = 'ADMIN' WHERE lower(email) = ANY($1)")) {
    let n = 0;
    for (const [correo, u] of usuarios) if (p0.includes(correo.toLowerCase()) && u.rol !== 'ADMIN') { u.rol = 'ADMIN'; n++; }
    return { rows: [], rowCount: n };
  }
  if (sql.startsWith('SELECT COUNT(*)::int AS total, COUNT(*) FILTER (WHERE rol')) {
    const todos = [...usuarios.values()];
    const cuenta = (rol) => todos.filter((u) => u.rol === rol).length;
    return { rows: [{ total: todos.length, prestador: cuenta('PRESTADOR'), contratante: cuenta('CONTRATANTE'), admin: cuenta('ADMIN'), nuevos_hoy: 1, nuevos_7d: 2, nuevos_30d: 3, activos_24h: 4, activos_7d: 5 }] };
  }
  if (sql.startsWith("SELECT to_char(fecha_registro AT TIME ZONE 'America/Guayaquil'")) {
    const hoy = new Date(Date.now() - 5 * 3600 * 1000).toISOString().slice(0, 10);
    return { rows: [{ fecha: hoy, cantidad: 7 }, { fecha: '2001-01-01', cantidad: 99 }] };
  }
  if (sql.startsWith('SELECT (SELECT COUNT(*)::int FROM servicios) AS servicios_publicados')) {
    return { rows: [{ servicios_publicados: servicios.length, fotos: fotos.length, solicitudes_7d: solicitudes.length, fotos_bloqueadas_30d: eventosModeracion.length }] };
  }
  if (sql.startsWith('SELECT pg_database_size(current_database())')) {
    return { rows: [{ bytes: 100 * 1024 * 1024 }] };
  }
  if (sql.startsWith('SELECT nombre, rol, fecha_registro, ultimo_acceso FROM usuarios')) {
    const filas = [...usuarios.values()].map((u, i) => ({ nombre: u.nombre, rol: u.rol, fecha_registro: new Date(Date.UTC(2026, 0, 1 + i)), ultimo_acceso: u.ultimo_acceso || null, email: u.email, telefono: u.telefono }));
    filas.sort((a, b) => b.fecha_registro - a.fecha_registro);
    return { rows: filas.slice(0, p0).map(({ nombre, rol, fecha_registro, ultimo_acceso }) => ({ nombre, rol, fecha_registro, ultimo_acceso })) };
  }
  // ---------------- recuperar contrasena ----------------
  if (sql.startsWith('SELECT id, nombre FROM usuarios WHERE lower(email)')) {
    const u = usuarios.get(p0);
    return { rows: u && u.activo ? [{ id: u.id, nombre: u.nombre }] : [] };
  }
  if (sql.startsWith('UPDATE codigos_recuperacion SET usado = true WHERE usuario_id')) {
    codigos.filter((c) => c.usuario_id === p0 && !c.usado).forEach((c) => { c.usado = true; });
    return { rows: [] };
  }
  if (sql.startsWith('INSERT INTO codigos_recuperacion')) {
    codigos.push({ id: String(++contador), usuario_id: p0, codigo_hash: p1, expira: p2, intentos: 0, usado: false, fecha_creacion: new Date() });
    return { rows: [] };
  }
  if (sql.startsWith('SELECT c.id, c.codigo_hash')) {
    const u = usuarios.get(p0);
    const c = u && u.activo ? codigos.filter((x) => x.usuario_id === u.id && !x.usado && x.expira > new Date()).pop() : null;
    return { rows: c ? [{ ...c }] : [] };
  }
  if (sql.startsWith('UPDATE codigos_recuperacion SET intentos = intentos + 1')) {
    const c = codigos.find((x) => x.id === p0);
    c.intentos += 1;
    c.usado = c.intentos >= p1;
    return { rows: [] };
  }
  if (sql.startsWith('UPDATE usuarios SET password_hash = $2')) {
    porId(p0).password_hash = p1;
    return { rows: [] };
  }
  throw new Error('SQL no previsto en las pruebas: ' + sql.slice(0, 70));
}

const falsa = { query: consulta, connect: async () => ({ query: consulta, release() {} }), on() {}, end: async () => {} };
require.cache[require.resolve('../db')] = { id: 'db', filename: require.resolve('../db'), loaded: true, exports: falsa };

const app = require('../app');

async function encender() {
  const servidor = app.listen(0);
  await new Promise((listo) => servidor.once('listening', listo));
  return { servidor, url: `http://127.0.0.1:${servidor.address().port}` };
}

const { firmarToken } = require('../middleware/auth');
const tokenDe = (usuario) => firmarToken(usuario);

module.exports = { servicios, mensajes, codigos, fotos, eventosModeracion, usuarios, encender, agregarUsuario, crearPerfilDe, crearServicioDe, tokenDe };
