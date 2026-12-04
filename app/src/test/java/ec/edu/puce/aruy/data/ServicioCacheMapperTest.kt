package ec.edu.puce.aruy.data

import ec.edu.puce.aruy.data.mapper.toCache
import ec.edu.puce.aruy.data.mapper.toDomain
import ec.edu.puce.aruy.domain.model.CategoriaServicio
import ec.edu.puce.aruy.domain.model.PrestadorPublico
import ec.edu.puce.aruy.domain.model.Servicio
import ec.edu.puce.aruy.domain.model.ServicioConPrestador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La copia local del catálogo (Room) no debe perder ni cambiar ningún dato al guardar y leer. */
class ServicioCacheMapperTest {

    private val servicio = Servicio("s1", "p1", "Arreglo de tubería", "Detalle", CategoriaServicio.PLOMERIA, 25.0, true)

    private val prestador = PrestadorPublico(
        id = "p1", usuarioId = "u1", nombre = "Ana", telefono = "0991234567", fotoPerfil = null,
        verificado = true, oficio = "Plomería", descripcion = null, zona = "Norte",
        aniosExperiencia = 3, disponible = true, promedio = 4.5, totalCalificaciones = 8
    )

    @Test
    fun ida_y_vuelta_conserva_servicio_y_prestador() {
        val original = ServicioConPrestador(servicio, prestador)
        assertEquals(original, original.toCache().toDomain())
    }

    @Test
    fun servicio_sin_prestador_vuelve_sin_prestador() {
        val vuelta = ServicioConPrestador(servicio, null).toCache().toDomain()
        assertNull(vuelta.prestador)
        assertEquals(servicio, vuelta.servicio)
    }

    @Test
    fun categoria_desconocida_se_lee_como_otros() {
        val fila = ServicioConPrestador(servicio, null).toCache().copy(categoria = "NO_EXISTE")
        assertEquals(CategoriaServicio.OTROS, fila.toDomain().servicio.categoria)
    }

    @Test
    fun ida_y_vuelta_conserva_el_texto_de_otros_y_todos_los_oficios() {
        val otro = Servicio("s2", "p1", "Bicis", "Detalle", CategoriaServicio.OTROS, null, true, "Arreglo de bicicletas")
        val varios = prestador.copy(oficio = "Limpieza", oficios = listOf("Limpieza", "Cocina", "Arreglo de bicicletas"))
        val original = ServicioConPrestador(otro, varios)
        val fila = original.toCache()
        assertEquals("Arreglo de bicicletas", fila.categoriaOtro)
        assertEquals(original, fila.toDomain())
    }

    @Test
    fun una_fila_vieja_sin_oficios_usa_el_oficio_principal() {
        val fila = ServicioConPrestador(servicio, prestador).toCache().copy(prestadorOficios = null)
        assertEquals(listOf("Plomería"), fila.toDomain().prestador!!.oficios)
    }
}
