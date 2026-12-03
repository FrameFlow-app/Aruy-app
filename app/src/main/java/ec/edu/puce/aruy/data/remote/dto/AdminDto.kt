package ec.edu.puce.aruy.data.remote.dto

import com.google.gson.annotations.SerializedName

/** `GET /admin/resumen`. Todo puede faltar: el mapeador pone valores seguros. */
data class ResumenAdminDto(
    @SerializedName("usuarios") val usuarios: UsuariosAdminDto? = null,
    @SerializedName("uso") val uso: UsoAdminDto? = null,
    @SerializedName("recursos") val recursos: RecursosAdminDto? = null,
    @SerializedName("alertas") val alertas: List<AlertaAdminDto>? = null,
    @SerializedName("generado") val generado: String? = null
)

data class UsuariosAdminDto(
    @SerializedName("total") val total: Int? = null,
    @SerializedName("por_rol") val porRol: Map<String, Int>? = null,
    @SerializedName("nuevos_hoy") val nuevosHoy: Int? = null,
    @SerializedName("nuevos_7d") val nuevos7d: Int? = null,
    @SerializedName("nuevos_30d") val nuevos30d: Int? = null,
    @SerializedName("activos_24h") val activos24h: Int? = null,
    @SerializedName("activos_7d") val activos7d: Int? = null,
    @SerializedName("registros_por_dia") val registrosPorDia: List<RegistroDiaDto>? = null
)

data class RegistroDiaDto(
    @SerializedName("fecha") val fecha: String? = null,
    @SerializedName("cantidad") val cantidad: Int? = null
)

data class UsoAdminDto(
    @SerializedName("servicios_publicados") val serviciosPublicados: Int? = null,
    @SerializedName("fotos") val fotos: Int? = null,
    @SerializedName("solicitudes_7d") val solicitudes7d: Int? = null,
    @SerializedName("fotos_bloqueadas_30d") val fotosBloqueadas30d: Int? = null
)

data class RecursosAdminDto(
    @SerializedName("base_datos") val baseDatos: MedidorAdminDto? = null,
    @SerializedName("almacenamiento") val almacenamiento: MedidorAdminDto? = null,
    @SerializedName("servidor") val servidor: ServidorAdminDto? = null,
    @SerializedName("moderacion_activa") val moderacionActiva: Boolean? = null
)

/** Base de datos o almacenamiento de fotos: cuánto se usa de lo que hay. */
data class MedidorAdminDto(
    @SerializedName("usado_mb") val usadoMb: Double? = null,
    @SerializedName("limite_mb") val limiteMb: Double? = null,
    @SerializedName("porcentaje") val porcentaje: Double? = null,
    @SerializedName("archivos") val archivos: Int? = null
)

data class ServidorAdminDto(
    @SerializedName("memoria_mb") val memoriaMb: Double? = null,
    @SerializedName("limite_mb") val limiteMb: Double? = null,
    @SerializedName("porcentaje") val porcentaje: Double? = null,
    @SerializedName("encendido_horas") val encendidoHoras: Double? = null
)

data class AlertaAdminDto(
    @SerializedName("nivel") val nivel: String? = null,
    @SerializedName("recurso") val recurso: String? = null,
    @SerializedName("mensaje") val mensaje: String? = null
)

/** Elemento de `GET /admin/usuarios`. */
data class UsuarioAdminDto(
    @SerializedName("nombre") val nombre: String? = null,
    @SerializedName("rol") val rol: String? = null,
    @SerializedName("fecha_registro") val fechaRegistro: String? = null,
    @SerializedName("ultimo_acceso") val ultimoAcceso: String? = null
)
