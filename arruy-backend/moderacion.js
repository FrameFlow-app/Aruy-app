// Filtro de fotos para adultos. Usa nsfwjs (modelo MobileNetV2 que viene dentro del paquete, sin descargas) sobre
// @tensorflow/tfjs en JavaScript puro (backend CPU). El modelo se carga una sola vez, la primera vez que se necesita.
// Si el modelo no carga o algo falla, la foto SE ACEPTA (fail-open) y se anota en el log: el filtro es una ayuda,
// no debe tumbar la subida de fotos. Estado visible con moderacionActiva().
const { registrarError } = require('./registro');
const { crearLimitador } = require('./imagen');

// El modelo gasta bastante memoria: una foto a la vez (hasta 6 esperando; si hay mas, 503 "intenta de nuevo")
const conCupo = crearLimitador(1, 6);

const LADO = 224;
const numero = (v, porDefecto) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 && n <= 1 ? n : porDefecto;
};
const umbralPorn = () => numero(process.env.NSFW_UMBRAL_PORN, 0.6);
const umbralSexy = () => numero(process.env.NSFW_UMBRAL_SEXY, 0.85);

let tf = null;
let promesaModelo = null;
let activa = true; // pasa a false si el modelo no carga o falla
let clasificadorInyectado = null;

// Carga perezosa con promesa cacheada. Si falla, se recuerda el fallo (no se reintenta en cada foto).
function cargarModelo() {
  if (!promesaModelo) {
    promesaModelo = (async () => {
      tf = require('@tensorflow/tfjs');
      await tf.setBackend('cpu');
      await tf.ready();
      const nsfwjs = require('nsfwjs');
      const modelo = await nsfwjs.load('MobileNetV2'); // definicion empaquetada: no descarga nada
      return modelo;
    })();
  }
  return promesaModelo;
}

// Clasificador real: buffer de imagen -> { Porn, Hentai, Sexy, Neutral, Drawing }
async function clasificarReal(buffer) {
  const modelo = await cargarModelo();
  const sharp = require('sharp');
  const { data, info } = await sharp(buffer, { limitInputPixels: 25_000_000 })
    .rotate()
    .removeAlpha()
    .resize(LADO, LADO, { fit: 'fill' })
    .raw()
    .toBuffer({ resolveWithObject: true });
  const tensor = tf.tensor3d(new Uint8Array(data), [info.height, info.width, 3], 'int32');
  try {
    const predicciones = await modelo.classify(tensor);
    const puntajes = {};
    for (const p of predicciones) puntajes[p.className] = p.probability;
    return puntajes;
  } finally {
    tensor.dispose();
  }
}

/**
 * Revisa una imagen. Devuelve { apta, motivo, puntajes }.
 * motivo: 'ok' | 'porn' | 'sexy' | 'moderacion_inactiva'
 */
const revisarImagen = (buffer) => conCupo(() => revisar(buffer));

async function revisar(buffer) {
  try {
    const puntajes = await (clasificadorInyectado || clasificarReal)(buffer);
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

// Solo para pruebas: inyecta un clasificador falso (buffer -> puntajes) o null para volver al real.
function usarClasificador(fn) {
  clasificadorInyectado = fn;
  activa = true;
}

module.exports = { fotoBloqueada, MENSAJE_BLOQUEO, revisarImagen, moderacionActiva, usarClasificador };
