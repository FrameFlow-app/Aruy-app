package ec.edu.puce.aruy.domain.moderacion

/** Desde dónde se intentó subir una foto bloqueada. [clave] es lo que recibe el servidor. */
enum class OrigenFoto(val clave: String) {
    SERVICIO("servicio"),
    PORTAFOLIO("portafolio"),
    PERFIL("perfil"),
    REGISTRO("registro")
}
