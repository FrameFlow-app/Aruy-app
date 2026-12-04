package ec.edu.puce.aruy.data.repository

import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import com.google.gson.JsonNull
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import ec.edu.puce.aruy.data.mapper.toDomain
import ec.edu.puce.aruy.data.remote.api.PrestadorApi
import ec.edu.puce.aruy.data.remote.api.UsuarioApi
import ec.edu.puce.aruy.data.remote.dto.EditarUsuarioRequest
import ec.edu.puce.aruy.data.remote.dto.PerfilPropioDto
import ec.edu.puce.aruy.domain.model.PerfilPrestador
import ec.edu.puce.aruy.domain.model.Usuario
import ec.edu.puce.aruy.domain.repository.FotoPerfilRepository
import ec.edu.puce.aruy.data.mapper.oficiosDe
import ec.edu.puce.aruy.domain.validation.Oficios
import ec.edu.puce.aruy.domain.validation.Validaciones

/** Mis datos de cuenta: el correo solo lo devuelve `GET /usuarios/yo`. */
data class MisDatos(val usuario: Usuario, val email: String?)

/** Datos que el prestador puede editar de su perfil público. */
data class DatosPerfilPrestador(
    /** De 1 a 3 oficios; el primero es el principal. */
    val oficios: List<String>,
    val zona: String,
    val descripcion: String?,
    val anios: Int?
)

/** Perfil y cuenta propios: editar datos y darse de baja. */
class PerfilRepository(
    private val usuarioApi: UsuarioApi,
    private val prestadorApi: PrestadorApi
) : FotoPerfilRepository {

    suspend fun misDatos(): MisDatos {
        val dto = usuarioApi.miUsuario()
        return MisDatos(dto.toDomain(), dto.email)
    }

    suspend fun actualizarMisDatos(nombre: String, telefono: String): Usuario =
        usuarioApi.editarMiUsuario(
            EditarUsuarioRequest(nombre = nombre.trim(), telefono = Validaciones.normalizarCelular(telefono))
        ).toDomain()

    /** Sube la foto de perfil (ya en WebP); el servidor la reduce a 512 px y devuelve mi usuario con la URL. */
    suspend fun subirMiFoto(webp: ByteArray): Usuario =
        usuarioApi.subirMiFoto(webp.toRequestBody(PrestadorRepositoryImpl.TIPO_WEBP.toMediaType())).toDomain()

    /** `{"foto_perfil": null}` borra la foto en el servidor. */
    suspend fun quitarMiFoto(): Usuario =
        usuarioApi.quitarMiFoto(
            PrestadorRepositoryImpl.comoJson(JsonObject().apply { add("foto_perfil", JsonNull.INSTANCE) })
        ).toDomain()

    suspend fun miPerfil(): PerfilPrestador = prestadorApi.miPerfil().toPerfil()

    suspend fun actualizarMiPerfil(datos: DatosPerfilPrestador): PerfilPrestador =
        prestadorApi.editarMiPerfil(PrestadorRepositoryImpl.comoJson(cuerpoDePerfil(datos))).toPerfil()

    // Contrato del dominio (FotoPerfilRepository): usa la implementación de arriba
    override suspend fun subirFoto(webp: ByteArray): Usuario = subirMiFoto(webp)

    override suspend fun quitarFoto(): Usuario = quitarMiFoto()

    /** El servidor borra la cuenta y todos sus datos (servicios, fotos, opiniones y suscripción). */
    suspend fun eliminarCuenta() = usuarioApi.eliminarMiCuenta()

    private fun PerfilPropioDto.toPerfil() = PerfilPrestador(
        id = id,
        usuarioId = usuarioId.orEmpty(),
        oficios = oficiosDe(oficios, oficioPrincipal),
        descripcionProfesional = descripcionProfesional,
        zonaCobertura = zonaCobertura.orEmpty(),
        aniosExperiencia = aniosExperiencia,
        disponible = disponible
    )

    companion object {
        /** La descripción y los años vacíos viajan como `null` para borrarlos. */
        fun cuerpoDePerfil(datos: DatosPerfilPrestador): JsonObject = JsonObject().apply {
            val oficios = Oficios.limpiar(datos.oficios)
            addProperty("oficio_principal", oficios.firstOrNull().orEmpty())
            add("oficios", JsonArray().apply { oficios.forEach { add(it) } })
            addProperty("zona_cobertura", datos.zona.trim())
            val descripcion = datos.descripcion?.trim().orEmpty()
            if (descripcion.isEmpty()) add("descripcion_profesional", JsonNull.INSTANCE)
            else addProperty("descripcion_profesional", descripcion)
            if (datos.anios == null) add("anios_experiencia", JsonNull.INSTANCE)
            else addProperty("anios_experiencia", datos.anios)
        }
    }
}
