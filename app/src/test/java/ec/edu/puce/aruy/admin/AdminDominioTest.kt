package ec.edu.puce.aruy.admin

import ec.edu.puce.aruy.domain.admin.FormatoAdmin
import ec.edu.puce.aruy.domain.admin.PoliticaAlertasAdmin
import ec.edu.puce.aruy.domain.admin.TiempoTranscurrido
import ec.edu.puce.aruy.domain.model.AlertaAdmin
import ec.edu.puce.aruy.domain.model.Medidor
import ec.edu.puce.aruy.domain.model.NivelAlerta
import ec.edu.puce.aruy.domain.model.NivelMedidor
import ec.edu.puce.aruy.domain.model.RegistroDia
import ec.edu.puce.aruy.domain.model.RolUsuario
import ec.edu.puce.aruy.ui.navigation.Destino
import ec.edu.puce.aruy.ui.navigation.RolNavegacion
import ec.edu.puce.aruy.ui.navigation.Rutas
import ec.edu.puce.aruy.ui.navigation.destinoDeClave
import ec.edu.puce.aruy.ui.navigation.destinoInicial
import ec.edu.puce.aruy.ui.navigation.itemsDeNavegacion
import ec.edu.puce.aruy.ui.navigation.rutaInicial
import ec.edu.puce.aruy.ui.navigation.rutaPermitida
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AdminDominioTest {

    // ---- Medidores ----

    @Test
    fun el_color_del_medidor_cambia_al_80_y_al_90() {
        assertEquals(NivelMedidor.NORMAL, NivelMedidor.de(79))
        assertEquals(NivelMedidor.AVISO, NivelMedidor.de(80))
        assertEquals(NivelMedidor.AVISO, NivelMedidor.de(89))
        assertEquals(NivelMedidor.CRITICO, NivelMedidor.de(90))
        assertEquals(NivelMedidor.CRITICO, NivelMedidor.de(100))
    }

    @Test
    fun el_texto_del_medidor_es_claro() {
        assertEquals("8,4 de 10 MB (84 %)", FormatoAdmin.uso(Medidor(8.4, 10.0, 84)))
        assertEquals("71,5 de 512 MB (14 %)", FormatoAdmin.uso(Medidor(71.5, 512.0, 14)))
    }

    // ---- Gráfico ----

    @Test
    fun la_descripcion_del_grafico_resume_el_total_y_el_mejor_dia() {
        val dias = listOf(RegistroDia("2026-12-01", 1), RegistroDia("2026-12-02", 0), RegistroDia("2026-12-03", 4))
        assertEquals(
            "Gráfico de barras: en los últimos 3 días se registraron 5 personas. El día con más registros fue el 3 dic, con 4.",
            FormatoAdmin.descripcionGrafico(dias)
        )
        assertTrue(FormatoAdmin.descripcionGrafico(emptyList()).contains("nadie se registró"))
        assertNull(FormatoAdmin.diaMaximo(listOf(RegistroDia("2026-12-01", 0))))
        assertEquals("3 dic", FormatoAdmin.fechaCorta("2026-12-03"))
        assertEquals("no-es-fecha", FormatoAdmin.fechaCorta("no-es-fecha"))
    }

    @Test
    fun los_roles_se_muestran_en_lenguaje_claro() {
        assertEquals("Contratante", FormatoAdmin.rol(RolUsuario.CONTRATANTE))
        assertEquals("Prestador", FormatoAdmin.rol(RolUsuario.PRESTADOR))
        assertEquals("Administrador", FormatoAdmin.rol(RolUsuario.ADMIN))
    }

    // ---- Tiempo ----

    @Test
    fun el_tiempo_transcurrido_se_dice_en_espanol() {
        val ahora = Instant.parse("2026-12-03T12:00:00Z")
        assertEquals("hace un momento", TiempoTranscurrido.hace("2026-12-03T11:59:40Z", ahora))
        assertEquals("hace 5 min", TiempoTranscurrido.hace("2026-12-03T11:55:00Z", ahora))
        assertEquals("hace 3 h", TiempoTranscurrido.hace("2026-12-03T09:00:00Z", ahora))
        assertEquals("hace 1 día", TiempoTranscurrido.hace("2026-12-02T11:00:00Z", ahora))
        assertEquals("hace 3 días", TiempoTranscurrido.hace("2026-11-30T12:00:00Z", ahora))
        assertEquals("hace 2 semanas", TiempoTranscurrido.hace("2026-11-19T12:00:00Z", ahora))
        assertEquals("hace 2 meses", TiempoTranscurrido.hace("2026-10-01T12:00:00Z", ahora))
        assertEquals("", TiempoTranscurrido.hace(null, ahora))
        assertEquals("", TiempoTranscurrido.hace("basura", ahora))
    }

    // ---- Aviso fuera de la app ----

    private fun alerta(recurso: String, nivel: NivelAlerta) = AlertaAdmin(nivel, recurso, "mensaje de $recurso")

    @Test
    fun la_primera_alerta_avisa_y_la_misma_no_se_repite() {
        val primera = PoliticaAlertasAdmin.decidir(listOf(alerta("base_datos", NivelAlerta.AVISO)), emptyMap())
        assertEquals(listOf("base_datos"), primera.aNotificar.map { it.recurso })
        assertEquals(mapOf("base_datos" to 1), primera.niveles)

        val repetida = PoliticaAlertasAdmin.decidir(listOf(alerta("base_datos", NivelAlerta.AVISO)), primera.niveles)
        assertTrue(repetida.aNotificar.isEmpty())
    }

    @Test
    fun avisa_otra_vez_solo_cuando_el_nivel_sube() {
        val critica = PoliticaAlertasAdmin.decidir(listOf(alerta("almacenamiento", NivelAlerta.CRITICO)), mapOf("almacenamiento" to 1))
        assertEquals(1, critica.aNotificar.size)
        assertEquals(mapOf("almacenamiento" to 2), critica.niveles)

        // si baja de crítico a aviso no se avisa, pero se recuerda el nivel actual
        val baja = PoliticaAlertasAdmin.decidir(listOf(alerta("almacenamiento", NivelAlerta.AVISO)), mapOf("almacenamiento" to 2))
        assertTrue(baja.aNotificar.isEmpty())
        assertEquals(mapOf("almacenamiento" to 1), baja.niveles)
    }

    @Test
    fun cuando_el_recurso_baja_del_80_su_nivel_se_reinicia_y_vuelve_a_avisar() {
        val sinAlertas = PoliticaAlertasAdmin.decidir(emptyList(), mapOf("base_datos" to 2, "servidor" to 1))
        assertTrue(sinAlertas.aNotificar.isEmpty())
        assertTrue(sinAlertas.niveles.isEmpty())

        val denuevo = PoliticaAlertasAdmin.decidir(listOf(alerta("base_datos", NivelAlerta.AVISO)), sinAlertas.niveles)
        assertEquals(1, denuevo.aNotificar.size)
    }

    @Test
    fun cada_recurso_va_por_separado() {
        val d = PoliticaAlertasAdmin.decidir(
            listOf(alerta("base_datos", NivelAlerta.AVISO), alerta("servidor", NivelAlerta.CRITICO)),
            mapOf("base_datos" to 1)
        )
        assertEquals(listOf("servidor"), d.aNotificar.map { it.recurso })
    }

    // ---- Navegación ----

    @Test
    fun el_administrador_empieza_en_monitoreo() {
        assertEquals(Rutas.MONITOREO, rutaInicial(RolNavegacion.ADMIN))
        assertEquals(Destino.Monitoreo, destinoInicial(RolNavegacion.ADMIN))
        assertEquals(Destino.Monitoreo, destinoDeClave(Rutas.MONITOREO))
        assertEquals(Rutas.INICIO, rutaInicial(RolNavegacion.CONTRATANTE))
        assertEquals(Rutas.PANEL, rutaInicial(RolNavegacion.PRESTADOR))
    }

    @Test
    fun el_administrador_ve_monitoreo_explorar_y_perfil() {
        assertEquals(listOf("Monitoreo", "Explorar", "Perfil"), itemsDeNavegacion(RolNavegacion.ADMIN).map { it.titulo })
        assertEquals(listOf(Rutas.MONITOREO, Rutas.INICIO, Rutas.PERFIL), itemsDeNavegacion(RolNavegacion.ADMIN).map { it.ruta })
    }

    @Test
    fun monitoreo_es_solo_del_administrador() {
        RolNavegacion.entries.forEach { rol ->
            assertEquals("monitoreo para $rol", rol == RolNavegacion.ADMIN, rutaPermitida(Rutas.MONITOREO, rol))
        }
    }

    @Test
    fun el_administrador_no_entra_a_lo_del_prestador_ni_a_las_solicitudes() {
        listOf(Rutas.PANEL, Rutas.MIS_SERVICIOS, Rutas.PORTAFOLIO, Rutas.EDITOR, Rutas.PRO, Rutas.SOLICITUDES, Rutas.CHAT, Rutas.OFRECER, Rutas.GUARDADOS)
            .forEach { assertFalse("$it no es del admin", rutaPermitida(it, RolNavegacion.ADMIN)) }
        listOf(Rutas.INICIO, Rutas.BUSCAR, Rutas.PERFIL, Rutas.SERVICIO, Rutas.PRESTADOR_PUBLICO, Rutas.EDITAR_PERFIL, Rutas.AJUSTES)
            .forEach { assertTrue("$it sí es del admin", rutaPermitida(it, RolNavegacion.ADMIN)) }
    }

    @Test
    fun las_rutas_de_los_otros_roles_siguen_igual() {
        assertTrue(rutaPermitida(Rutas.SOLICITUDES, RolNavegacion.CONTRATANTE))
        assertTrue(rutaPermitida(Rutas.SOLICITUDES, RolNavegacion.PRESTADOR))
        assertFalse(rutaPermitida(Rutas.SOLICITUDES, RolNavegacion.INVITADO))
        assertTrue(rutaPermitida(Rutas.PANEL, RolNavegacion.PRESTADOR))
        assertFalse(rutaPermitida(Rutas.PANEL, RolNavegacion.CONTRATANTE))
        assertTrue(rutaPermitida(Rutas.GUARDADOS, RolNavegacion.CONTRATANTE))
        assertTrue(rutaPermitida(Rutas.OFRECER, RolNavegacion.CONTRATANTE))
    }
}
