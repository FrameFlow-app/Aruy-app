package ec.edu.puce.aruy.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Claves de pantalla de la app (tabla de `js/core/router.js` del prototipo). La navegación real usa los
 * destinos tipados de [Destino]; estas claves sirven para las guardas por rol ([rutaPermitida]), para saber
 * qué pantalla se ve ([claveDe]) y para la barra inferior.
 */
object Rutas {
    const val SPLASH = "splash"
    const val BIENVENIDA = "bienvenida"
    const val LOGIN = "login"
    const val REGISTRO = "registro"

    const val INICIO = "inicio"
    const val BUSCAR = "buscar"
    const val GUARDADOS = "guardados"
    const val PERFIL = "perfil"

    const val MONITOREO = "monitoreo"

    const val PANEL = "panel"
    const val MIS_SERVICIOS = "servicios"
    const val PORTAFOLIO = "portafolio"

    const val SERVICIO = "servicio"
    const val PRESTADOR_PUBLICO = "prestador"
    const val BLOQUEADOS = "bloqueados"
    const val REPORTES = "reportes"
    const val NORMAS = "normas"

    const val EDITOR = "editor"

    const val EDITAR_PERFIL = "editar-perfil"
    const val AJUSTES = "ajustes"
    const val PERMISOS = "permisos"
    const val PRIVACIDAD = "privacidad"
    const val BAJA = "baja"
    const val PRO = "aruy-pro"
    const val OFRECER = "ofrecer-servicios"
    const val SOLICITUDES = "solicitudes-aruy"
    const val CHAT = "chat"
    const val RECUPERAR = "recuperar"

    /** Pantallas de entrada: con una sesión real redirigen al inicio del rol (`router.js`). */
    val ENTRADA = setOf(BIENVENIDA, LOGIN, REGISTRO)

    /** Rutas que se ven con la barra inferior. */
    val CON_BARRA = setOf(MONITOREO, INICIO, BUSCAR, GUARDADOS, PERFIL, PANEL, MIS_SERVICIOS, PORTAFOLIO, SOLICITUDES, OFRECER)
}

/** Quién está usando la app: define qué pestañas se ven y a qué pantallas puede entrar. */
enum class RolNavegacion { CONTRATANTE, INVITADO, PRESTADOR, ADMIN }

data class ItemNavegacion(
    val ruta: String,
    val titulo: String,
    val icono: ImageVector
)

/** Barra inferior de cada rol (`js/core/shell.js`). */
fun itemsDeNavegacion(rol: RolNavegacion): List<ItemNavegacion> = when (rol) {
    RolNavegacion.CONTRATANTE -> listOf(
        ItemNavegacion(Rutas.INICIO, "Inicio", Icons.Filled.Home),
        ItemNavegacion(Rutas.BUSCAR, "Buscar", Icons.Filled.Search),
        ItemNavegacion(Rutas.GUARDADOS, "Guardados", Icons.Filled.Favorite),
        ItemNavegacion(Rutas.PERFIL, "Perfil", Icons.Filled.Person)
    )
    RolNavegacion.INVITADO -> listOf(
        ItemNavegacion(Rutas.INICIO, "Inicio", Icons.Filled.Home),
        ItemNavegacion(Rutas.BUSCAR, "Buscar", Icons.Filled.Search),
        ItemNavegacion(Rutas.REGISTRO, "Crear cuenta", Icons.Filled.PersonAdd)
    )
    RolNavegacion.PRESTADOR -> listOf(
        ItemNavegacion(Rutas.PANEL, "Panel", Icons.Filled.Dashboard),
        ItemNavegacion(Rutas.MIS_SERVICIOS, "Servicios", Icons.Filled.Work),
        ItemNavegacion(Rutas.PORTAFOLIO, "Portafolio", Icons.Filled.Image),
        // Con la misma cuenta, el prestador también explora el catálogo, contacta y califica a otros
        ItemNavegacion(Rutas.INICIO, "Explorar", Icons.Filled.Search),
        ItemNavegacion(Rutas.PERFIL, "Perfil", Icons.Filled.Person)
    )
    // El administrador mira cómo va Aruy y explora el catálogo solo para leer; no publica ni contrata
    RolNavegacion.ADMIN -> listOf(
        ItemNavegacion(Rutas.MONITOREO, "Monitoreo", Icons.Filled.Insights),
        ItemNavegacion(Rutas.INICIO, "Explorar", Icons.Filled.Search),
        ItemNavegacion(Rutas.PERFIL, "Perfil", Icons.Filled.Person)
    )
}

/** Primera pantalla de cada rol (`AR.session.home()`). */
fun rutaInicial(rol: RolNavegacion): String = when (rol) {
    RolNavegacion.PRESTADOR -> Rutas.PANEL
    RolNavegacion.ADMIN -> Rutas.MONITOREO
    else -> Rutas.INICIO
}

/** Rutas permitidas por rol; el resto lleva a "acceso denegado" (guardas de `router.js`). */
fun rutaPermitida(ruta: String, rol: RolNavegacion): Boolean = when (ruta) {
    Rutas.MONITOREO -> rol == RolNavegacion.ADMIN
    Rutas.PANEL, Rutas.MIS_SERVICIOS, Rutas.PORTAFOLIO, Rutas.EDITOR, Rutas.PRO -> rol == RolNavegacion.PRESTADOR
    Rutas.GUARDADOS, Rutas.BLOQUEADOS -> rol == RolNavegacion.CONTRATANTE
    // Solicitudes, chat y reportes son de quien contrata o presta; el administrador no participa en ellos.
    // OFRECER queda abierta a quien ya tiene cuenta: al activarse el perfil el rol cambia, y la pantalla no debe cerrarse de golpe
    Rutas.SOLICITUDES, Rutas.CHAT, Rutas.REPORTES, Rutas.OFRECER, Rutas.BAJA ->
        rol == RolNavegacion.CONTRATANTE || rol == RolNavegacion.PRESTADOR
    // Un invitado no ve el detalle: al tocar un servicio se le ofrece crear su cuenta
    Rutas.PERFIL, Rutas.SERVICIO, Rutas.PRESTADOR_PUBLICO,
    Rutas.EDITAR_PERFIL, Rutas.AJUSTES, Rutas.PERMISOS, Rutas.PRIVACIDAD -> rol != RolNavegacion.INVITADO
    else -> true
}
