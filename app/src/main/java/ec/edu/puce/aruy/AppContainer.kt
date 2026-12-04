package ec.edu.puce.aruy

import ec.edu.puce.aruy.ui.viewmodel.SolicitudesViewModel
import ec.edu.puce.aruy.ui.viewmodel.ChatViewModel
import ec.edu.puce.aruy.ui.viewmodel.RecuperarViewModel
import ec.edu.puce.aruy.data.repository.MensajeRepositoryImpl
import ec.edu.puce.aruy.data.repository.RecuperarRepositoryImpl
import ec.edu.puce.aruy.domain.repository.MensajeRepository
import ec.edu.puce.aruy.domain.repository.RecuperarRepository
import ec.edu.puce.aruy.domain.usecase.CompartirWhatsappUseCase
import ec.edu.puce.aruy.domain.usecase.EnviarMensajeUseCase
import ec.edu.puce.aruy.domain.usecase.ObtenerMensajesUseCase
import ec.edu.puce.aruy.domain.usecase.PedirCodigoUseCase
import ec.edu.puce.aruy.domain.usecase.RestablecerContrasenaUseCase
import ec.edu.puce.aruy.notificaciones.ProgramadorAvisos
import ec.edu.puce.aruy.notificaciones.NotificadorSolicitudes
import ec.edu.puce.aruy.notificaciones.AlertasAdminStore
import ec.edu.puce.aruy.notificaciones.AvisosSolicitudesStore
import ec.edu.puce.aruy.domain.usecase.ObtenerSolicitudesUseCase
import ec.edu.puce.aruy.domain.usecase.ObtenerResumenSolicitudesUseCase
import ec.edu.puce.aruy.domain.usecase.MarcarSolicitudesVistasUseCase
import ec.edu.puce.aruy.domain.usecase.EnviarSolicitudUseCase
import ec.edu.puce.aruy.domain.usecase.CambiarEstadoSolicitudUseCase
import ec.edu.puce.aruy.domain.repository.SolicitudRepository
import ec.edu.puce.aruy.data.solicitudes.ResumenSolicitudesStore
import ec.edu.puce.aruy.data.repository.SolicitudRepositoryImpl
import android.content.Context
import ec.edu.puce.aruy.data.local.AvisosVistosStore
import ec.edu.puce.aruy.data.repository.AvisosRepositoryImpl
import ec.edu.puce.aruy.domain.repository.AvisosRepository
import ec.edu.puce.aruy.domain.usecase.MarcarMantenimientoVistoUseCase
import ec.edu.puce.aruy.domain.usecase.ObtenerAvisosUseCase
import ec.edu.puce.aruy.domain.usecase.OmitirVersionUseCase
import androidx.lifecycle.ViewModelProvider
import ec.edu.puce.aruy.data.local.BorradorStore
import ec.edu.puce.aruy.data.local.DatabaseProvider
import ec.edu.puce.aruy.data.local.PreferenciasStore
import ec.edu.puce.aruy.data.red.ConexionRed
import ec.edu.puce.aruy.data.remote.RetrofitClient
import ec.edu.puce.aruy.data.repository.ActividadLocalRepository
import ec.edu.puce.aruy.data.repository.AuthRepositoryImpl
import ec.edu.puce.aruy.data.repository.CatalogoRepositoryImpl
import ec.edu.puce.aruy.data.repository.FavoritoRepository
import ec.edu.puce.aruy.data.repository.PerfilRepository
import ec.edu.puce.aruy.data.repository.PrestadorRepositoryImpl
import ec.edu.puce.aruy.data.repository.SuscripcionRepository
import ec.edu.puce.aruy.data.sesion.SesionManager
import ec.edu.puce.aruy.data.sesion.RenovadorSesion
import ec.edu.puce.aruy.data.sesion.SesionStore
import ec.edu.puce.aruy.domain.repository.AuthRepository
import ec.edu.puce.aruy.domain.repository.CatalogoRepository
import ec.edu.puce.aruy.domain.repository.FotoPerfilRepository
import ec.edu.puce.aruy.domain.repository.PrestadorRepository
import ec.edu.puce.aruy.domain.usecase.ActivarPerfilPrestadorUseCase
import ec.edu.puce.aruy.domain.usecase.IniciarSesionUseCase
import ec.edu.puce.aruy.domain.usecase.ObtenerCatalogoUseCase
import ec.edu.puce.aruy.domain.usecase.PublicarServicioUseCase
import ec.edu.puce.aruy.domain.usecase.QuitarFotoPerfilUseCase
import ec.edu.puce.aruy.domain.usecase.RegistrarCuentaUseCase
import ec.edu.puce.aruy.domain.usecase.SubirFotoPerfilUseCase
import ec.edu.puce.aruy.data.repository.AdminRepositoryImpl
import ec.edu.puce.aruy.domain.repository.AdminRepository
import ec.edu.puce.aruy.ui.viewmodel.MonitoreoViewModel
import ec.edu.puce.aruy.domain.usecase.SubirFotoPortafolioUseCase
import ec.edu.puce.aruy.domain.usecase.ValidarFotoServicioUseCase
import ec.edu.puce.aruy.ui.viewmodel.ActivarPrestadorViewModel
import ec.edu.puce.aruy.ui.viewmodel.ActividadLocalViewModel
import ec.edu.puce.aruy.ui.viewmodel.AjustesViewModel
import ec.edu.puce.aruy.ui.viewmodel.AruyProViewModel
import ec.edu.puce.aruy.ui.viewmodel.BajaCuentaViewModel
import ec.edu.puce.aruy.ui.viewmodel.EditarPerfilViewModel
import ec.edu.puce.aruy.ui.viewmodel.AuthViewModel
import ec.edu.puce.aruy.ui.viewmodel.BuscarViewModel
import ec.edu.puce.aruy.ui.viewmodel.CatalogoViewModel
import ec.edu.puce.aruy.ui.viewmodel.EditorServicioViewModel
import ec.edu.puce.aruy.ui.viewmodel.MisServiciosViewModel
import ec.edu.puce.aruy.ui.viewmodel.fabricaVm
import ec.edu.puce.aruy.ui.viewmodel.fabricaVmConEstado
import ec.edu.puce.aruy.util.ConversorWebp
import ec.edu.puce.aruy.util.EtiquetadorFotos
import ec.edu.puce.aruy.util.ClasificadorNsfwTflite
import ec.edu.puce.aruy.data.repository.ModeracionRepositoryImpl
import ec.edu.puce.aruy.domain.moderacion.ModeracionRepository
import ec.edu.puce.aruy.domain.moderacion.RevisarFotoAdultaUseCase
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Inyección de dependencias manual: crea una sola vez los repositorios y las fábricas de ViewModel.
 * Las demás fases agregan aquí sus repositorios (fotos, perfil...).
 */
