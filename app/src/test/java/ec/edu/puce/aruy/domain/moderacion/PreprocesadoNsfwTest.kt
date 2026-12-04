package ec.edu.puce.aruy.domain.moderacion

import org.junit.Assert.assertEquals
import org.junit.Test

class PreprocesadoNsfwTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun un_color_solido_queda_igual_dividido_entre_255_en_orden_rgb() {
        val salida = PreprocesadoNsfw.aFloats(IntArray(30 * 20) { argb(255, 128, 0) }, 30, 20)

        assertEquals(224 * 224 * 3, salida.size)
        assertEquals(1f, salida[0], 1e-6f)
        assertEquals(128 / 255f, salida[1], 1e-6f)
        assertEquals(0f, salida[2], 1e-6f)
        assertEquals(128 / 255f, salida[salida.size - 2], 1e-6f)
    }

    @Test
    fun las_esquinas_se_conservan_y_el_centro_se_interpola() {
        // 2x2 en rojo: negro | blanco / blanco | negro (alignCorners: las esquinas son los píxeles de origen)
        val negro = argb(0, 0, 0)
        val blanco = argb(255, 255, 255)
        val salida = PreprocesadoNsfw.aFloats(intArrayOf(negro, blanco, blanco, negro), 2, 2)

        fun r(fila: Int, col: Int) = salida[(fila * 224 + col) * 3]
        assertEquals(0f, r(0, 0), 1e-6f)
        assertEquals(1f, r(0, 223), 1e-6f)
        assertEquals(1f, r(223, 0), 1e-6f)
        assertEquals(0f, r(223, 223), 1e-6f)
        assertEquals(0.5f, r(0, 111) * 0.5f + r(0, 112) * 0.5f, 0.01f)
    }

    @Test
    fun una_imagen_de_un_pixel_no_rompe() {
        val salida = PreprocesadoNsfw.aFloats(intArrayOf(argb(51, 102, 153)), 1, 1)
        assertEquals(0.2f, salida[0], 1e-6f)
        assertEquals(0.6f, salida[2], 1e-6f)
    }
}
