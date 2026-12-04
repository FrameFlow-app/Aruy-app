package ec.edu.puce.aruy.domain.moderacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliticaContenidoAdultoTest {

    private fun puntajes(porn: Float = 0f, hentai: Float = 0f, sexy: Float = 0f) =
        PuntajesContenido(drawing = 0f, hentai = hentai, neutral = 1f - porn - hentai - sexy, porn = porn, sexy = sexy)

    @Test
    fun porn_mas_hentai_justo_en_el_umbral_se_bloquea() {
        assertTrue(PoliticaContenidoAdulto.esAdulto(puntajes(porn = 0.6f)))
        assertTrue(PoliticaContenidoAdulto.esAdulto(puntajes(porn = 0.3f, hentai = 0.3f)))
    }

    @Test
    fun porn_mas_hentai_justo_debajo_del_umbral_se_permite() {
        assertFalse(PoliticaContenidoAdulto.esAdulto(puntajes(porn = 0.59f)))
        assertFalse(PoliticaContenidoAdulto.esAdulto(puntajes(porn = 0.3f, hentai = 0.29f)))
    }

    @Test
    fun hentai_solo_tambien_cuenta() {
        assertTrue(PoliticaContenidoAdulto.esAdulto(puntajes(hentai = 0.7f)))
    }

    @Test
    fun sexy_justo_en_el_umbral_se_bloquea() {
        assertTrue(PoliticaContenidoAdulto.esAdulto(puntajes(sexy = 0.85f)))
        assertTrue(PoliticaContenidoAdulto.esAdulto(puntajes(sexy = 0.99f)))
    }

    @Test
    fun sexy_justo_debajo_del_umbral_se_permite() {
        assertFalse(PoliticaContenidoAdulto.esAdulto(puntajes(sexy = 0.84f)))
    }

    @Test
    fun una_foto_neutral_se_permite() {
        assertFalse(PoliticaContenidoAdulto.esAdulto(PuntajesContenido(0.05f, 0.01f, 0.9f, 0.01f, 0.03f)))
    }

    @Test
    fun los_puntajes_se_leen_en_el_orden_del_modelo() {
        val p = PuntajesContenido.desde(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f, 0.5f))
        assertEquals(0.1f, p.drawing, 0f)
        assertEquals(0.2f, p.hentai, 0f)
        assertEquals(0.3f, p.neutral, 0f)
        assertEquals(0.4f, p.porn, 0f)
        assertEquals(0.5f, p.sexy, 0f)
    }
}
