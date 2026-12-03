package ec.edu.puce.aruy.domain.model

data class PerfilPrestador(
    val id: String,
    val usuarioId: String,
    /** De 1 a 3 oficios; el primero es el principal. */
    val oficios: List<String>,
    val descripcionProfesional: String? = null,
    val zonaCobertura: String,
    val aniosExperiencia: Int? = null,
    val disponible: Boolean = true
) {
    val oficioPrincipal: String get() = oficios.firstOrNull().orEmpty()
}
