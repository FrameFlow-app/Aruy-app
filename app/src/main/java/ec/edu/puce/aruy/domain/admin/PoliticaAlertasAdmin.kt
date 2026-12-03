package ec.edu.puce.aruy.domain.admin

import ec.edu.puce.aruy.domain.model.AlertaAdmin

/**
 * Decide cuándo avisar al administrador fuera de la app. Por cada recurso se recuerda el nivel más alto ya avisado
 * (aviso = 1, crítico = 2): solo se vuelve a avisar si el nivel SUBE. Cuando un recurso ya no tiene alerta
 * (bajó del 80 %), su nivel se olvida y una nueva subida volverá a avisar.
 */
object PoliticaAlertasAdmin {

    data class Decision(
        /** Alertas por las que hay que lanzar una notificación ahora. */
        val aNotificar: List<AlertaAdmin>,
        /** Niveles que hay que guardar para la próxima vez (recurso -> 1 o 2). Los recursos sin alerta no aparecen. */
        val niveles: Map<String, Int>
    )

    fun decidir(alertas: List<AlertaAdmin>, ultimosNiveles: Map<String, Int>): Decision {
        // Si hubiera dos alertas del mismo recurso, cuenta la más grave
        val actuales = alertas.groupBy { it.recurso }.mapValues { (_, lista) -> lista.maxBy { it.nivel.peso } }
        val aNotificar = actuales.values.filter { it.nivel.peso > (ultimosNiveles[it.recurso] ?: 0) }
        return Decision(aNotificar, actuales.mapValues { it.value.nivel.peso })
    }

    /** Clave estable de la notificación de cada recurso: un aviso nuevo del mismo recurso reemplaza al anterior. */
    fun claveDe(recurso: String): Int = when (recurso) {
        "base_datos" -> 1
        "almacenamiento" -> 2
        "servidor" -> 3
        "moderacion" -> 4
        else -> 5
    }
}
