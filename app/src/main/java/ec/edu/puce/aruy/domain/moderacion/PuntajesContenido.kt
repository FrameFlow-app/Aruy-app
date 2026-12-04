package ec.edu.puce.aruy.domain.moderacion

/** Las cinco probabilidades que devuelve el modelo NSFW para una foto (suman 1). */
data class PuntajesContenido(
    val drawing: Float,
    val hentai: Float,
    val neutral: Float,
    val porn: Float,
    val sexy: Float
) {
    companion object {
        /** El modelo entrega los puntajes en este orden: Drawing, Hentai, Neutral, Porn, Sexy. */
        fun desde(salida: FloatArray) = PuntajesContenido(salida[0], salida[1], salida[2], salida[3], salida[4])
    }
}

/** Cuándo una foto se considera para adultos. Son los mismos umbrales que usaba el servidor. */
object PoliticaContenidoAdulto {
    /** Suma de "porn" y "hentai" a partir de la cual se bloquea. */
    const val UMBRAL_EXPLICITO = 0.6f

    /** Puntaje de "sexy" a partir del cual se bloquea. */
    const val UMBRAL_SEXY = 0.85f

    fun esAdulto(p: PuntajesContenido): Boolean =
        p.porn + p.hentai >= UMBRAL_EXPLICITO || p.sexy >= UMBRAL_SEXY
}
