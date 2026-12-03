package ec.edu.puce.aruy.domain.usecase

import ec.edu.puce.aruy.domain.catalogo.EtiquetaFoto
import ec.edu.puce.aruy.domain.catalogo.ResultadoFoto
import ec.edu.puce.aruy.domain.model.CategoriaServicio
import ec.edu.puce.aruy.domain.model.FotoPortafolio
import ec.edu.puce.aruy.domain.repository.PrestadorRepository

/** Qué pasó al intentar subir una foto al portafolio. */
sealed interface ResultadoSubidaFoto {
    data class Subida(val foto: FotoPortafolio) : ResultadoSubidaFoto

    /** La foto parece de otra cosa: no se subió nada todavía. La persona decide y se vuelve a llamar con `forzar = true`. */
    data class Dudosa(val mensaje: String, val detectado: List<String>) : ResultadoSubidaFoto

    /** La foto es inválida: no se subió nada. [mensaje] se muestra tal cual. */
    data class Rechazada(val mensaje: String) : ResultadoSubidaFoto
}

/**
 * Una intención del prestador: subir una foto a su portafolio.
 * Regla de negocio: una foto que no parece del servicio se confirma con la persona; con [forzar] se sube igual.
 */
class SubirFotoPortafolioUseCase(
    private val prestador: PrestadorRepository,
    private val validarFoto: ValidarFotoServicioUseCase = ValidarFotoServicioUseCase()
) {
    suspend operator fun invoke(
        servicioId: String,
        webp: ByteArray,
        etiquetas: List<EtiquetaFoto>,
        categoria: CategoriaServicio?,
        titulo: String,
        descripcion: String,
        forzar: Boolean = false
    ): ResultadoSubidaFoto {
        if (!forzar) {
            when (val revision = validarFoto(etiquetas, categoria, titulo, descripcion)) {
                is ResultadoFoto.Rechazada -> return ResultadoSubidaFoto.Rechazada(revision.mensaje)
                is ResultadoFoto.Dudosa -> return ResultadoSubidaFoto.Dudosa(revision.mensaje, revision.detectado)
                is ResultadoFoto.Aceptada -> Unit
            }
        }
        val foto = prestador.subirFoto(servicioId, webp, etiquetas.map { it.texto })
        return ResultadoSubidaFoto.Subida(foto)
    }
}
