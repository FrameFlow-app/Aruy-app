package ec.edu.puce.aruy.domain.repository

import ec.edu.puce.aruy.domain.model.FotoPortafolio
import ec.edu.puce.aruy.domain.model.PrestadorPublico
import ec.edu.puce.aruy.domain.model.ResumenOpiniones
import ec.edu.puce.aruy.domain.model.Servicio
import ec.edu.puce.aruy.domain.model.ServicioConPrestador
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Contrato del catálogo que ve quien busca un servicio. */
interface CatalogoRepository {
    /** Descarga el catálogo, lo guarda en la base local y lo devuelve. Sin internet, devuelve lo guardado. */
    suspend fun cargarCatalogo(): List<ServicioConPrestador>

    /** Catálogo guardado en el teléfono (fuente única de verdad). Emite de nuevo cada vez que cambia. */
    fun observarCatalogo(): Flow<List<ServicioConPrestador>> = emptyFlow()

    /** null si el prestador no existe o el servidor no responde. */
    suspend fun prestador(perfilId: String): PrestadorPublico?

    suspend fun servicio(id: String): Servicio

    suspend fun serviciosDe(perfilId: String): List<Servicio>

    suspend fun fotos(servicioId: String, forzar: Boolean = false): List<FotoPortafolio>

    suspend fun opiniones(perfilId: String): ResumenOpiniones

    suspend fun calificar(perfilId: String, puntuacion: Int, comentario: String?)
}
