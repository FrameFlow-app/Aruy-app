package ec.edu.puce.aruy.domain.moderacion

/**
 * Deja una imagen como la espera el modelo, igual que nsfwjs: RGB entre 0 y 1 (valor / 255) y reducida a
 * 224 x 224 con interpolación bilinear con las esquinas alineadas (`alignCorners = true`).
 */
object PreprocesadoNsfw {
    const val LADO = 224
    private val CANALES = intArrayOf(16, 8, 0) // desplazamientos de R, G y B dentro del ARGB

    /** [pixeles] son enteros ARGB de [ancho] x [alto]. Devuelve LADO x LADO x 3 floats (filas, columnas, RGB). */
    fun aFloats(pixeles: IntArray, ancho: Int, alto: Int): FloatArray {
        require(ancho > 0 && alto > 0 && pixeles.size >= ancho * alto) { "Imagen vacía" }
        val salida = FloatArray(LADO * LADO * 3)
        val pasoY = if (alto > 1) (alto - 1).toFloat() / (LADO - 1) else 0f
        val pasoX = if (ancho > 1) (ancho - 1).toFloat() / (LADO - 1) else 0f
        var k = 0
        for (y in 0 until LADO) {
            val sy = y * pasoY
            val y0 = sy.toInt()
            val y1 = minOf(y0 + 1, alto - 1)
            val fy = sy - y0
            for (x in 0 until LADO) {
                val sx = x * pasoX
                val x0 = sx.toInt()
                val x1 = minOf(x0 + 1, ancho - 1)
                val fx = sx - x0
                for (desplazamiento in CANALES) {
                    val a = canal(pixeles[y0 * ancho + x0], desplazamiento)
                    val b = canal(pixeles[y0 * ancho + x1], desplazamiento)
                    val c = canal(pixeles[y1 * ancho + x0], desplazamiento)
                    val d = canal(pixeles[y1 * ancho + x1], desplazamiento)
                    val arriba = a + (b - a) * fx
                    val abajo = c + (d - c) * fx
                    salida[k++] = (arriba + (abajo - arriba) * fy) / 255f
                }
            }
        }
        return salida
    }

    private fun canal(argb: Int, desplazamiento: Int): Float = ((argb shr desplazamiento) and 0xFF).toFloat()
}
