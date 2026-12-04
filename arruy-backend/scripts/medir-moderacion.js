// Mide memoria y tiempos del filtro de fotos con el proceso hijo real.
// Uso: node scripts/medir-moderacion.js           (backend WASM)
//      NSFW_BACKEND=cpu node scripts/medir-moderacion.js   (backend CPU, para comparar)
process.env.NSFW_INACTIVIDAD_MS = process.env.NSFW_INACTIVIDAD_MS || '5000';
const sharp = require('sharp');
const moderacion = require('../moderacion');

const mb = (b) => (b / 1048576).toFixed(0);
const espera = (ms) => new Promise((r) => setTimeout(r, ms));
const vivo = (pid) => { try { process.kill(pid, 0); return true; } catch { return false; } };

async function imagen() {
  const w = 800, h = 600, d = Buffer.alloc(w * h * 3);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const i = (y * w + x) * 3;
    d[i] = (x / w) * 255; d[i + 1] = (y / h) * 255; d[i + 2] = 128;
  }
  return sharp(d, { raw: { width: w, height: h, channels: 3 } }).jpeg().toBuffer();
}

async function memHijo() {
  const r = await moderacion.pedirAlHijo({ accion: 'memoria' });
  return { rss: r.memoria.rss, pid: r.pid, backend: r.backend };
}

(async () => {
  const foto = await imagen();
  await sharp(foto).resize(10, 10).raw().toBuffer(); // calienta sharp para no medirlo como "modelo"
  global.gc && global.gc();
  await espera(500);
  console.log(`(a) reposo, sin hijo: principal ${mb(process.memoryUsage().rss)} MB, estado ${moderacion.estadoModeracion()}`);

  let t = Date.now();
  const r1 = await moderacion.revisarImagen(foto);
  const t1 = Date.now() - t;
  const h1 = await memHijo();
  console.log(`(b) primera foto en frio: ${t1} ms (motivo ${r1.motivo}); backend ${h1.backend}; principal ${mb(process.memoryUsage().rss)} MB, hijo ${mb(h1.rss)} MB; estado ${moderacion.estadoModeracion()}`);

  const tiempos = [];
  let maxP = 0, maxH = 0;
  for (let i = 0; i < 6; i++) {
    t = Date.now();
    const r = await moderacion.revisarImagen(foto);
    tiempos.push(Date.now() - t);
    const h = await memHijo();
    maxP = Math.max(maxP, process.memoryUsage().rss); maxH = Math.max(maxH, h.rss);
    if (r.motivo !== 'ok') console.log('   aviso: motivo', r.motivo);
  }
  console.log(`(c) 6 fotos seguidas: ${tiempos.join(', ')} ms; RSS maximo principal ${mb(maxP)} MB, hijo ${mb(maxH)} MB`);

  const pid = h1.pid;
  await espera(Number(process.env.NSFW_INACTIVIDAD_MS) + 2500);
  console.log(`(d) tras la inactividad: hijo vivo=${vivo(pid)}, estado ${moderacion.estadoModeracion()}, principal ${mb(process.memoryUsage().rss)} MB`);
  moderacion.apagarModeracion();
  process.exit(0);
})().catch((e) => { console.error('FALLO', e); process.exit(1); });