class AppContainer(contexto: Context) {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database = DatabaseProvider.getDatabase(contexto.applicationContext)

    val preferencias = PreferenciasStore(contexto.applicationContext)

    val conexion = ConexionRed(contexto)

    val sesionManager = SesionManager(SesionStore(contexto.applicationContext), alcance)

    private val cliente = RetrofitClient(
        token = sesionManager::tokenActual,
        alExpirar = sesionManager::expirar
    )

    // Fotos: se convierten a WebP y se etiquetan con ML Kit en el teléfono antes de subirse
    val conversorWebp = ConversorWebp(contexto.applicationContext)
    val etiquetadorFotos = EtiquetadorFotos()
    val borradorStore = BorradorStore(contexto.applicationContext)

    // Filtro de fotos para adultos: corre en el teléfono (el servidor ya no revisa las fotos)
    val clasificadorNsfw = ClasificadorNsfwTflite(contexto.applicationContext)
    val moderacionRepository: ModeracionRepository = ModeracionRepositoryImpl(cliente.moderacionApi)
    val revisarFotoAdultaCaso = RevisarFotoAdultaUseCase<Bitmap>(
        clasificadorNsfw, moderacionRepository, alcance, registrar = { Log.w("Aruy", it) }
    )

    // Los ViewModels y los casos de uso solo conocen las interfaces del dominio; aquí se elige la implementación
    val renovadorSesion = RenovadorSesion(cliente.authApi, sesionManager)

