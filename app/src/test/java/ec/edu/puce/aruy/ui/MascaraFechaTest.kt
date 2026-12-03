package ec.edu.puce.aruy.ui

import androidx.compose.ui.text.AnnotatedString
import ec.edu.puce.aruy.ui.components.MascaraFecha
import org.junit.Assert.assertEquals
import org.junit.Test

class MascaraFechaTest {

    private val mascara = MascaraFecha()

    private fun transformar(digitos: String) = mascara.filter(AnnotatedString(digitos))

    @Test
    fun poneLasBarrasSoloCuandoHaceFalta() {
        assertEquals("", transformar("").text.text)
        assertEquals("25", transformar("25").text.text)
        assertEquals("25/0", transformar("250").text.text)
        assertEquals("25/03", transformar("2503").text.text)
        assertEquals("25/03/2", transformar("25032").text.text)
        assertEquals("25/03/2000", transformar("25032000").text.text)
    }

    @Test
    fun ignoraLosDigitosQueSobran() {
        assertEquals("25/03/2000", transformar("250320001234").text.text)
    }

    @Test
    fun originalATransformado_enLosExtremos() {
        val completo = transformar("25032000").offsetMapping
        assertEquals(0, completo.originalToTransformed(0))
        assertEquals(2, completo.originalToTransformed(2))
        assertEquals(4, completo.originalToTransformed(3))
        assertEquals(5, completo.originalToTransformed(4))
        assertEquals(7, completo.originalToTransformed(5))
        assertEquals(10, completo.originalToTransformed(8))
        assertEquals(10, completo.originalToTransformed(99))

        val vacio = transformar("").offsetMapping
        assertEquals(0, vacio.originalToTransformed(0))
        assertEquals(0, vacio.originalToTransformed(5))
    }

    @Test
    fun transformadoAOriginal_enLosExtremos() {
        val completo = transformar("25032000").offsetMapping
        assertEquals(0, completo.transformedToOriginal(0))
        assertEquals(2, completo.transformedToOriginal(2))
        assertEquals(2, completo.transformedToOriginal(3))
        assertEquals(4, completo.transformedToOriginal(5))
        assertEquals(4, completo.transformedToOriginal(6))
        assertEquals(8, completo.transformedToOriginal(10))
        assertEquals(8, completo.transformedToOriginal(99))

        val corto = transformar("250").offsetMapping
        assertEquals(3, corto.transformedToOriginal(4))
        assertEquals(0, corto.transformedToOriginal(-3))
    }
}
