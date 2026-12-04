package ec.edu.puce.aruy.domain.model

/** Las 19 categorías que valida el backend (`CATEGORIAS` en validar.js), en el mismo orden. */
enum class CategoriaServicio(val etiqueta: String) {
    PLOMERIA("Plomería"),
    ELECTRICIDAD("Electricidad"),
    ALBANILERIA("Albañilería"),
    PINTURA("Pintura"),
    CARPINTERIA("Carpintería"),
    CERRAJERIA("Cerrajería"),
    LIMPIEZA("Limpieza"),
    JARDINERIA("Jardinería"),
    BELLEZA("Belleza"),
    TECNOLOGIA("Tecnología"),
    MECANICA("Mecánica"),
    COCINA("Cocina"),
    COSTURA("Costura"),
    MASCOTAS("Mascotas"),
    CLASES("Clases"),
    CUIDADO("Cuidado de personas"),
    MUDANZAS("Mudanzas"),
    EVENTOS("Eventos"),
    OTROS("Otros")
}