    // Avisos del servidor: mantenimiento y versión nueva
    val avisosRepository: AvisosRepository = AvisosRepositoryImpl(cliente.avisosApi, AvisosVistosStore(contexto.applicationContext))
    val obtenerAvisosCaso = ObtenerAvisosUseCase(avisosRepository)
    val marcarMantenimientoVistoCaso = MarcarMantenimientoVistoUseCase(avisosRepository)
    val omitirVersionCaso = OmitirVersionUseCase(avisosRepository)

    // Solicitudes dentro de la app y sus avisos
    val solicitudRepository: SolicitudRepository = SolicitudRepositoryImpl(cliente.solicitudApi)
    val enviarSolicitudCaso = EnviarSolicitudUseCase(solicitudRepository)
    val obtenerSolicitudesCaso = ObtenerSolicitudesUseCase(solicitudRepository)
    val cambiarEstadoSolicitudCaso = CambiarEstadoSolicitudUseCase(solicitudRepository)
    val obtenerResumenSolicitudesCaso = ObtenerResumenSolicitudesUseCase(solicitudRepository)
    val marcarSolicitudesVistasCaso = MarcarSolicitudesVistasUseCase(solicitudRepository)
    val resumenSolicitudes = ResumenSolicitudesStore(obtenerResumenSolicitudesCaso)

    // Chat de cada solicitud
    val mensajeRepository: MensajeRepository = MensajeRepositoryImpl(cliente.solicitudApi)
    val obtenerMensajesCaso = ObtenerMensajesUseCase(mensajeRepository)
    val enviarMensajeCaso = EnviarMensajeUseCase(mensajeRepository)
    val compartirWhatsappCaso = CompartirWhatsappUseCase(mensajeRepository)

    // Olvidé mi contraseña
    val recuperarRepository: RecuperarRepository = RecuperarRepositoryImpl(cliente.authApi)
    val pedirCodigoCaso = PedirCodigoUseCase(recuperarRepository)
    val restablecerContrasenaCaso = RestablecerContrasenaUseCase(recuperarRepository)
    val recuperarViewModelFactory: ViewModelProvider.Factory =
        fabricaVmConEstado { estado -> RecuperarViewModel(pedirCodigoCaso, restablecerContrasenaCaso, estado) }

    fun chatViewModelFactory(solicitudId: String): ViewModelProvider.Factory = fabricaVm {
        ChatViewModel(solicitudId, obtenerSolicitudesCaso, obtenerMensajesCaso, enviarMensajeCaso, compartirWhatsappCaso)
    }
    val avisosSolicitudesStore = AvisosSolicitudesStore(contexto.applicationContext)
    val alertasAdminStore = AlertasAdminStore(contexto.applicationContext)
    val notificadorSolicitudes = NotificadorSolicitudes(contexto.applicationContext)
    val programadorAvisos = ProgramadorAvisos(contexto.applicationContext)

    val authRepository: AuthRepository = AuthRepositoryImpl(cliente.authApi, sesionManager)
    val prestadorRepository: PrestadorRepository = PrestadorRepositoryImpl(cliente.prestadorApi, cliente.servicioApi)
    val perfilRepository = PerfilRepository(cliente.usuarioApi, cliente.prestadorApi)
    val suscripcionRepository = SuscripcionRepository(cliente.suscripcionApi)
    val adminRepository: AdminRepository = AdminRepositoryImpl(cliente.adminApi)
    val catalogoRepository: CatalogoRepository =
        CatalogoRepositoryImpl(cliente.servicioApi, cliente.perfilApi, cliente.calificacionApi, database.servicioCacheDao())
    val favoritoRepository = FavoritoRepository(database.favoritoDao())
    val actividadLocalRepository = ActividadLocalRepository(
        database.bloqueadoDao(), database.contactoDao(), database.reporteDao(), database.vistoDao()
    )

