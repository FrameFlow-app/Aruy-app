package ec.edu.puce.aruy.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ec.edu.puce.aruy.domain.model.ResumenAdmin
import ec.edu.puce.aruy.domain.model.UsuarioReciente
import ec.edu.puce.aruy.domain.repository.AdminRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Lo que muestra la pantalla de monitoreo. */
sealed interface EstadoMonitoreo {
    data object Cargando : EstadoMonitoreo

    /** [actualizando] es true mientras se vuelve a pedir el resumen y ya hay uno a la vista. */
    data class Listo(
        val resumen: ResumenAdmin,
        val ultimos: List<UsuarioReciente>,
        val actualizando: Boolean = false
    ) : EstadoMonitoreo

    data class Error(val mensaje: String) : EstadoMonitoreo
}

/** Monitoreo del administrador: cómo va Aruy hoy. Guarda la hora de la última actualización para que sobreviva al proceso. */
class MonitoreoViewModel(
    private val repositorio: AdminRepository,
    private val estado: SavedStateHandle = SavedStateHandle(),
    private val ahora: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _ui = MutableStateFlow<EstadoMonitoreo>(EstadoMonitoreo.Cargando)
    val ui: StateFlow<EstadoMonitoreo> = _ui.asStateFlow()

    private val _actualizadoEn = MutableStateFlow(estado.get<Long>(CLAVE_HORA))

    /** Instante (milisegundos) de la última vez que se actualizó, o null si todavía no. */
    val actualizadoEn: StateFlow<Long?> = _actualizadoEn.asStateFlow()

    private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Avisos cortos, por ejemplo cuando falla al actualizar y se conserva lo que ya se veía. */
    val mensajes: SharedFlow<String> = _mensajes.asSharedFlow()

    init {
        cargar()
    }

    /** Primera carga, o reintentar tras un error: muestra el estado de carga. */
    fun cargar() {
        _ui.value = EstadoMonitoreo.Cargando
        pedir(anterior = null)
    }

    /** Pull-to-refresh o botón: conserva lo que se ve mientras llega lo nuevo. */
    fun actualizar() {
        val actual = _ui.value
        if (actual is EstadoMonitoreo.Listo) {
            if (actual.actualizando) return
            _ui.value = actual.copy(actualizando = true)
            pedir(anterior = actual)
        } else if (actual !is EstadoMonitoreo.Cargando) {
            cargar()
        }
    }

    private fun pedir(anterior: EstadoMonitoreo.Listo?) {
        viewModelScope.launch {
            try {
                val (resumen, ultimos) = coroutineScope {
                    val resumen = async { repositorio.resumen() }
                    // La lista de últimos registros es un extra: si falla, el resumen se muestra igual
                    val ultimos = async {
                        try {
                            repositorio.ultimosRegistros(LIMITE_ULTIMOS)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            emptyList()
                        }
                    }
                    resumen.await() to ultimos.await()
                }
                val hora = ahora()
                estado[CLAVE_HORA] = hora
                _actualizadoEn.value = hora
                _ui.value = EstadoMonitoreo.Listo(resumen, ultimos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val mensaje = e.message?.takeIf { it.isNotBlank() } ?: "No pudimos cargar el resumen. Inténtalo de nuevo."
                if (anterior != null) {
                    _ui.value = anterior.copy(actualizando = false)
                    _mensajes.tryEmit(mensaje)
                } else {
                    _ui.value = EstadoMonitoreo.Error(mensaje)
                }
            }
        }
    }

    private companion object {
        const val CLAVE_HORA = "actualizado_en"
        const val LIMITE_ULTIMOS = 20
    }
}
