package ec.edu.puce.aruy.domain.moderacion

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Resultado de revisar si una foto es para adultos. */
enum class ResultadoRevisionAdulta {
    Permitida,
    Bloqueada,

    /** El modelo falló: la foto se acepta y el fallo queda en el registro. */
    SinRevisar
}

/**
 * Una intención de cualquier foto que se va a subir: comprobar en el teléfono que no sea para adultos.
 * Al bloquear, avisa al servidor en segundo plano (solo el origen) y, si ese aviso falla, lo ignora.
 */
class RevisarFotoAdultaUseCase<I>(
    private val clasificador: ClasificadorContenido<I>,
    private val moderacion: ModeracionRepository,
    private val alcance: CoroutineScope,
    private val registrar: (String) -> Unit = {}
) {
    suspend operator fun invoke(imagen: I, origen: OrigenFoto): ResultadoRevisionAdulta {
        val puntajes = try {
            clasificador.clasificar(imagen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (puntajes == null) {
            registrar("No se pudo revisar la foto (${origen.clave}); se acepta sin revisar.")
            return ResultadoRevisionAdulta.SinRevisar
        }
        if (!PoliticaContenidoAdulto.esAdulto(puntajes)) return ResultadoRevisionAdulta.Permitida
        alcance.launch {
            try {
                moderacion.avisarBloqueo(origen)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // El aviso al panel es secundario: si falla, la foto igual queda bloqueada
            }
        }
        return ResultadoRevisionAdulta.Bloqueada
    }

    companion object {
        const val MENSAJE_BLOQUEADA = "Esta foto no se puede publicar en Aruy: parece contenido para adultos. Elige otra."
    }
}
