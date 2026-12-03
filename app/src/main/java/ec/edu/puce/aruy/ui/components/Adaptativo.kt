package ec.edu.puce.aruy.ui.components

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.compositionLocalOf

/** Clase de ancho de la ventana actual (compacta, media o expandida). Se calcula una vez en MainActivity. */
val LocalAnchoVentana = compositionLocalOf { WindowWidthSizeClass.Compact }

/** Tarjetas por fila en las cuadrículas: 2 en teléfono, 3 en tableta pequeña y 4 en pantallas grandes. */
fun columnasDeTarjetas(ancho: WindowWidthSizeClass): Int = when (ancho) {
    WindowWidthSizeClass.Compact -> 2
    WindowWidthSizeClass.Medium -> 3
    else -> 4
}

/** Columnas de la lista de resultados de Buscar: 1 en teléfono, 2 cuando hay más espacio. */
fun columnasDeLista(ancho: WindowWidthSizeClass): Int = if (ancho == WindowWidthSizeClass.Compact) 1 else 2
