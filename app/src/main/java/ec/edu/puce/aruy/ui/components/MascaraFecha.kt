package ec.edu.puce.aruy.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Muestra los dígitos de una fecha como dd/mm/aaaa sin guardar las barras en el estado.
 * "25032000" se ve "25/03/2000"; el cursor y el borrado funcionan sobre los dígitos, así no se traban en las barras.
 */
class MascaraFecha : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val digitos = text.text.take(MAX_DIGITOS)
        val visible = buildString {
            digitos.forEachIndexed { indice, digito ->
                if (indice == 2 || indice == 4) append('/')
                append(digito)
            }
        }
        return TransformedText(AnnotatedString(visible), mapeo(digitos.length))
    }

    /** Equivalencia de posiciones entre los dígitos guardados y el texto con barras, en ambos sentidos. */
    internal fun mapeo(cantidadDigitos: Int): OffsetMapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            val o = offset.coerceIn(0, cantidadDigitos)
            val visible = when {
                o <= 2 -> o
                o <= 4 -> o + 1
                else -> o + 2
            }
            return visible.coerceIn(0, longitudVisible(cantidadDigitos))
        }

        override fun transformedToOriginal(offset: Int): Int {
            val t = offset.coerceIn(0, longitudVisible(cantidadDigitos))
            val original = when {
                t <= 2 -> t
                t <= 5 -> t - 1
                else -> t - 2
            }
            return original.coerceIn(0, cantidadDigitos)
        }
    }

    private fun longitudVisible(digitos: Int): Int =
        digitos + (if (digitos > 2) 1 else 0) + (if (digitos > 4) 1 else 0)

    companion object {
        const val MAX_DIGITOS = 8
    }
}
