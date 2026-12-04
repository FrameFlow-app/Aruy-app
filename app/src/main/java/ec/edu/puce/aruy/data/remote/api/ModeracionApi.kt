package ec.edu.puce.aruy.data.remote.api

import ec.edu.puce.aruy.data.remote.dto.EventoModeracionDto
import retrofit2.http.Body
import retrofit2.http.POST

/** Aviso al panel del administrador de que el teléfono bloqueó una foto. El servidor responde 204. */
interface ModeracionApi {

    @POST("moderacion/eventos")
    suspend fun registrarEvento(@Body evento: EventoModeracionDto)
}
