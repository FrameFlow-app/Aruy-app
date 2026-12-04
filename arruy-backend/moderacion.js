// Filtro de fotos para adultos. Usa nsfwjs (modelo MobileNetV2 que viene dentro del paquete, sin descargas) en un
// proceso hijo (moderacion-worker.js, TensorFlow con backend WASM) que se lanza con la primera foto y se apaga solo
// tras un rato sin fotos, para que la memoria del modelo no se quede ocupada en el servidor principal.
// Si el hijo no carga, muere o tarda demasiado, la foto SE ACEPTA (fail-open) y se anota en el log: el filtro es una
// ayuda, no debe tumbar la subida de fotos. Estado visible con moderacionActiva() y estadoModeracion().
const path = require('path');
const { registrarError } = require('./registro');
const { crearLimitador } = require('./imagen');

// El modelo gasta memoria y CPU: una foto a la vez (hasta 6 esperando; si hay mas, 503 "intenta de nuevo")
const conCupo = crearLimitador(1, 6);

const LADO = 224;
const numero = (v, porDefecto) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 && n <= 1 ? n : porDefecto;
};
const umbralPorn = () => numero(process.env.NSFW_UMBRAL_PORN, 0.6);
const umbralSexy = () => numero(process.env.NSFW_UMBRAL_SEXY, 0.85);

const entero = (v, porDefecto) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 ? n : porDefecto;
};
const inactividadMs = () => entero(process.env.NSFW_INACTIVIDAD_MS, 120000);
const timeoutMs = () => entero(process.env.NSFW_TIMEOUT_MS, 30000); // incluye la carga del modelo en frio
// Tope del heap del hijo: cargar el modelo (tfjs-layers) llega a ~390 MB de heap por un instante, con 256 se cae
const memoriaHijoMb = () => entero(process.env.NSFW_HIJO_MB, 512);

let activa = true; // pasa a false si el hijo falla; vuelve a true cuando una foto se clasifica bien
let clasificadorInyectado = null;

// --- Proceso hijo -----------------------------------------------------------------------------------------------
function fabricaReal() {
  const { fork } = require('child_process');
  return fork(path.join(__dirname, 'moderacion-worker.js'), [], {
    execArgv: [`--max-old-space-size=${memoriaHijoMb()}`],
    serialization: 'advanced',
    stdio: ['ignore', 'inherit', 'inherit', 'ipc'],
  });
}

let fabrica = fabricaReal;
let hijo = null;
let estadoHijo = 'dormido'; // 'dormido' (sin proceso) | 'cargando' | 'activo'
let temporizadorInactividad = null;
let siguienteId = 0;
const pendientes = new Map(); // id -> { resolve, reject, temporizador }

function rechazarPendientes(error) {
  for (const [id, p] of pendientes) {
    clearTimeout(p.temporizador);
    pendientes.delete(id);
    p.reject(error);
  }
}

// Apaga el hijo a proposito (inactividad, timeout, cierre del servidor)
function matarHijo(motivo) {
  clearTimeout(temporizadorInactividad);
  temporizadorInactividad = null;
  const h = hijo;
  hijo = null;
  estadoHijo = 'dormido';
  if (h) {
    try { h.kill(); } catch { /* ya estaba muerto */ }
  }
  rechazarPendientes(new Error(motivo));
}

function lanzarHijo() {
  const h = fabrica();
  hijo = h;
  estadoHijo = 'cargando';
  h.on('message', (m) => {
    if (hijo !== h || !m) return;
    if (m.listo) { estadoHijo = 'activo'; return; }
    const p = pendientes.get(m.id);
    if (!p) return;
    clearTimeout(p.temporizador);
    pendientes.delete(m.id);
    if (m.error) p.reject(new Error(m.error));
    else p.resolve(m);
  });
  const caido = (motivo) => {
    if (hijo !== h) return; // lo apagamos nosotros a proposito
    hijo = null;
    estadoHijo = 'dormido';
    clearTimeout(temporizadorInactividad);
    rechazarPendientes(new Error(motivo));
  };
  h.on('exit', (codigo, senal) => caido(`el proceso del filtro termino (codigo ${codigo}, senal ${senal})`));
  h.on('error', (e) => caido(`el proceso del filtro fallo: ${e && e.message}`));
  return h;
}

// Programa el apagado del hijo cuando no queda ninguna foto en curso
function programarApagado() {
  clearTimeout(temporizadorInactividad);
  temporizadorInactividad = setTimeout(() => {
    if (pendientes.size === 0 && hijo) matarHijo('apagado por inactividad');
  }, inactividadMs());
  if (temporizadorInactividad.unref) temporizadorInactividad.unref();
}

