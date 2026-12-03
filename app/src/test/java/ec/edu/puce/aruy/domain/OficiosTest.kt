package ec.edu.puce.aruy.domain

import ec.edu.puce.aruy.domain.validation.Oficios
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OficiosTest {

    @Test
    fun limpiar_quita_vacios_repetidos_y_deja_hasta_tres() {
        val limpios = Oficios.limpiar(listOf(" Limpieza ", "", "x", "limpieza", "Cocina", "Arreglo  de bicicletas", "Costura"))
        assertEquals(listOf("Limpieza", "Cocina", "Arreglo de bicicletas"), limpios)
    }

    @Test
    fun sin_oficios_validos_se_pide_elegir_al_menos_uno() {
        assertEquals("Elige al menos un oficio", Oficios.validar(emptyList()))
        assertEquals("Elige al menos un oficio", Oficios.validar(listOf(" ", "a")))
        assertNull(Oficios.validar(listOf("Limpieza")))
    }

    @Test
    fun un_oficio_escrito_se_valida_antes_de_agregarlo() {
        assertNotNull(Oficios.errorDeEscrito("a", emptyList()))
        assertNotNull(Oficios.errorDeEscrito("limpieza", listOf("Limpieza")))
        assertNotNull(Oficios.errorDeEscrito("Bicicletas", listOf("a1", "b2", "c3")))
        assertNull(Oficios.errorDeEscrito("Bicicletas", listOf("Limpieza")))
    }
}
