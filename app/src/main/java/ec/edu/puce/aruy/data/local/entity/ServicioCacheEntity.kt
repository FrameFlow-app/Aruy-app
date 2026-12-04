package ec.edu.puce.aruy.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Copia local de un servicio del catálogo junto con los datos públicos de su prestador.
 * Es la fuente única de verdad del catálogo: la red solo la actualiza (offline-first).
 * Clave primaria autogenerada; `servicioId` es el id que da el servidor.
 */
@Entity(tableName = "servicios_cache")
data class ServicioCacheEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val servicioId: String,
    val prestadorPerfilId: String,
    val titulo: String,
    val descripcion: String,
    val categoria: String,
    val precioReferencial: Double?,
    val disponible: Boolean,
    val tienePrestador: Boolean,
    val prestadorUsuarioId: String?,
    val prestadorNombre: String?,
    val prestadorTelefono: String?,
    val prestadorFoto: String?,
    val prestadorVerificado: Boolean,
    val prestadorOficio: String?,
    val prestadorDescripcion: String?,
    val prestadorZona: String?,
    val prestadorAnios: Int?,
    val prestadorDisponible: Boolean,
    val prestadorPromedio: Double?,
    val prestadorTotalCalificaciones: Int,
    /** Texto escrito cuando la categoría es OTROS (versión 4). */
    val categoriaOtro: String? = null,
    /** Todos los oficios del prestador, unidos con un separador (versión 4). */
    val prestadorOficios: String? = null
)
