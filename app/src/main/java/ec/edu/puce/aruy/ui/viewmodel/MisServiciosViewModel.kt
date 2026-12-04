package ec.edu.puce.aruy.ui.viewmodel

import ec.edu.puce.aruy.domain.moderacion.OrigenFoto
import ec.edu.puce.aruy.domain.moderacion.RevisarFotoAdultaUseCase
import ec.edu.puce.aruy.domain.moderacion.ResultadoRevisionAdulta
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ec.edu.puce.aruy.ui.components.Aviso
import ec.edu.puce.aruy.data.remote.util.ApiErrorHandler
import ec.edu.puce.aruy.data.remote.util.MensajesPrestador
import ec.edu.puce.aruy.domain.repository.PrestadorRepository
import ec.edu.puce.aruy.domain.usecase.ResultadoSubidaFoto
import ec.edu.puce.aruy.domain.usecase.SubirFotoPortafolioUseCase
import ec.edu.puce.aruy.data.sesion.SesionManager
import ec.edu.puce.aruy.domain.catalogo.EtiquetaFoto
import ec.edu.puce.aruy.domain.catalogo.SugerenciaCategoria
import ec.edu.puce.aruy.domain.catalogo.ValidadorFotoOficio
import ec.edu.puce.aruy.domain.model.EstadoSesion
import ec.edu.puce.aruy.domain.model.FotoPortafolio
import ec.edu.puce.aruy.domain.model.Servicio
import ec.edu.puce.aruy.util.ConversorWebp
import ec.edu.puce.aruy.util.ErrorFoto
import ec.edu.puce.aruy.util.EtiquetadorFotos
import ec.edu.puce.aruy.util.ImagenPreparada
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServicioPropio(val servicio: Servicio, val fotos: List<FotoPortafolio>)

/** Foto de Portafolio en espera: no parece del servicio y la persona decide si la sube igual. */
data class FotoPortafolioDudosa(
    val servicioId: String,
    val imagen: ImagenPreparada,
    val etiquetas: List<EtiquetaFoto>,
    val mensaje: String
)

data class MisServiciosUi(
    val cargando: Boolean = false,
    val cargado: Boolean = false,
    val error: String? = null,
    val servicios: List<ServicioPropio> = emptyList(),
    /** `true` = "Recibiendo solicitudes" (perfiles_prestadores.disponible). */
    val recibeSolicitudes: Boolean = true,
    val subiendoFoto: Boolean = false,
    val fotoDudosa: FotoPortafolioDudosa? = null
) {
    val totalFotos: Int get() = servicios.sumOf { it.fotos.size }
}

/**
 * Panel, Mis servicios y Portafolio del prestador comparten estos datos. Se reinicia cuando cambia
 * la cuenta, para que un prestador nunca vea los servicios de otro.
 */