// Envia un mensaje al hijo (lo lanza si hace falta) y espera su respuesta, con tiempo maximo.
function pedirAlHijo(mensaje) {
  return new Promise((resolve, reject) => {
    clearTimeout(temporizadorInactividad);
    let h;
    try {
      h = hijo || lanzarHijo();
    } catch (e) {
      reject(e);
      return;
    }
    const id = ++siguienteId;
    const temporizador = setTimeout(() => {
      pendientes.delete(id);
      // Un hijo que no responde se descarta: la siguiente foto lanza uno nuevo
      if (hijo === h) matarHijo('tiempo agotado');
      reject(new Error(`el filtro no respondio en ${timeoutMs()} ms`));
    }, timeoutMs());
    pendientes.set(id, { resolve, reject, temporizador });
    try {
      h.send({ id, ...mensaje });
    } catch (e) {
      clearTimeout(temporizador);
      pendientes.delete(id);
      reject(e);
    }
  }).finally(() => {
    if (hijo && pendientes.size === 0) programarApagado();
  });
}

// Clasificador real: buffer de imagen -> { Porn, Hentai, Sexy, Neutral, Drawing }
// El preprocesado (sharp, 224x224 RGB crudo) se hace aqui para que el hijo no necesite sharp.
async function clasificarReal(buffer) {
  const sharp = require('sharp');
  const { data } = await sharp(buffer, { limitInputPixels: 25_000_000 })
    .rotate()
    .removeAlpha()
    .resize(LADO, LADO, { fit: 'fill' })
    .raw()
    .toBuffer({ resolveWithObject: true });
  const r = await pedirAlHijo({ imagen: data });
  estadoHijo = 'activo';
  return r.puntajes;
}

/**
 * Revisa una imagen. Devuelve { apta, motivo, puntajes }.
 * motivo: 'ok' | 'porn' | 'sexy' | 'moderacion_inactiva'
 */
const revisarImagen = (buffer) => conCupo(() => revisar(buffer));

async function revisar(buffer) {
  try {
    const puntajes = await (clasificadorInyectado || clasificarReal)(buffer);
    activa = true; // si el hijo se habia caido y esta vez respondio, el filtro vuelve a estar activo
    const porn = (puntajes.Porn || 0) + (puntajes.Hentai || 0);
    const sexy = puntajes.Sexy || 0;
    if (porn >= umbralPorn()) return { apta: false, motivo: 'porn', puntajes };
    if (sexy >= umbralSexy()) return { apta: false, motivo: 'sexy', puntajes };
    return { apta: true, motivo: 'ok', puntajes };
  } catch (e) {
    activa = false;
    console.warn('Moderacion de fotos inactiva (se acepta la foto):', e && e.message);
    registrarError(e instanceof Error ? e : new Error(String(e)));
    return { apta: true, motivo: 'moderacion_inactiva', puntajes: null };
  }
}

const MENSAJE_BLOQUEO = 'La foto no se puede publicar en Aruy: parece contenido para adultos.';

// Para las rutas de subida: revisa la imagen y, si no es apta, anota el evento y devuelve true.
// Quien llama responde 422 con MENSAJE_BLOQUEO. Un fallo al anotar el evento no impide el bloqueo.
async function fotoBloqueada(db, buffer, usuarioId) {
  const r = await revisarImagen(buffer);
  if (r.apta) return false;
  try {
    await db.query('INSERT INTO moderacion_eventos (usuario_id, motivo) VALUES ($1, $2)', [usuarioId, r.motivo]);
  } catch (e) {
    registrarError(e);
  }
  return true;
}

const moderacionActiva = () => activa;

// 'dormido' (sin proceso, se lanza con la proxima foto) | 'cargando' | 'activo' | 'inactivo' (fallo: se aceptan fotos sin revisar)
function estadoModeracion() {
  if (!activa) return 'inactivo';
  if (clasificadorInyectado) return 'activo';
  return estadoHijo;
}

// Apaga el proceso hijo (cierre del servidor y pruebas)
const apagarModeracion = () => matarHijo('apagado del servidor');

// Solo para pruebas: inyecta un clasificador falso (buffer -> puntajes) o null para volver al real.
function usarClasificador(fn) {
  clasificadorInyectado = fn;
  activa = true;
}

// Solo para pruebas: cambia la fabrica de procesos hijo (por una falsa) o null para volver a la real.
function usarFabricaProceso(fn) {
  matarHijo('cambio de fabrica');
  fabrica = fn || fabricaReal;
  activa = true;
}

module.exports = {
  fotoBloqueada, MENSAJE_BLOQUEO, revisarImagen, moderacionActiva, estadoModeracion, apagarModeracion,
  usarClasificador, usarFabricaProceso, pedirAlHijo,
};
