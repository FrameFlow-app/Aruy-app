package ec.edu.puce.aruy.ui.components

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private const val EDAD_MINIMA = 18

/** El DatePicker de Material 3 trabaja en milisegundos UTC a medianoche: se convierte siempre con UTC. */
private fun LocalDate.aMillisUtc(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.aFechaUtc(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Calendario para elegir la fecha de nacimiento. Solo deja elegir hasta hoy menos 18 años.
 * [digitosActuales] son los 8 dígitos ddmmaaaa ya escritos (o menos); al elegir, [onElegida] recibe los 8 dígitos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorFechaNacimiento(
    digitosActuales: String,
    onElegida: (String) -> Unit,
    onCerrar: () -> Unit
) {
    val limite = LocalDate.now().minusYears(EDAD_MINIMA.toLong())
    val limiteMillis = limite.aMillisUtc()
    val inicial = digitosActuales.takeIf { it.length == MascaraFecha.MAX_DIGITOS }?.let {
        runCatching {
            LocalDate.of(it.substring(4).toInt(), it.substring(2, 4).toInt(), it.substring(0, 2).toInt())
        }.getOrNull()
    }?.takeIf { !it.isAfter(limite) }

    val estado = rememberDatePickerState(
        initialSelectedDateMillis = inicial?.aMillisUtc(),
        initialDisplayedMonthMillis = (inicial ?: limite).aMillisUtc(),
        yearRange = 1900..limite.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= limiteMillis
            override fun isSelectableYear(year: Int): Boolean = year <= limite.year
        }
    )

    DatePickerDialog(
        onDismissRequest = onCerrar,
        confirmButton = {
            TextButton(
                onClick = {
                    estado.selectedDateMillis?.aFechaUtc()?.let { fecha ->
                        onElegida("%02d%02d%04d".format(fecha.dayOfMonth, fecha.monthValue, fecha.year))
                    }
                    onCerrar()
                },
                enabled = estado.selectedDateMillis != null
            ) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    ) {
        DatePicker(state = estado)
    }
}
