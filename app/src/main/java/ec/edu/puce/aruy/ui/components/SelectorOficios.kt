package ec.edu.puce.aruy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import ec.edu.puce.aruy.domain.model.CategoriaServicio
import ec.edu.puce.aruy.domain.validation.Oficios
import ec.edu.puce.aruy.ui.theme.Espacios

/** Los oficios elegidos (etiquetas en español, en orden) sobreviven a girar la pantalla o a que Android cierre la app. */
@Composable
fun rememberOficiosElegidos(): MutableState<List<String>> = rememberSaveable(
    saver = listSaver<MutableState<List<String>>, String>(
        save = { it.value.toList() },
        restore = { mutableStateOf(it) }
    )
) { mutableStateOf(emptyList()) }

/**
 * Elegir de 1 a 3 oficios: chips de selección múltiple con las categorías (menos "Otros") y un chip "Otro"
 * para escribir uno propio, que queda como un chip más y se puede quitar. El primero es el principal.
 * [elegidos] son las etiquetas en español, que es lo que se envía al servidor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorOficios(
    elegidos: List<String>,
    onCambio: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null
) {
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    var texto by rememberSaveable { mutableStateOf("") }
    var errorTexto by rememberSaveable { mutableStateOf<String?>(null) }
    var avisoMaximo by rememberSaveable { mutableStateOf(false) }

    val categorias = CategoriaServicio.entries.filter { it != CategoriaServicio.OTROS }
    val etiquetasConocidas = categorias.map { it.etiqueta }
    // Lo que la persona escribió a mano: lo elegido que no es una categoría
    val escritos = elegidos.filter { elegido -> etiquetasConocidas.none { it == elegido } }

    fun alternar(oficio: String) {
        avisoMaximo = false
        if (elegidos.any { it == oficio }) {
            onCambio(elegidos - oficio)
        } else if (elegidos.size >= Oficios.MAX) {
            avisoMaximo = true
        } else {
            onCambio(elegidos + oficio)
        }
    }

    fun agregarEscrito() {
        val mensaje = Oficios.errorDeEscrito(texto, elegidos)
        errorTexto = mensaje
        if (mensaje == null) {
            onCambio(elegidos + texto.trim().replace(Regex("\\s+"), " "))
            texto = ""
            avisoMaximo = false
            escribiendo = elegidos.size + 1 < Oficios.MAX
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacios.s)) {
        Text("¿Qué servicios ofreces?", style = MaterialTheme.typography.titleMedium)
        Text(
            "Elige hasta ${Oficios.MAX}. El primero que elijas es tu oficio principal. Llevas ${elegidos.size} de ${Oficios.MAX}.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Espacios.s),
            verticalArrangement = Arrangement.spacedBy(Espacios.s)
        ) {
            categorias.forEach { categoria ->
                AruyChip(
                    texto = categoria.etiqueta,
                    seleccionado = elegidos.any { it == categoria.etiqueta },
                    onClick = { alternar(categoria.etiqueta) }
                )
            }
            escritos.forEach { oficio ->
                AruyChip(
                    texto = oficio,
                    seleccionado = true,
                    onClick = { alternar(oficio) },
                    iconoFinal = Icons.Filled.Close,
                    modifier = Modifier.semantics { contentDescription = "$oficio. Toca para quitarlo" }
                )
            }
            AruyChip(
                texto = "Otro",
                seleccionado = escribiendo,
                onClick = { escribiendo = !escribiendo; errorTexto = null }
            )
        }
        if (escribiendo) {
            AruyCampo(
                valor = texto,
                onValor = { texto = it; errorTexto = null },
                etiqueta = "Escribe tu oficio",
                placeholder = "Arreglo de bicicletas",
                maxCaracteres = Oficios.LARGO_MAX,
                error = errorTexto,
                teclado = KeyboardOptions(imeAction = ImeAction.Done),
                acciones = KeyboardActions(onDone = { agregarEscrito() }),
                iconoFinal = {
                    IconButton(onClick = ::agregarEscrito) {
                        Icon(Icons.Filled.Add, contentDescription = "Agregar oficio", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
        val mensaje = error ?: if (avisoMaximo) "Puedes elegir hasta ${Oficios.MAX} oficios. Quita uno para cambiarlo." else null
        mensaje?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error) }
    }
}
