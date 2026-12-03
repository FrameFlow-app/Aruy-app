package ec.edu.puce.aruy.data.repository

import ec.edu.puce.aruy.data.local.dao.ServicioCacheDao
import ec.edu.puce.aruy.data.mapper.toCache
import ec.edu.puce.aruy.data.mapper.toDomain
import ec.edu.puce.aruy.data.remote.api.CalificacionApi
import ec.edu.puce.aruy.data.remote.api.PerfilApi
import ec.edu.puce.aruy.data.remote.api.ServicioApi
import ec.edu.puce.aruy.data.remote.dto.CalificarRequest
import ec.edu.puce.aruy.domain.model.FotoPortafolio
import ec.edu.puce.aruy.domain.model.PrestadorPublico
import ec.edu.puce.aruy.domain.model.ResumenOpiniones
import ec.edu.puce.aruy.domain.model.Servicio
import ec.edu.puce.aruy.domain.model.ServicioConPrestador
import ec.edu.puce.aruy.domain.repository.CatalogoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Catálogo del contratante: junta los servicios con los datos públicos de sus prestadores.
 * Los datos del prestador vienen de `GET /perfiles`; si ese endpoint no existe se piden uno a uno
 * con `GET /perfiles/{id}`. Si también falla, el catálogo sigue funcionando y los servicios
 * salen sin nombre ni calificación.
 *
 * Offline-first: lo que baja de la red se guarda en Room ([cache]) y la pantalla lee de Room.
 * La red y la base se tocan siempre en [io] (Dispatchers.IO); el mapeo de la lista, en Dispatchers.Default.
 */
class CatalogoRepositoryImpl(
    private val servicioApi: ServicioApi,
    private val perfilApi: PerfilApi,
    private val calificacionApi: CalificacionApi,
    private val cache: ServicioCacheDao? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : CatalogoRepository {

    private val fotosEnMemoria = ConcurrentHashMap<String, List<FotoPortafolio>>()

    override fun observarCatalogo(): Flow<List<ServicioConPrestador>> =
        cache?.observarTodos()
            ?.map { filas -> filas.map { it.toDomain() } }
            ?.flowOn(Dispatchers.Default)
            ?: emptyFlow()

    override suspend fun cargarCatalogo(): List<ServicioConPrestador> = withContext(io) {
        val remoto = try {
            descargarCatalogo()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin internet o servidor dormido: si hay copia local, se usa; si no, se informa el error
            val guardado = cache?.leerTodos().orEmpty().map { it.toDomain() }
            if (guardado.isEmpty()) throw e
            return@withContext guardado
        }
        cache?.reemplazarTodo(remoto.map { it.toCache() })
        remoto
    }

    private suspend fun descargarCatalogo(): List<ServicioConPrestador> = coroutineScope {
        val servicios = servicioApi.obtenerServicios().map { it.toDomain() }
        val prestadores = intentar { perfilApi.listar().map { it.toDomain() } }
            ?: servicios.map { it.prestadorId }.distinct()
                .map { id -> async { prestador(id) } }
                .mapNotNull { it.await() }
        val porId = prestadores.associateBy { it.id }
        servicios.map { ServicioConPrestador(it, porId[it.prestadorId]) }
    }

    /** null si el prestador no existe o el servidor no responde. */
    override suspend fun prestador(perfilId: String): PrestadorPublico? = withContext(io) {
        intentar { perfilApi.obtener(perfilId).toDomain() }
    }

    override suspend fun servicio(id: String): Servicio = withContext(io) { servicioApi.obtenerServicioPorId(id).toDomain() }

    override suspend fun serviciosDe(perfilId: String): List<Servicio> = withContext(io) {
        servicioApi.obtenerServiciosPorPrestador(perfilId).map { it.toDomain() }
    }

    /** Las fotos se guardan en memoria: el catálogo pide la portada de cada tarjeta al mostrarla. */
    override suspend fun fotos(servicioId: String, forzar: Boolean): List<FotoPortafolio> {
        if (!forzar) fotosEnMemoria[servicioId]?.let { return it }
        val fotos = withContext(io) {
            servicioApi.obtenerFotos(servicioId)
                .map { it.toDomain(servicioId) }
                .sortedBy { it.orden }
        }
        fotosEnMemoria[servicioId] = fotos
        return fotos
    }

    override suspend fun opiniones(perfilId: String): ResumenOpiniones = withContext(io) {
        calificacionApi.listar(perfilId).toDomain()
    }

    override suspend fun calificar(perfilId: String, puntuacion: Int, comentario: String?) {
        withContext(io) {
            calificacionApi.calificar(CalificarRequest(perfilId, puntuacion, comentario?.trim()?.takeIf { it.isNotEmpty() }))
        }
    }

    private suspend fun <T> intentar(bloque: suspend () -> T): T? =
        try {
            bloque()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
}