    // Casos de uso: cada intención de la persona vive en su propia clase, con sus reglas de negocio
    val iniciarSesionCaso = IniciarSesionUseCase(authRepository)
    val registrarCuentaCaso = RegistrarCuentaUseCase(authRepository)
    val activarPerfilPrestadorCaso = ActivarPerfilPrestadorUseCase(authRepository)
    val fotoPerfilRepository: FotoPerfilRepository = perfilRepository
    val subirFotoPerfilCaso = SubirFotoPerfilUseCase(fotoPerfilRepository)
    val quitarFotoPerfilCaso = QuitarFotoPerfilUseCase(fotoPerfilRepository)
    val obtenerCatalogoCaso = ObtenerCatalogoUseCase(catalogoRepository)
    val validarFotoCaso = ValidarFotoServicioUseCase()
    val publicarServicioCaso = PublicarServicioUseCase(prestadorRepository)
    val subirFotoCaso = SubirFotoPortafolioUseCase(prestadorRepository, validarFotoCaso)

    val authViewModelFactory = AuthViewModel.fabrica(authRepository, iniciarSesionCaso, registrarCuentaCaso, conversorWebp, subirFotoPerfilCaso, sesionManager, revisarFotoAdultaCaso)
    val catalogoViewModelFactory: ViewModelProvider.Factory =
        fabricaVmConEstado { estado -> CatalogoViewModel(catalogoRepository, obtenerCatalogoCaso, actividadLocalRepository, sesionManager, estado) }
    val buscarViewModelFactory: ViewModelProvider.Factory = fabricaVmConEstado { estado -> BuscarViewModel(estado) }
    val solicitudesViewModelFactory: ViewModelProvider.Factory = fabricaVm {
        SolicitudesViewModel(obtenerSolicitudesCaso, cambiarEstadoSolicitudCaso, marcarSolicitudesVistasCaso, resumenSolicitudes, sesionManager)
    }
    val activarPrestadorViewModelFactory: ViewModelProvider.Factory =
        fabricaVm { ActivarPrestadorViewModel(activarPerfilPrestadorCaso) }
    val misServiciosViewModelFactory: ViewModelProvider.Factory =
        fabricaVm { MisServiciosViewModel(prestadorRepository, subirFotoCaso, sesionManager, conversorWebp, etiquetadorFotos, revisarFotoAdultaCaso) }

    val editarPerfilViewModelFactory: ViewModelProvider.Factory =
        fabricaVm { EditarPerfilViewModel(perfilRepository, sesionManager, conversorWebp, revisarFotoAdultaCaso) }
    val bajaCuentaViewModelFactory: ViewModelProvider.Factory =
        fabricaVm {
            BajaCuentaViewModel(perfilRepository, sesionManager) { usuarioId ->
                favoritoRepository.borrarTodos(usuarioId)
                actividadLocalRepository.borrarTodo(usuarioId)
                borradorStore.borrar(usuarioId)
            }
        }
    val monitoreoViewModelFactory: ViewModelProvider.Factory =
        fabricaVmConEstado { estado -> MonitoreoViewModel(adminRepository, estado) }
    val aruyProViewModelFactory: ViewModelProvider.Factory = fabricaVm { AruyProViewModel(suscripcionRepository) }
    val ajustesViewModelFactory: ViewModelProvider.Factory = fabricaVm { AjustesViewModel(preferencias) }

    fun editorViewModelFactory(servicioId: String?): ViewModelProvider.Factory = fabricaVm {
        EditorServicioViewModel(
            servicioId, prestadorRepository, publicarServicioCaso, validarFotoCaso, sesionManager, conversorWebp, etiquetadorFotos, borradorStore, revisarFotoAdultaCaso
        )
    }
    val actividadLocalViewModelFactory: ViewModelProvider.Factory =
        fabricaVm { ActividadLocalViewModel(favoritoRepository, actividadLocalRepository, sesionManager) }

    init {
        // Lee la sesión guardada; hasta entonces el estado es "Cargando" y se ve el splash
        // y, si al token le quedan pocos días, se renueva solo
        alcance.launch {
            sesionManager.cargar()
            renovadorSesion.renovarSiHaceFalta()
        }
        // Despierta el servidor gratuito mientras se ve el splash (se duerme tras 15 min sin uso)
        alcance.launch { cliente.despertarServidor() }
    }
}
