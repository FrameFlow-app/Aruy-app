package ec.edu.puce.aruy

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ec.edu.puce.aruy.domain.moderacion.PoliticaContenidoAdulto
import ec.edu.puce.aruy.util.ClasificadorNsfwTflite
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Carga el modelo real (assets/nsfw_mobilenet_v2.tflite) y lo prueba con imágenes que no son para adultos. */
@RunWith(AndroidJUnit4::class)
class ClasificadorNsfwInstrumentedTest {

    private val clasificador = ClasificadorNsfwTflite(InstrumentationRegistry.getInstrumentation().targetContext)

    private fun degradado(): Bitmap {
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        for (x in 0 until bitmap.width) {
            val v = x * 255 / (bitmap.width - 1)
            for (y in 0 until bitmap.height) bitmap.setPixel(x, y, Color.rgb(v, 255 - v, 128))
        }
        return bitmap
    }

    @Test
    fun un_degradado_no_es_adulto_y_los_puntajes_suman_uno() = runBlocking {
        val p = clasificador.clasificar(degradado())

        assertNotNull("El modelo no se pudo cargar o ejecutar", p)
        p!!
        assertFalse(PoliticaContenidoAdulto.esAdulto(p))
        assertEquals(1f, p.drawing + p.hentai + p.neutral + p.porn + p.sexy, 0.01f)
    }

    @Test
    fun un_color_solido_no_es_adulto_y_se_puede_clasificar_varias_veces() = runBlocking {
        val gris = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }

        repeat(3) {
            val p = clasificador.clasificar(gris)
            assertNotNull(p)
            assertFalse(PoliticaContenidoAdulto.esAdulto(p!!))
        }
    }
}
