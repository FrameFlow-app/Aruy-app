package ec.edu.puce.aruy.domain.admin

import java.time.Duration
import java.time.Instant

/** "hace un momento", "hace 5 min", "hace 3 h", "hace 2 días"...: para decir cuándo pasó algo, a partir de un instante ISO. */
object TiempoTranscurrido {

    /** Vacío si la fecha falta o no se entiende. */
    fun hace(iso: String?, ahora: Instant = Instant.now()): String {
        val instante = iso?.takeIf { it.isNotBlank() }?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return ""
        val minutos = Duration.between(instante, ahora).toMinutes().coerceAtLeast(0)
        val horas = minutos / 60
        val dias = horas / 24
        return when {
            minutos < 1 -> "hace un momento"
            minutos < 60 -> "hace $minutos min"
            horas < 24 -> "hace $horas h"
            dias < 7 -> "hace ${plural(dias, "día", "días")}"
            dias < 30 -> "hace ${plural(dias / 7, "semana", "semanas")}"
            dias < 365 -> "hace ${plural(dias / 30, "mes", "meses")}"
            else -> "hace más de un año"
        }
    }

    private fun plural(n: Long, singular: String, plural: String) = "$n ${if (n == 1L) singular else plural}"
}
