package ec.edu.puce.aruy.util

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import ec.edu.puce.aruy.domain.moderacion.ClasificadorContenido
import ec.edu.puce.aruy.domain.moderacion.PreprocesadoNsfw
import ec.edu.puce.aruy.domain.moderacion.PuntajesContenido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Filtro de fotos para adultos que corre en el teléfono: MobileNetV2 de nsfwjs (licencia MIT) convertido a
 * TFLite con pesos float16. Entrada 1x224x224x3 float32 (RGB entre 0 y 1); salida 1x5 con el orden
 * Drawing, Hentai, Neutral, Porn, Sexy. El modelo se carga la primera vez que se usa.
 */
class ClasificadorNsfwTflite(private val contexto: Context) : ClasificadorContenido<Bitmap> {

    private val candado = Mutex()
    private var interprete: Interpreter? = null

    override suspend fun clasificar(imagen: Bitmap): PuntajesContenido? = withContext(Dispatchers.Default) {
        try {
            candado.withLock {
                val modelo = interprete ?: crearInterprete().also { interprete = it }
                val pixeles = IntArray(imagen.width * imagen.height)
                imagen.getPixels(pixeles, 0, imagen.width, 0, 0, imagen.width, imagen.height)
                val valores = PreprocesadoNsfw.aFloats(pixeles, imagen.width, imagen.height)
                val entrada = ByteBuffer.allocateDirect(valores.size * 4).order(ByteOrder.nativeOrder())
                entrada.asFloatBuffer().put(valores)
                val salida = Array(1) { FloatArray(CLASES) }
                modelo.run(entrada, salida)
                PuntajesContenido.desde(salida[0])
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }
    }

    private fun crearInterprete(): Interpreter {
        val modelo: MappedByteBuffer = contexto.assets.openFd(ARCHIVO).use { descriptor ->
            java.io.FileInputStream(descriptor.fileDescriptor).use { flujo ->
                flujo.channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.declaredLength)
            }
        }
        return Interpreter(modelo, Interpreter.Options().setNumThreads(HILOS))
    }

    companion object {
        const val ARCHIVO = "nsfw_mobilenet_v2.tflite"
        private const val CLASES = 5
        private const val HILOS = 2
    }
}
