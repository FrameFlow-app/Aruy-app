package ec.edu.puce.aruy.domain.moderacion

/**
 * Mide qué tan para adultos es una imagen. [I] es la imagen tal como la entrega la capa de plataforma
 * (en la app, un `Bitmap`), para que el dominio no dependa de Android.
 */
interface ClasificadorContenido<in I> {
    /** Devuelve null si el modelo no pudo analizar la imagen. */
    suspend fun clasificar(imagen: I): PuntajesContenido?
}
