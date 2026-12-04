package ec.edu.puce.aruy.domain.admin

import ec.edu.puce.aruy.domain.model.Medidor
import ec.edu.puce.aruy.domain.model.NivelMedidor
import ec.edu.puce.aruy.domain.model.RegistroDia
import ec.edu.puce.aruy.domain.model.RolUsuario
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Textos del monitoreo en lenguaje claro, pensados para quien no es técnico. */
object FormatoAdmin {

    private val ES_EC: Locale = Locale.forLanguageTag("es-EC")
    private val SIMBOLOS = DecimalFormatSymbols(ES_EC)

    /** "8,4" o "10": sin decimales cuando el número es redondo. */
    fun mb(valor: Double): String =
        DecimalFormat(if (valor % 1.0 == 0.0) "#,##0" else "#,##0.#", SIMBOLOS).format(valor)

    /** "8,4 de 10 MB (84 %)". */
    fun uso(medidor: Medidor): String = "${mb(medidor.usadoMb)} de ${mb(medidor.limiteMb)} MB (${medidor.porcentaje} %)"

    /** Lo que significa el color del medidor, para que no dependa solo del color. */
    fun estado(nivel: NivelMedidor): String = when (nivel) {
        NivelMedidor.NORMAL -> "Va bien"
        NivelMedidor.AVISO -> "Conviene revisarlo pronto"
        NivelMedidor.CRITICO -> "Casi lleno: hay que actuar"
    }

    fun rol(rol: RolUsuario): String = when (rol) {
        RolUsuario.CONTRATANTE -> "Contratante"
        RolUsuario.PRESTADOR -> "Prestador"
        RolUsuario.ADMIN -> "Administrador"
    }

    /** "3 dic" a partir de "2026-12-03"; si no se entiende, el texto tal cual. */
    fun fechaCorta(iso: String): String =
        runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM", ES_EC)).replace(".", "") }.getOrDefault(iso)

    /** El día con más registros, o null si nadie se registró. */
    fun diaMaximo(dias: List<RegistroDia>): RegistroDia? = dias.maxByOrNull { it.cantidad }?.takeIf { it.cantidad > 0 }

    /** Resumen del gráfico para quien usa lector de pantalla. */
    fun descripcionGrafico(dias: List<RegistroDia>): String {
        val total = dias.sumOf { it.cantidad }
        if (dias.isEmpty() || total == 0) return "Gráfico de barras: nadie se registró en los últimos ${dias.size.coerceAtLeast(30)} días."
        val maximo = diaMaximo(dias)!!
        val personas = if (total == 1) "1 persona" else "$total personas"
        return "Gráfico de barras: en los últimos ${dias.size} días se registraron $personas. " +
            "El día con más registros fue el ${fechaCorta(maximo.fecha)}, con ${maximo.cantidad}."
    }
}
