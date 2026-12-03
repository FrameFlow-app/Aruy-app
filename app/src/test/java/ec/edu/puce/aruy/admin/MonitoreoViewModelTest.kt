package ec.edu.puce.aruy.admin

import androidx.lifecycle.SavedStateHandle
import ec.edu.puce.aruy.data.repository.ErrorAdminException
import ec.edu.puce.aruy.domain.model.AlertaAdmin
import ec.edu.puce.aruy.domain.model.NivelAlerta
import ec.edu.puce.aruy.domain.model.RecursosApp
import ec.edu.puce.aruy.domain.model.ResumenAdmin
import ec.edu.puce.aruy.domain.model.ResumenUsuarios
import ec.edu.puce.aruy.domain.model.RolUsuario
import ec.edu.puce.aruy.domain.model.UsoApp
import ec.edu.puce.aruy.domain.model.UsuarioReciente
import ec.edu.puce.aruy.domain.repository.AdminRepository
import ec.edu.puce.aruy.ui.viewmodel.EstadoMonitoreo
import ec.edu.puce.aruy.ui.viewmodel.MonitoreoViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MonitoreoViewModelTest {

    private class RepositorioFalso : AdminRepository {
        var fallo: Exception? = null
        var fallaUltimos = false
        var llamadas = 0
        var total = 4

        override suspend fun resumen(): ResumenAdmin {
            llamadas++
            fallo?.let { throw it }
            return ResumenAdmin(
                usuarios = ResumenUsuarios(total, 1, 2, 1, 0, 0, 0, 0, 0, emptyList()),
                uso = UsoApp(0, 0, 0, 0),
                recursos = RecursosApp(null, null, null, true),
                alertas = listOf(AlertaAdmin(NivelAlerta.AVISO, "base_datos", "La base de datos está al 84 %.")),
                generado = null
            )
        }

        override suspend fun ultimosRegistros(limite: Int): List<UsuarioReciente> {
            if (fallaUltimos) throw ErrorAdminException("no")
            return listOf(UsuarioReciente("Ana", RolUsuario.PRESTADOR, null, null))
        }
    }

    private val repo = RepositorioFalso()

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun vm(estado: SavedStateHandle = SavedStateHandle(), hora: Long = 1_000L) =
        MonitoreoViewModel(repo, estado) { hora }

    @Test
    fun carga_y_queda_listo_con_el_resumen_y_los_ultimos_registros() {
        val vm = vm()
        val listo = vm.ui.value as EstadoMonitoreo.Listo
        assertEquals(4, listo.resumen.usuarios.total)
        assertEquals("Ana", listo.ultimos.single().nombre)
        assertEquals(1, listo.resumen.alertas.size)
    }

    @Test
    fun si_falla_muestra_el_mensaje_y_reintentar_recupera() {
        repo.fallo = ErrorAdminException("No se pudo conectar con el servidor.")
        val vm = vm()
        assertEquals(EstadoMonitoreo.Error("No se pudo conectar con el servidor."), vm.ui.value)
        assertNull(vm.actualizadoEn.value)

        repo.fallo = null
        vm.cargar()
        assertTrue(vm.ui.value is EstadoMonitoreo.Listo)
    }

    @Test
    fun si_fallan_solo_los_ultimos_registros_el_resumen_se_muestra_igual() {
        repo.fallaUltimos = true
        val listo = vm().ui.value as EstadoMonitoreo.Listo
        assertTrue(listo.ultimos.isEmpty())
    }

    @Test
    fun actualizar_conserva_lo_que_se_ve_y_cambia_los_numeros() {
        val vm = vm()
        repo.total = 9
        vm.actualizar()
        val listo = vm.ui.value as EstadoMonitoreo.Listo
        assertEquals(9, listo.resumen.usuarios.total)
        assertEquals(false, listo.actualizando)
        assertEquals(2, repo.llamadas)
    }

    @Test
    fun si_falla_al_actualizar_se_conserva_el_resumen_anterior_y_se_avisa() {
        val vm = vm()
        val avisos = mutableListOf<String>()
        val trabajo = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined).let { alcance ->
            alcance.launch { vm.mensajes.collect { avisos += it } }
        }
        repo.fallo = ErrorAdminException("Servidor lento.")
        vm.actualizar()
        trabajo.cancel()

        val listo = vm.ui.value as EstadoMonitoreo.Listo
        assertEquals(4, listo.resumen.usuarios.total)
        assertEquals(false, listo.actualizando)
        assertEquals(listOf("Servidor lento."), avisos)
    }

    @Test
    fun la_hora_de_la_ultima_actualizacion_se_guarda_y_se_restaura() {
        val estado = SavedStateHandle()
        val vm = vm(estado, hora = 5_000L)
        assertEquals(5_000L, vm.actualizadoEn.value)
        assertEquals(5_000L, estado.get<Long>("actualizado_en"))

        // Un ViewModel nuevo con el mismo estado (el proceso murió y volvió) ya conoce la hora
        repo.fallo = ErrorAdminException("sin red")
        val restaurado = vm(estado, hora = 9_000L)
        assertEquals(5_000L, restaurado.actualizadoEn.value)
    }
}
