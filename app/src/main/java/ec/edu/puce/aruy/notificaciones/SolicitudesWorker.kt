package ec.edu.puce.aruy.notificaciones

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ec.edu.puce.aruy.AppContainer
import ec.edu.puce.aruy.AruyApplication
import ec.edu.puce.aruy.domain.admin.PoliticaAlertasAdmin
import ec.edu.puce.aruy.domain.model.RolUsuario
import ec.edu.puce.aruy.domain.solicitudes.TextoAviso
import ec.edu.puce.aruy.domain.model.EstadoSesion
import ec.edu.puce.aruy.domain.solicitudes.PoliticaAvisos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cada ~15 minutos (aunque la app esté cerrada) pregunta al servidor si hay solicitudes nuevas y, si las hay,
 * muestra una notificación. Para el administrador revisa en su lugar las alertas de monitoreo.
 * No usa Firebase: es una consulta ligera que solo corre con internet.
 */
class SolicitudesWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val c = (applicationContext as AruyApplication).contenedor
        // Si el proceso arrancó solo para esta tarea, la sesión guardada todavía se está leyendo
        val estado = withTimeoutOrNull(ESPERA_SESION_MS) { c.sesionManager.estado.first { it !is EstadoSesion.Cargando } }
            ?: return Result.retry()
        if (estado !is EstadoSesion.Autenticada) return Result.success()
        // El administrador no tiene solicitudes: en su lugar se revisan las alertas del monitoreo
        if (estado.sesion.usuario.rol == RolUsuario.ADMIN) return avisarAlertasAdmin(c)

        val resumen = try {
            c.obtenerResumenSolicitudesCaso()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.retry()
        }

        val (ultimasRecibidas, ultimasEnviadas, ultimosMensajes) = c.avisosSolicitudesStore.leer()
        if (!c.notificadorSolicitudes.enPrimerPlano()) {
            PoliticaAvisos.textos(resumen, ultimasRecibidas, ultimasEnviadas, ultimosMensajes).forEach(c.notificadorSolicitudes::mostrar)
        }
        c.avisosSolicitudesStore.guardar(resumen.recibidasNuevas, resumen.enviadasNovedades, resumen.mensajesSinLeer)
        return Result.success()
    }

    /** Si un recurso pasó a un nivel de alerta más alto que el último avisado, lanza "Aruy: atención". */
    private suspend fun avisarAlertasAdmin(c: AppContainer): Result {
        // Con la app a la vista, las alertas ya se ven en el monitoreo: no se gasta el aviso
        if (c.notificadorSolicitudes.enPrimerPlano()) return Result.success()
        val alertas = try {
            c.adminRepository.resumen().alertas
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.retry()
        }
        val decision = PoliticaAlertasAdmin.decidir(alertas, c.alertasAdminStore.leer())
        decision.aNotificar.forEach { alerta ->
            c.notificadorSolicitudes.mostrarMonitoreo(
                TextoAviso(PoliticaAlertasAdmin.claveDe(alerta.recurso), "Aruy: atención", alerta.mensaje)
            )
        }
        c.alertasAdminStore.guardar(decision.niveles)
        return Result.success()
    }

    private companion object {
        const val ESPERA_SESION_MS = 15_000L
    }
}
