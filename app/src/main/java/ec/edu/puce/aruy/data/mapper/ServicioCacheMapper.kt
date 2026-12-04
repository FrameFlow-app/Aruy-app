package ec.edu.puce.aruy.data.mapper

import ec.edu.puce.aruy.data.local.entity.ServicioCacheEntity
import ec.edu.puce.aruy.domain.model.CategoriaServicio
import ec.edu.puce.aruy.domain.model.PrestadorPublico
import ec.edu.puce.aruy.domain.model.Servicio
import ec.edu.puce.aruy.domain.model.ServicioConPrestador

/** Separa los oficios guardados en una sola columna (carácter de control que nadie escribe). */
private const val SEPARADOR_OFICIOS = "\u001F"

/** Dominio -> Room: lo que llega de la red se guarda tal cual en la copia local. */
fun ServicioConPrestador.toCache(): ServicioCacheEntity {
    val p = prestador
    return ServicioCacheEntity(
        servicioId = servicio.id,
        prestadorPerfilId = servicio.prestadorId,
        titulo = servicio.titulo,
        descripcion = servicio.descripcion,
        categoria = servicio.categoria.name,
        precioReferencial = servicio.precioReferencial,
        disponible = servicio.disponible,
        categoriaOtro = servicio.categoriaOtro,
        tienePrestador = p != null,
        prestadorUsuarioId = p?.usuarioId,
        prestadorNombre = p?.nombre,
        prestadorTelefono = p?.telefono,
        prestadorFoto = p?.fotoPerfil,
        prestadorVerificado = p?.verificado ?: false,
        prestadorOficio = p?.oficio,
        prestadorOficios = p?.oficios?.takeIf { it.isNotEmpty() }?.joinToString(SEPARADOR_OFICIOS),
        prestadorDescripcion = p?.descripcion,
        prestadorZona = p?.zona,
        prestadorAnios = p?.aniosExperiencia,
        prestadorDisponible = p?.disponible ?: false,
        prestadorPromedio = p?.promedio,
        prestadorTotalCalificaciones = p?.totalCalificaciones ?: 0
    )
}

/** Room -> dominio: la interfaz solo conoce los modelos del dominio, nunca las entidades. */
fun ServicioCacheEntity.toDomain(): ServicioConPrestador {
    val servicio = Servicio(
        id = servicioId,
        prestadorId = prestadorPerfilId,
        titulo = titulo,
        descripcion = descripcion,
        categoria = runCatching { CategoriaServicio.valueOf(categoria) }.getOrDefault(CategoriaServicio.OTROS),
        precioReferencial = precioReferencial,
        disponible = disponible,
        categoriaOtro = categoriaOtro
    )
    val prestador = if (tienePrestador) {
        PrestadorPublico(
            id = prestadorPerfilId,
            usuarioId = prestadorUsuarioId.orEmpty(),
            nombre = prestadorNombre.orEmpty(),
            telefono = prestadorTelefono,
            fotoPerfil = prestadorFoto,
            verificado = prestadorVerificado,
            oficio = prestadorOficio.orEmpty(),
            oficios = prestadorOficios?.split(SEPARADOR_OFICIOS)?.filter { it.isNotBlank() }
                ?: listOfNotNull(prestadorOficio?.takeIf { it.isNotBlank() }),
            descripcion = prestadorDescripcion,
            zona = prestadorZona.orEmpty(),
            aniosExperiencia = prestadorAnios,
            disponible = prestadorDisponible,
            promedio = prestadorPromedio,
            totalCalificaciones = prestadorTotalCalificaciones
        )
    } else {
        null
    }
    return ServicioConPrestador(servicio, prestador)
}
