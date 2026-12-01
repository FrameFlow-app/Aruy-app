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
}
