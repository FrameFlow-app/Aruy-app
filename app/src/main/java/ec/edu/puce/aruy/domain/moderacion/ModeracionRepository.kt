package ec.edu.puce.aruy.domain.moderacion

/** Avisa al servidor que una foto se bloqueó en el teléfono. Nunca envía la foto ni los puntajes. */
interface ModeracionRepository {
    suspend fun avisarBloqueo(origen: OrigenFoto)
}
