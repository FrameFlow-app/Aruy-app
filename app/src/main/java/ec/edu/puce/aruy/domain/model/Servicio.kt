package ec.edu.puce.aruy.domain.model

data class Servicio(
    val id: String,
    val prestadorId: String,
    val titulo: String,
    val descripcion: String,
    val categoria: CategoriaServicio,
    val precioReferencial: Double? = null,
    val disponible: Boolean = true,
    /** Lo que la persona escribió cuando la categoría es OTROS ("Arreglo de bicicletas"). */
    val categoriaOtro: String? = null
) {
    /** Lo que se muestra como categoría: el texto escrito si es OTROS, y si no, la etiqueta de siempre. */
    val nombreCategoria: String
        get() = if (categoria == CategoriaServicio.OTROS) categoriaOtro?.takeIf { it.isNotBlank() } ?: categoria.etiqueta else categoria.etiqueta
}
