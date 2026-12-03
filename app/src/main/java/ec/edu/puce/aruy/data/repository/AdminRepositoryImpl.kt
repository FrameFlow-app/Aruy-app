package ec.edu.puce.aruy.data.repository

import ec.edu.puce.aruy.data.remote.api.AdminApi
import ec.edu.puce.aruy.data.remote.dto.AlertaAdminDto
import ec.edu.puce.aruy.data.remote.dto.MedidorAdminDto
import ec.edu.puce.aruy.data.remote.dto.ResumenAdminDto
import ec.edu.puce.aruy.data.remote.dto.ServidorAdminDto
import ec.edu.puce.aruy.data.remote.dto.UsuarioAdminDto
import ec.edu.puce.aruy.domain.model.AlertaAdmin
import ec.edu.puce.aruy.domain.model.Medidor
import ec.edu.puce.aruy.domain.model.NivelAlerta
import ec.edu.puce.aruy.domain.model.RecursosApp
import ec.edu.puce.aruy.domain.model.RegistroDia
import ec.edu.puce.aruy.domain.model.ResumenAdmin
import ec.edu.puce.aruy.domain.model.ResumenUsuarios
import ec.edu.puce.aruy.domain.model.RolUsuario
import ec.edu.puce.aruy.domain.model.UsoApp
import ec.edu.puce.aruy.domain.model.UsuarioReciente
import ec.edu.puce.aruy.domain.repository.AdminRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ec.edu.puce.aruy.data.remote.util.ApiErrorHandler

/** Lanzada con el texto que se le muestra a la persona cuando falla una consulta del monitoreo. */
class ErrorAdminException(mensaje: String) : Exception(mensaje)

class AdminRepositoryImpl(private val api: AdminApi) : AdminRepository {

    override suspend fun resumen(): ResumenAdmin = llamar { api.resumen().toDomain() }

    override suspend fun ultimosRegistros(limite: Int): List<UsuarioReciente> =
        llamar { api.usuarios(limite).map { it.toDomain() } }

    /** Las llamadas van en el hilo de red; cualquier fallo se traduce a un mensaje en español. */
    private suspend fun <T> llamar(bloque: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            bloque()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ErrorAdminException(ApiErrorHandler.obtenerMensaje(e))
        }
    }
}

internal fun ResumenAdminDto.toDomain(): ResumenAdmin {
    val u = usuarios
    val porRol = u?.porRol.orEmpty().mapKeys { it.key.trim().lowercase() }
    return ResumenAdmin(
        usuarios = ResumenUsuarios(
            total = u?.total ?: 0,
            prestadores = porRol["prestador"] ?: 0,
            contratantes = porRol["contratante"] ?: 0,
            administradores = porRol["admin"] ?: 0,
            nuevosHoy = u?.nuevosHoy ?: 0,
            nuevos7d = u?.nuevos7d ?: 0,
            nuevos30d = u?.nuevos30d ?: 0,
            activos24h = u?.activos24h ?: 0,
            activos7d = u?.activos7d ?: 0,
            registrosPorDia = u?.registrosPorDia.orEmpty().mapNotNull { dia ->
                dia.fecha?.takeIf { it.isNotBlank() }?.let { RegistroDia(it, (dia.cantidad ?: 0).coerceAtLeast(0)) }
            }
        ),
        uso = UsoApp(
            serviciosPublicados = uso?.serviciosPublicados ?: 0,
            fotos = uso?.fotos ?: 0,
            solicitudes7d = uso?.solicitudes7d ?: 0,
            fotosBloqueadas30d = uso?.fotosBloqueadas30d ?: 0
        ),
        recursos = RecursosApp(
            baseDatos = recursos?.baseDatos?.toDomain(),
            almacenamiento = recursos?.almacenamiento?.toDomain(),
            servidor = recursos?.servidor?.toDomain(),
            moderacionActiva = recursos?.moderacionActiva ?: false
        ),
        alertas = alertas.orEmpty().mapNotNull { it.toDomain() },
        generado = generado?.takeIf { it.isNotBlank() }
    )
}

private fun MedidorAdminDto.toDomain(): Medidor? {
    val usado = usadoMb ?: return null
    val limite = limiteMb ?: return null
    return Medidor(usado, limite, porcentajeSeguro(porcentaje, usado, limite), archivos)
}

private fun ServidorAdminDto.toDomain(): Medidor? {
    val usado = memoriaMb ?: return null
    val limite = limiteMb ?: return null
    return Medidor(usado, limite, porcentajeSeguro(porcentaje, usado, limite))
}

/** El porcentaje del servidor; si falta se calcula, y siempre queda entre 0 y 100. */
private fun porcentajeSeguro(porcentaje: Double?, usado: Double, limite: Double): Int {
    val valor = porcentaje ?: if (limite > 0) usado / limite * 100 else 0.0
    return Math.round(valor).toInt().coerceIn(0, 100)
}

private fun AlertaAdminDto.toDomain(): AlertaAdmin? {
    val nivel = NivelAlerta.desde(nivel) ?: return null
    val texto = mensaje?.trim().orEmpty()
    if (texto.isEmpty()) return null
    return AlertaAdmin(nivel, recurso.orEmpty().trim().lowercase(), texto)
}

internal fun UsuarioAdminDto.toDomain() = UsuarioReciente(
    nombre = nombre?.takeIf { it.isNotBlank() } ?: "Sin nombre",
    rol = runCatching { RolUsuario.valueOf(rol.orEmpty().uppercase()) }.getOrDefault(RolUsuario.CONTRATANTE),
    fechaRegistro = fechaRegistro?.takeIf { it.isNotBlank() },
    ultimoAcceso = ultimoAcceso?.takeIf { it.isNotBlank() }
)
