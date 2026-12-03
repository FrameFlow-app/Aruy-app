package ec.edu.puce.aruy.data

import ec.edu.puce.aruy.data.remote.RetrofitClient
import ec.edu.puce.aruy.data.repository.AdminRepositoryImpl
import ec.edu.puce.aruy.data.repository.ErrorAdminException
import ec.edu.puce.aruy.domain.model.NivelAlerta
import ec.edu.puce.aruy.domain.model.NivelMedidor
import ec.edu.puce.aruy.domain.model.RolUsuario
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** El DTO del monitoreo llega en snake_case del servidor y debe quedar como modelos limpios, aun con datos faltantes. */
class AdminTest {

    private lateinit var servidor: MockWebServer
    private lateinit var repositorio: AdminRepositoryImpl

    private val resumenJson = """
        {"usuarios":{"total":4,"por_rol":{"prestador":1,"contratante":2,"admin":1},"nuevos_hoy":4,"nuevos_7d":4,"nuevos_30d":4,
          "activos_24h":3,"activos_7d":3,
          "registros_por_dia":[{"fecha":"2026-12-02","cantidad":0},{"fecha":"2026-12-03","cantidad":4}]},
         "uso":{"servicios_publicados":2,"fotos":5,"solicitudes_7d":3,"fotos_bloqueadas_30d":1},
         "recursos":{"base_datos":{"usado_mb":8.4,"limite_mb":10,"porcentaje":84},
                     "almacenamiento":null,
                     "servidor":{"memoria_mb":71.5,"limite_mb":512,"porcentaje":14,"encendido_horas":0},
                     "moderacion_activa":true},
         "alertas":[{"nivel":"aviso","recurso":"base_datos","mensaje":"La base de datos está al 84 % (8 de 10 MB)."},
                    {"nivel":"raro","recurso":"servidor","mensaje":"ignorada"}],
         "generado":"2026-12-03T23:29:36.317Z"}
    """.trimIndent()

    @Before
    fun preparar() {
        servidor = MockWebServer().apply { start() }
        val cliente = RetrofitClient({ "token" }, {}, servidor.url("/").toString())
        repositorio = AdminRepositoryImpl(cliente.adminApi)
    }

    @After
    fun terminar() = servidor.shutdown()

    @Test
    fun el_resumen_completo_se_mapea_al_modelo() = runBlocking {
        servidor.enqueue(MockResponse().setBody(resumenJson))

        val r = repositorio.resumen()

        assertEquals("/admin/resumen", servidor.takeRequest().path)
        assertEquals(4, r.usuarios.total)
        assertEquals(1, r.usuarios.prestadores)
        assertEquals(2, r.usuarios.contratantes)
        assertEquals(1, r.usuarios.administradores)
        assertEquals(3, r.usuarios.activos24h)
        assertEquals(listOf("2026-12-02" to 0, "2026-12-03" to 4), r.usuarios.registrosPorDia.map { it.fecha to it.cantidad })
        assertEquals(5, r.uso.fotos)
        assertEquals(1, r.uso.fotosBloqueadas30d)
        assertEquals(84, r.recursos.baseDatos!!.porcentaje)
        assertEquals(NivelMedidor.AVISO, r.recursos.baseDatos!!.nivel)
        assertNull(r.recursos.almacenamiento)
        assertEquals(14, r.recursos.servidor!!.porcentaje)
        assertTrue(r.recursos.moderacionActiva)
        // la alerta con un nivel que no conocemos se descarta; la buena queda tal cual
        assertEquals(1, r.alertas.size)
        assertEquals(NivelAlerta.AVISO, r.alertas.single().nivel)
        assertEquals("base_datos", r.alertas.single().recurso)
        assertEquals("La base de datos está al 84 % (8 de 10 MB).", r.alertas.single().mensaje)
        assertEquals("2026-12-03T23:29:36.317Z", r.generado)
    }

    @Test
    fun un_resumen_vacio_no_rompe_y_deja_todo_en_cero() = runBlocking {
        servidor.enqueue(MockResponse().setBody("{}"))

        val r = repositorio.resumen()

        assertEquals(0, r.usuarios.total)
        assertTrue(r.usuarios.registrosPorDia.isEmpty())
        assertEquals(0, r.uso.serviciosPublicados)
        assertNull(r.recursos.baseDatos)
        assertNull(r.recursos.almacenamiento)
        assertNull(r.recursos.servidor)
        assertFalse(r.recursos.moderacionActiva)
        assertTrue(r.alertas.isEmpty())
        assertNull(r.generado)
    }

    @Test
    fun si_falta_el_porcentaje_se_calcula_y_nunca_pasa_de_100() = runBlocking {
        servidor.enqueue(
            MockResponse().setBody(
                """{"recursos":{"base_datos":{"usado_mb":9.5,"limite_mb":10},"almacenamiento":{"usado_mb":12,"limite_mb":10,"porcentaje":120,"archivos":3}}}"""
            )
        )

        val r = repositorio.resumen()

        assertEquals(95, r.recursos.baseDatos!!.porcentaje)
        assertEquals(NivelMedidor.CRITICO, r.recursos.baseDatos!!.nivel)
        assertEquals(100, r.recursos.almacenamiento!!.porcentaje)
        assertEquals(3, r.recursos.almacenamiento!!.archivos)
    }

    @Test
    fun los_ultimos_registros_se_piden_con_limite_y_se_mapean() = runBlocking {
        servidor.enqueue(
            MockResponse().setBody(
                """[{"nombre":"Ana Mora","rol":"PRESTADOR","fecha_registro":"2026-12-01T10:00:00.000Z","ultimo_acceso":null},
                    {"nombre":null,"rol":"rol-raro","fecha_registro":null,"ultimo_acceso":"2026-12-03T09:00:00.000Z"}]"""
            )
        )

        val lista = repositorio.ultimosRegistros(20)

        assertEquals("/admin/usuarios?limite=20", servidor.takeRequest().path)
        assertEquals("Ana Mora", lista[0].nombre)
        assertEquals(RolUsuario.PRESTADOR, lista[0].rol)
        assertNull(lista[0].ultimoAcceso)
        assertEquals("Sin nombre", lista[1].nombre)
        assertEquals(RolUsuario.CONTRATANTE, lista[1].rol)
        assertNull(lista[1].fechaRegistro)
        assertNotNull(lista[1].ultimoAcceso)
    }

    @Test
    fun con_un_rol_que_no_es_admin_el_error_se_explica_en_espanol() = runBlocking {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"Solo administradores"}"""))
        try {
            repositorio.resumen()
            fail("Debía fallar con 403")
        } catch (e: ErrorAdminException) {
            assertEquals("No tienes permisos para realizar esta acción.", e.message)
        }
    }
}
