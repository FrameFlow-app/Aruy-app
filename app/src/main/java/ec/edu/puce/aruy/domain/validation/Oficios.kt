package ec.edu.puce.aruy.domain.validation

/** Reglas de los oficios de un prestador: de 1 a 3, cada uno de 2 a 60 caracteres y sin repetidos. */
object Oficios {
    const val MIN = 1
    const val MAX = 3
    const val LARGO_MIN = 2
    const val LARGO_MAX = 60
    const val ERROR_NINGUNO = "Elige al menos un oficio"

    private val ESPACIOS = Regex("[ \\t]+")

    /** Quita espacios sobrantes, vacíos y repetidos (sin importar mayúsculas), y se queda con los primeros [MAX]. */
    fun limpiar(oficios: List<String>): List<String> =
        oficios.map { it.trim().replace(ESPACIOS, " ").take(LARGO_MAX) }
            .filter { it.length >= LARGO_MIN }
            .distinctBy { it.lowercase() }
            .take(MAX)

    fun validar(oficios: List<String>): String? =
        if (limpiar(oficios).size >= MIN) null else ERROR_NINGUNO

    /** Error de un oficio escrito a mano, o null si se puede agregar a [actuales]. */
    fun errorDeEscrito(texto: String, actuales: List<String>): String? {
        val limpio = texto.trim().replace(ESPACIOS, " ")
        return when {
            limpio.length < LARGO_MIN -> "Escribe al menos $LARGO_MIN letras."
            actuales.any { it.equals(limpio, ignoreCase = true) } -> "Ya elegiste ese oficio."
            actuales.size >= MAX -> "Puedes elegir hasta $MAX oficios."
            else -> null
        }
    }
}
