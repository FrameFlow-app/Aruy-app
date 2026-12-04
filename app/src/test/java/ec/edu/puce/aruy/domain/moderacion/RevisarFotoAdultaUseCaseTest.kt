package ec.edu.puce.aruy.domain.moderacion

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RevisarFotoAdultaUseCaseTest {

    private class ClasificadorFalso(private val resultado: () -> PuntajesContenido?) : ClasificadorContenido<String> {
        override suspend fun clasificar(imagen: String) = resultado()
    }

    private class ModeracionFalsa(private val falla: Boolean = false) : ModeracionRepository {
        val avisos = mutableListOf<OrigenFoto>()
        override suspend fun avisarBloqueo(origen: OrigenFoto) {
            avisos += origen
            if (falla) throw java.io.IOException("sin red")
        }
    }

    private val adulta = PuntajesContenido(0f, 0.1f, 0.1f, 0.7f, 0.1f)
    private val normal = PuntajesContenido(0.1f, 0f, 0.85f, 0.02f, 0.03f)

    private fun TestScope.caso(
        moderacion: ModeracionFalsa,
        registro: MutableList<String> = mutableListOf(),
        clasificar: () -> PuntajesContenido?
    ) = RevisarFotoAdultaUseCase(ClasificadorFalso(clasificar), moderacion, CoroutineScope(StandardTestDispatcher(testScheduler)), registro::add)

    @Test
    fun una_foto_adulta_se_bloquea_y_avisa_el_origen_en_segundo_plano() = runTest {
        val moderacion = ModeracionFalsa()
        val caso = caso(moderacion) { adulta }

        assertEquals(ResultadoRevisionAdulta.Bloqueada, caso("foto", OrigenFoto.PORTAFOLIO))
        // el aviso va aparte: todavía no corrió cuando el caso de uso ya respondió
        assertTrue(moderacion.avisos.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf(OrigenFoto.PORTAFOLIO), moderacion.avisos)
    }

    @Test
    fun una_foto_normal_se_permite_y_no_avisa() = runTest {
        val moderacion = ModeracionFalsa()
        val caso = caso(moderacion) { normal }

        assertEquals(ResultadoRevisionAdulta.Permitida, caso("foto", OrigenFoto.SERVICIO))
        advanceUntilIdle()
        assertTrue(moderacion.avisos.isEmpty())
    }

    @Test
    fun si_el_modelo_falla_la_foto_se_acepta_sin_revisar_y_queda_en_el_registro() = runTest {
        val moderacion = ModeracionFalsa()
        val registro = mutableListOf<String>()
        val caso = caso(moderacion, registro) { null }

        assertEquals(ResultadoRevisionAdulta.SinRevisar, caso("foto", OrigenFoto.PERFIL))
        assertEquals(1, registro.size)
        advanceUntilIdle()
        assertTrue(moderacion.avisos.isEmpty())
    }

    @Test
    fun si_el_clasificador_lanza_un_error_tambien_queda_sin_revisar() = runTest {
        val caso = caso(ModeracionFalsa()) { throw IllegalStateException("modelo roto") }

        assertEquals(ResultadoRevisionAdulta.SinRevisar, caso("foto", OrigenFoto.REGISTRO))
    }

    @Test
    fun si_el_aviso_al_servidor_falla_la_foto_igual_queda_bloqueada() = runTest {
        val moderacion = ModeracionFalsa(falla = true)
        val caso = caso(moderacion) { adulta }

        assertEquals(ResultadoRevisionAdulta.Bloqueada, caso("foto", OrigenFoto.REGISTRO))
        advanceUntilIdle()
        assertEquals(listOf(OrigenFoto.REGISTRO), moderacion.avisos)
    }

    @Test
    fun las_claves_de_origen_son_las_que_espera_el_servidor() {
        assertEquals(listOf("servicio", "portafolio", "perfil", "registro"), OrigenFoto.entries.map { it.clave })
    }
}
