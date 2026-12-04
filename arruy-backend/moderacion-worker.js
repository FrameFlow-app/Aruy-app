// Proceso hijo del filtro de fotos para adultos (lo lanza moderacion.js con child_process.fork).
// Carga nsfwjs (MobileNetV2) una sola vez y clasifica imagenes que llegan ya preprocesadas desde el proceso principal:
// RGB crudo de 224 x 224 (3 * 224 * 224 bytes). Asi este proceso no necesita 'sharp'.
// Protocolo por IPC:  entrada { id, imagen }  ->  salida { id, puntajes } o { id, error }.
//                     { id, accion: 'memoria' } -> { id, memoria, backend } (solo para medir).
//                     Al terminar de cargar el modelo envia { listo: true, backend }.
// Backend de TensorFlow: WASM (usa mucha menos memoria que CPU puro); si no carga, cae a CPU y lo anota en el log.
const path = require('path');

const LADO = 224;
let tf = null;
let backend = null;
let promesaModelo = null;

async function elegirBackend() {
  try {
    const wasm = require('@tensorflow/tfjs-backend-wasm');
    // Los .wasm vienen dentro del paquete: no se descarga nada
    wasm.setWasmPaths(path.join(path.dirname(require.resolve('@tensorflow/tfjs-backend-wasm')), path.sep));
    await tf.setBackend('wasm');
    await tf.ready();
    if (tf.getBackend() === 'wasm') return 'wasm';
    throw new Error('el backend wasm no quedo activo');
  } catch (e) {
    console.warn('Moderacion: WASM no cargo, se usa el backend CPU:', e && e.message);
    await tf.setBackend('cpu');
    await tf.ready();
    return 'cpu';
  }
}

function cargarModelo() {
  if (!promesaModelo) {
    promesaModelo = (async () => {
      tf = require('@tensorflow/tfjs');
      backend = process.env.NSFW_BACKEND === 'cpu' ? null : await elegirBackend();
      if (!backend) {
        await tf.setBackend('cpu');
        await tf.ready();
        backend = 'cpu';
      }
      const nsfwjs = require('nsfwjs');
      return nsfwjs.load('MobileNetV2'); // definicion empaquetada: no descarga nada
    })();
  }
  return promesaModelo;
}

async function clasificar(imagen) {
  const modelo = await cargarModelo();
  const datos = Buffer.from(imagen);
  if (datos.length !== LADO * LADO * 3) throw new Error('imagen con tamano inesperado');
  const tensor = tf.tensor3d(new Uint8Array(datos), [LADO, LADO, 3], 'int32');
  try {
    const predicciones = await modelo.classify(tensor);
    const puntajes = {};
    for (const p of predicciones) puntajes[p.className] = p.probability;
    return puntajes;
  } finally {
    tensor.dispose();
  }
}

process.on('message', async (m) => {
  if (!m || typeof m !== 'object') return;
  try {
    if (m.accion === 'memoria') {
      process.send({ id: m.id, memoria: process.memoryUsage(), backend, pid: process.pid });
      return;
    }
    process.send({ id: m.id, puntajes: await clasificar(m.imagen) });
  } catch (e) {
    process.send({ id: m.id, error: String((e && e.message) || e) });
  }
});

// Si el proceso principal se va, este hijo no debe quedar huerfano
process.on('disconnect', () => process.exit(0));

cargarModelo()
  .then(() => process.send({ listo: true, backend }))
  .catch((e) => {
    console.error('Moderacion: el modelo no cargo:', e && e.message);
    process.exit(1);
  });