class MisServiciosViewModel(
    private val repositorio: PrestadorRepository,
    private val subirFotoCaso: SubirFotoPortafolioUseCase,
    private val sesion: SesionManager,
    private val conversor: ConversorWebp,
    private val etiquetador: EtiquetadorFotos,
    private val revisarFotoAdulta: RevisarFotoAdultaUseCase<Bitmap>
) : ViewModel() {

    private val _ui = MutableStateFlow(MisServiciosUi())
    val ui: StateFlow<MisServiciosUi> = _ui.asStateFlow()

    private val _mensajes = MutableSharedFlow<Aviso>(extraBufferCapacity = 8)
    val mensajes: SharedFlow<Aviso> = _mensajes.asSharedFlow()

    init {
        viewModelScope.launch {
            // La cuenta y su perfil de prestador: al pasar de contratante a prestador (misma cuenta) también se reinicia
            sesion.estado.map { estado -> (estado as? EstadoSesion.Autenticada)?.sesion?.let { it.usuario.id to it.perfilPrestadorId } }
                .distinctUntilChanged()
                .collect { _ui.value = MisServiciosUi() }
        }
    }

    private fun perfilId(): String? =
        (sesion.estado.value as? EstadoSesion.Autenticada)?.sesion?.perfilPrestadorId

    fun cargarSiHaceFalta() {
        if (!_ui.value.cargado && !_ui.value.cargando) cargar()
    }

    fun cargar() {
        val perfil = perfilId()
        if (perfil == null) {
            _ui.update { it.copy(cargado = true, error = "Todavía no tienes un perfil de prestador.") }
            return
        }
        _ui.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            try {
                coroutineScope {
                    val disponible = async { runCatching { repositorio.disponibilidad() }.getOrNull() }
                    val servicios = repositorio.misServicios(perfil)
                    val conFotos = servicios
                        .map { s -> async { ServicioPropio(s, runCatching { repositorio.fotosDe(s.id) }.getOrDefault(emptyList())) } }
                        .map { it.await() }
                    _ui.update {
                        it.copy(
                            cargando = false,
                            cargado = true,
                            servicios = conFotos,
                            recibeSolicitudes = disponible.await() ?: it.recibeSolicitudes
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(cargando = false, cargado = true, error = ApiErrorHandler.obtenerMensaje(e)) }
            }
        }
    }

    fun cambiarRecepcion(recibe: Boolean) {
        val antes = _ui.value.recibeSolicitudes
        _ui.update { it.copy(recibeSolicitudes = recibe) }
        viewModelScope.launch {
            try {
                _ui.update { it.copy(recibeSolicitudes = repositorio.cambiarDisponibilidad(recibe)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(recibeSolicitudes = antes) }
                _mensajes.tryEmit(Aviso.error(ApiErrorHandler.obtenerMensaje(e)))
            }
        }
    }

    fun pausarOReanudar(servicio: Servicio) {
        viewModelScope.launch {
            try {
                val nuevo = repositorio.cambiarDisponibilidadDelServicio(servicio.id, !servicio.disponible)
                reemplazar(nuevo)
                _mensajes.tryEmit(Aviso.exito(if (nuevo.disponible) "El servicio vuelve a recibir solicitudes." else "El servicio quedó pausado."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _mensajes.tryEmit(Aviso.error(MensajesPrestador.alGuardarServicio(e)))
            }
        }
    }

    fun eliminarServicio(id: String) {
        viewModelScope.launch {
            try {
                repositorio.eliminar(id)
                _ui.update { estado -> estado.copy(servicios = estado.servicios.filterNot { it.servicio.id == id }) }
                _mensajes.tryEmit(Aviso.exito("Servicio eliminado."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _mensajes.tryEmit(Aviso.error(MensajesPrestador.alGuardarServicio(e)))
            }
        }
    }

    fun eliminarFoto(servicioId: String, fotoId: String) {
        viewModelScope.launch {
            try {
                repositorio.eliminarFoto(fotoId)
                _ui.update { estado ->
                    estado.copy(servicios = estado.servicios.map {
                        if (it.servicio.id == servicioId) it.copy(fotos = it.fotos.filterNot { f -> f.id == fotoId }) else it
                    })
                }
                _mensajes.tryEmit(Aviso.exito("Quitaste la foto."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _mensajes.tryEmit(Aviso.error(MensajesPrestador.alGuardarServicio(e)))
            }
        }
    }

    /** Convierte la foto a WebP, la analiza con ML Kit y la sube al servicio elegido (desde Portafolio). */
    fun subirFoto(servicioId: String, uri: Uri, desdeCamara: Boolean) {
        val actual = _ui.value.servicios.firstOrNull { it.servicio.id == servicioId }
        if (actual != null && actual.fotos.size >= PrestadorRepository.MAX_FOTOS_POR_SERVICIO) {
            if (desdeCamara) conversor.borrarTemporal(uri)
            _mensajes.tryEmit(Aviso.error("Este servicio ya tiene ${PrestadorRepository.MAX_FOTOS_POR_SERVICIO} fotos, el máximo permitido."))
            return
        }
        _ui.update { it.copy(subiendoFoto = true) }
        viewModelScope.launch {
            try {
                val imagen = conversor.convertir(uri)
                // Primero el filtro para adultos: "Subirla igual" no lo salta, porque la foto dudosa ya lo pasó
                if (revisarFotoAdulta(imagen.paraEtiquetar, OrigenFoto.PORTAFOLIO) == ResultadoRevisionAdulta.Bloqueada) {
                    _ui.update { it.copy(subiendoFoto = false) }
                    _mensajes.tryEmit(Aviso.error(RevisarFotoAdultaUseCase.MENSAJE_BLOQUEADA))
                    return@launch
                }
                val etiquetas = etiquetador.etiquetar(imagen.paraEtiquetar)
                enviar(servicioId, imagen, etiquetas, forzar = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErrorFoto) {
                _ui.update { it.copy(subiendoFoto = false) }
                _mensajes.tryEmit(Aviso.error(e.message.orEmpty()))
            } catch (e: Exception) {
                _ui.update { it.copy(subiendoFoto = false) }
                _mensajes.tryEmit(Aviso.error(MensajesPrestador.alSubirFoto(e)))
            } finally {
                if (desdeCamara) conversor.borrarTemporal(uri)
            }
        }
    }

    /** "Subirla igual": sube la foto en espera sin volver a revisarla. */
    fun subirFotoDudosa() {
        val dudosa = _ui.value.fotoDudosa ?: return
        _ui.update { it.copy(fotoDudosa = null, subiendoFoto = true) }
        viewModelScope.launch {
            try {
                enviar(dudosa.servicioId, dudosa.imagen, dudosa.etiquetas, forzar = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(subiendoFoto = false) }
                _mensajes.tryEmit(Aviso.error(MensajesPrestador.alSubirFoto(e)))
            }
        }
    }

    /** "Elegir otra": se descarta la foto en espera (su archivo temporal ya se borró al convertirla). */
    fun descartarFotoDudosa() {
        _ui.update { it.copy(fotoDudosa = null) }
    }

    private suspend fun enviar(servicioId: String, imagen: ImagenPreparada, etiquetas: List<EtiquetaFoto>, forzar: Boolean) {
        val servicio = _ui.value.servicios.firstOrNull { it.servicio.id == servicioId }?.servicio
        val resultado = subirFotoCaso(
            servicioId, imagen.webp, etiquetas, servicio?.categoria, servicio?.titulo.orEmpty(), servicio?.descripcion.orEmpty(), forzar
        )
        val foto = when (resultado) {
            is ResultadoSubidaFoto.Rechazada -> {
                _ui.update { it.copy(subiendoFoto = false) }
                _mensajes.tryEmit(Aviso.error(resultado.mensaje))
                return
            }
            is ResultadoSubidaFoto.Dudosa -> {
                _ui.update { it.copy(subiendoFoto = false, fotoDudosa = FotoPortafolioDudosa(servicioId, imagen, etiquetas, resultado.mensaje)) }
                return
            }
            is ResultadoSubidaFoto.Subida -> resultado.foto
        }
        _ui.update { estado ->
            estado.copy(
                subiendoFoto = false,
                servicios = estado.servicios.map {
                    if (it.servicio.id == servicioId) it.copy(fotos = it.fotos + foto) else it
                }
            )
        }
        // Transparencia: se muestra lo que la IA vio en la foto
        val detectado = etiquetas.take(3).joinToString(", ") { ValidadorFotoOficio.nombrePara(it) }
        _mensajes.tryEmit(
            Aviso.exito(
                when {
                    etiquetas.isEmpty() -> "Foto agregada. ${ValidadorFotoOficio.NOTA_SIN_ANALISIS}"
                    detectado.isNotEmpty() -> "Foto agregada a tu portafolio. Detectamos: $detectado."
                    else -> "Foto agregada a tu portafolio."
                }
            )
        )
    }

    /** Llamado por el editor al crear, editar o borrar un servicio, para que las listas se actualicen. */
    fun invalidar() {
        _ui.update { it.copy(cargado = false) }
    }

    private fun reemplazar(servicio: Servicio) {
        _ui.update { estado ->
            estado.copy(servicios = estado.servicios.map {
                if (it.servicio.id == servicio.id) it.copy(servicio = servicio) else it
            })
        }
    }
}
