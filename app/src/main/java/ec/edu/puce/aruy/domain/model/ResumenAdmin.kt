package ec.edu.puce.aruy.domain.model

/** Cómo va Aruy, para quien administra la app. Modelos limpios: sin nulos que la pantalla tenga que manejar. */
data class ResumenAdmin(
    val usuarios: ResumenUsuarios,
    val uso: UsoApp,
    val recursos: RecursosApp,
    val alertas: List<AlertaAdmin>,
    /** Instante ISO en que el servidor armó el resumen; null si no lo dijo. */
    val generado: String?
)

data class ResumenUsuarios(
    val total: Int,
    val prestadores: Int,
    val contratantes: Int,
    val administradores: Int,
    val nuevosHoy: Int,
    val nuevos7d: Int,
    val nuevos30d: Int,
    val activos24h: Int,
    val activos7d: Int,
    val registrosPorDia: List<RegistroDia>
)

/** `fecha` es "aaaa-mm-dd". */
data class RegistroDia(val fecha: String, val cantidad: Int)

data class UsoApp(
    val serviciosPublicados: Int,
    val fotos: Int,
    val solicitudes7d: Int,
    val fotosBloqueadas30d: Int
)

/** Cuánto se usa de un recurso con límite (base de datos, fotos o memoria del servidor). */
data class Medidor(
    val usadoMb: Double,
    val limiteMb: Double,
    val porcentaje: Int,
    val archivos: Int? = null
) {
    val nivel: NivelMedidor get() = NivelMedidor.de(porcentaje)
}

/** Color del medidor: normal, aviso al 80 % o más, crítico al 90 % o más. */
enum class NivelMedidor {
    NORMAL, AVISO, CRITICO;

    companion object {
        const val UMBRAL_AVISO = 80
        const val UMBRAL_CRITICO = 90

        fun de(porcentaje: Int): NivelMedidor = when {
            porcentaje >= UMBRAL_CRITICO -> CRITICO
            porcentaje >= UMBRAL_AVISO -> AVISO
            else -> NORMAL
        }
    }
}

/** Un recurso que no se pudo medir llega como null y la pantalla dice "No disponible". */
data class RecursosApp(
    val baseDatos: Medidor?,
    val almacenamiento: Medidor?,
    val servidor: Medidor?,
    val moderacionActiva: Boolean
)

enum class NivelAlerta(val peso: Int) {
    AVISO(1), CRITICO(2);

    companion object {
        fun desde(texto: String?): NivelAlerta? = when (texto?.trim()?.lowercase()) {
            "aviso" -> AVISO
            "critico", "crítico" -> CRITICO
            else -> null
        }
    }
}

/** [recurso] es la clave del servidor ("base_datos", "almacenamiento", "servidor", "moderacion"). */
data class AlertaAdmin(val nivel: NivelAlerta, val recurso: String, val mensaje: String)

/** Una persona que se registró hace poco. Las fechas son instantes ISO tal como llegan. */
data class UsuarioReciente(
    val nombre: String,
    val rol: RolUsuario,
    val fechaRegistro: String?,
    val ultimoAcceso: String?
)
