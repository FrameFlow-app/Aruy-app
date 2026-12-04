package ec.edu.puce.aruy.data.repository

import ec.edu.puce.aruy.data.remote.api.ModeracionApi
import ec.edu.puce.aruy.data.remote.dto.EventoModeracionDto
import ec.edu.puce.aruy.domain.moderacion.ModeracionRepository
import ec.edu.puce.aruy.domain.moderacion.OrigenFoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ModeracionRepositoryImpl(private val api: ModeracionApi) : ModeracionRepository {

    override suspend fun avisarBloqueo(origen: OrigenFoto) = withContext(Dispatchers.IO) {
        api.registrarEvento(EventoModeracionDto(origen.clave))
    }
}
