package ec.edu.puce.aruy.ui.screen.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ec.edu.puce.aruy.domain.admin.FormatoAdmin
import ec.edu.puce.aruy.domain.admin.TiempoTranscurrido
import ec.edu.puce.aruy.domain.model.AlertaAdmin
import ec.edu.puce.aruy.domain.model.Medidor
import ec.edu.puce.aruy.domain.model.NivelAlerta
import ec.edu.puce.aruy.domain.model.NivelMedidor
import ec.edu.puce.aruy.domain.model.RegistroDia
import ec.edu.puce.aruy.domain.model.ResumenAdmin
import ec.edu.puce.aruy.domain.model.UsuarioReciente
import ec.edu.puce.aruy.ui.components.AccionesCuenta
import ec.edu.puce.aruy.ui.components.AruyAvatar
import ec.edu.puce.aruy.ui.components.AruyTarjeta
import ec.edu.puce.aruy.ui.components.AvisoHost
import ec.edu.puce.aruy.ui.components.EncabezadoSaludo
import ec.edu.puce.aruy.ui.components.EstadoCargando
import ec.edu.puce.aruy.ui.components.EstadoVacio
import ec.edu.puce.aruy.ui.components.LocalAnchoVentana
import ec.edu.puce.aruy.ui.components.MenuCuenta
import ec.edu.puce.aruy.ui.components.Pastilla
import ec.edu.puce.aruy.ui.components.TipoTarjeta
import ec.edu.puce.aruy.ui.components.TituloSeccion
import ec.edu.puce.aruy.ui.components.avisar
import ec.edu.puce.aruy.ui.components.tituloDeError
import ec.edu.puce.aruy.ui.theme.Espacios
import ec.edu.puce.aruy.ui.viewmodel.EstadoMonitoreo
import ec.edu.puce.aruy.ui.viewmodel.MonitoreoViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Ancho máximo del contenido: en tabletas el monitoreo no se estira de borde a borde. */
private val AnchoMaximo = 880.dp

/**
 * Monitoreo del administrador: cómo va Aruy hoy, en palabras claras. Primero lo que pide atención (alertas),
 * luego las cifras, el gráfico de registros, el espacio que queda y las últimas personas que se unieron.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonitoreoScreen(
    viewModel: MonitoreoViewModel,
    nombre: String,
    fotoUrl: String? = null,
    cuenta: AccionesCuenta? = null
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val actualizadoEn by viewModel.actualizadoEn.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuAbierto by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.mensajes.collect { snackbar.avisar(it) } }

    Box(Modifier.fillMaxSize()) {
        when (val estado = ui) {
            EstadoMonitoreo.Cargando -> EstadoCargando("Preparando el resumen…")
            is EstadoMonitoreo.Error -> EstadoVacio(
                titulo = tituloDeError(estado.mensaje, "No pudimos cargar el resumen"),
                texto = estado.mensaje,
                icono = Icons.Filled.CloudOff,
                textoBoton = "Reintentar",
                onBoton = viewModel::cargar
            )
            is EstadoMonitoreo.Listo -> PullToRefreshBox(
                isRefreshing = estado.actualizando,
                onRefresh = viewModel::actualizar,
                modifier = Modifier.fillMaxSize()
            ) {
                Contenido(
                    resumen = estado.resumen,
                    ultimos = estado.ultimos,
                    nombre = nombre,
                    fotoUrl = fotoUrl,
                    actualizadoEn = actualizadoEn,
                    actualizando = estado.actualizando,
                    onAvatar = cuenta?.let { { menuAbierto = true } },
                    onActualizar = viewModel::actualizar
                )
            }
        }
        AvisoHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (menuAbierto && cuenta != null) {
        MenuCuenta(nombreCompleto = nombre.trim(), fotoUrl = fotoUrl, acciones = cuenta, onCerrar = { menuAbierto = false })
    }
}

@Composable
private fun Contenido(
    resumen: ResumenAdmin,
    ultimos: List<UsuarioReciente>,
    nombre: String,
    fotoUrl: String?,
    actualizadoEn: Long?,
    actualizando: Boolean,
    onAvatar: (() -> Unit)?,
    onActualizar: () -> Unit
) {
    val dosColumnas = LocalAnchoVentana.current != WindowWidthSizeClass.Compact
    val usuarios = resumen.usuarios

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = AnchoMaximo),
            contentPadding = PaddingValues(start = Espacios.l, end = Espacios.l, top = Espacios.l, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(Espacios.l)
        ) {
            item {
                EncabezadoSaludo(
                    nombre = nombre.trim().substringBefore(' '),
                    fotoUrl = fotoUrl,
                    onAvatar = onAvatar,
                    subtitulo = buildString {
                        append("Así va Aruy hoy")
                        textoHora(actualizadoEn)?.let { append("\nActualizado a las $it") }
                    },
                    accion = {
                        IconButton(onClick = onActualizar, enabled = !actualizando) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Actualizar el resumen")
                        }
                    },
                    modifier = Modifier.semantics { heading() }
                )
            }

            // Lo primero: lo que pide atención
            if (resumen.alertas.isEmpty()) {
                item { TodoEnOrden() }
            } else {
                items(resumen.alertas, key = { "${it.recurso}-${it.nivel}-${it.mensaje}" }) { TarjetaAlerta(it) }
            }

            item { TituloSeccion("Personas en Aruy") }
            item {
                EnColumnas(
                    dosColumnas,
                    listOf<@Composable (Modifier) -> Unit>(
                        { Cifra(usuarios.total, "Personas registradas", it) },
                        { Cifra(usuarios.nuevos7d, "Nuevas esta semana", it) },
                        { Cifra(usuarios.activos24h, "Usaron la app hoy", it) }
                    )
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Espacios.s), modifier = Modifier.fillMaxWidth()) {
                    Pastilla("Contratantes: ${usuarios.contratantes}")
                    Pastilla("Prestadores: ${usuarios.prestadores}")
                    if (usuarios.administradores > 0) Pastilla("Administradores: ${usuarios.administradores}")
                }
            }

            item { GraficoRegistros(usuarios.registrosPorDia) }

            item { TituloSeccion("Espacio usado") }
            item {
                EnColumnas(
                    dosColumnas,
                    listOf<@Composable (Modifier) -> Unit>(
                        { MedidorEspacio("Base de datos", resumen.recursos.baseDatos, it) },
                        { MedidorEspacio("Fotos", resumen.recursos.almacenamiento, it) },
                        { MedidorEspacio("Memoria del servidor", resumen.recursos.servidor, it) }
                    )
                )
            }

            item { TituloSeccion("Uso de Aruy") }
            item { UsoDeLaApp(resumen) }

            item { TituloSeccion("Últimos registros") }
            if (ultimos.isEmpty()) {
                item {
                    Text(
                        "Todavía no hay registros para mostrar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                item { ListaUltimos(ultimos) }
            }
        }
    }
}

/** Una tarjeta por alerta: crítica en rojo suave, aviso en maíz suave. El texto es el del servidor, tal cual. */
@Composable
private fun TarjetaAlerta(alerta: AlertaAdmin) {
    val critica = alerta.nivel == NivelAlerta.CRITICO
    val esquema = MaterialTheme.colorScheme
    val fondo = if (critica) esquema.errorContainer else esquema.tertiaryContainer
    val tinta = if (critica) esquema.onErrorContainer else esquema.onTertiaryContainer
    val titulo = if (critica) "Hay que actuar" else "Conviene revisarlo"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = fondo, contentColor = tinta)
    ) {
        Row(
            Modifier.padding(Espacios.l),
            horizontalArrangement = Arrangement.spacedBy(Espacios.m),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                if (critica) Icons.Filled.Error else Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(Espacios.xs)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                Text(alerta.mensaje, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun TodoEnOrden() {
    AruyTarjeta(tipo = TipoTarjeta.CONTORNO, modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Espacios.m), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text("Todo en orden", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Por ahora no hay nada que atender.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** En teléfono, una columna; en ancho medio o expandido, dos columnas con la misma altura por fila. */
@Composable
private fun EnColumnas(dosColumnas: Boolean, elementos: List<@Composable (Modifier) -> Unit>) {
    if (!dosColumnas) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacios.m)) {
            elementos.forEach { it(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Espacios.m)) {
            elementos.chunked(2).forEach { fila ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(Espacios.m)
                ) {
                    fila.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                    if (fila.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Un número grande con su nombre al lado: se lee de un vistazo. */
@Composable
private fun Cifra(valor: Int, etiqueta: String, modifier: Modifier = Modifier) {
    AruyTarjeta(modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "$etiqueta: $valor" }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Espacios.l), verticalAlignment = Alignment.CenterVertically) {
            Text(
                valor.toString(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(etiqueta, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
    }
}

/** Barras de los registros de cada día, dibujadas a mano: sin librerías. */
@Composable
private fun GraficoRegistros(dias: List<RegistroDia>) {
    val maximo = FormatoAdmin.diaMaximo(dias)
    val barra = MaterialTheme.colorScheme.primary
    val vacia = MaterialTheme.colorScheme.outlineVariant
    val descripcion = FormatoAdmin.descripcionGrafico(dias)
    AruyTarjeta(modifier = Modifier.fillMaxWidth()) {
        Text("Registros de los últimos 30 días", style = MaterialTheme.typography.titleMedium)
        Text(
            if (maximo != null) "Lo más que hubo en un día: ${maximo.cantidad}" else "Nadie se registró en este tiempo.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Canvas(
            Modifier
                .padding(top = Espacios.m)
                .fillMaxWidth()
                .height(120.dp)
                .semantics { contentDescription = descripcion }
        ) {
            if (dias.isEmpty()) return@Canvas
            val tope = (maximo?.cantidad ?: 1).toFloat()
            val hueco = 3.dp.toPx()
            val ancho = ((size.width - hueco * (dias.size - 1)) / dias.size).coerceAtLeast(1f)
            val minimo = 3.dp.toPx()
            dias.forEachIndexed { i, dia ->
                val alto = if (dia.cantidad == 0) minimo else (dia.cantidad / tope * size.height).coerceAtLeast(minimo)
                drawRoundRect(
                    color = if (dia.cantidad == 0) vacia else barra,
                    topLeft = Offset(i * (ancho + hueco), size.height - alto),
                    size = Size(ancho, alto),
                    cornerRadius = CornerRadius(ancho.coerceAtMost(4.dp.toPx()) / 2f)
                )
            }
        }
        if (dias.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = Espacios.xs), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    FormatoAdmin.fechaCorta(dias.first().fecha),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    FormatoAdmin.fechaCorta(dias.last().fecha),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** "Base de datos: 8,4 de 10 MB (84 %)" con una barra de color según cuánto falta para llenarse. */
@Composable
private fun MedidorEspacio(titulo: String, medidor: Medidor?, modifier: Modifier = Modifier) {
    val esquema = MaterialTheme.colorScheme
    AruyTarjeta(modifier = modifier) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        if (medidor == null) {
            Text(
                "No disponible",
                style = MaterialTheme.typography.bodyMedium,
                color = esquema.onSurfaceVariant,
                modifier = Modifier.padding(top = Espacios.xs)
            )
            return@AruyTarjeta
        }
        val color = when (medidor.nivel) {
            NivelMedidor.NORMAL -> esquema.primary
            NivelMedidor.AVISO -> esquema.tertiary
            NivelMedidor.CRITICO -> esquema.error
        }
        val texto = FormatoAdmin.uso(medidor)
        val estado = FormatoAdmin.estado(medidor.nivel)
        LinearProgressIndicator(
            progress = { medidor.porcentaje / 100f },
            color = color,
            trackColor = esquema.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .padding(top = Espacios.m)
                .fillMaxWidth()
                .height(10.dp)
                .semantics { contentDescription = "$titulo: $texto. $estado" }
        )
        Text(texto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = Espacios.s))
        Text(estado, style = MaterialTheme.typography.bodyMedium, color = esquema.onSurfaceVariant)
    }
}

@Composable
private fun UsoDeLaApp(resumen: ResumenAdmin) {
    val uso = resumen.uso
    AruyTarjeta(modifier = Modifier.fillMaxWidth()) {
        val filas = listOf(
            "Servicios publicados" to uso.serviciosPublicados,
            "Fotos de trabajos" to uso.fotos,
            "Solicitudes de la semana" to uso.solicitudes7d,
            "Fotos bloqueadas por contenido para adultos" to uso.fotosBloqueadas30d
        )
        filas.forEachIndexed { i, (etiqueta, valor) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { },
                horizontalArrangement = Arrangement.spacedBy(Espacios.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(etiqueta, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(valor.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        if (!resumen.recursos.moderacionActiva) {
            Text(
                "La revisión automática de fotos está apagada.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Espacios.s)
            )
        }
    }
}

@Composable
private fun ListaUltimos(ultimos: List<UsuarioReciente>) {
    AruyTarjeta(modifier = Modifier.fillMaxWidth()) {
        ultimos.forEachIndexed { i, persona ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            val unio = TiempoTranscurrido.hace(persona.fechaRegistro)
            val uso = TiempoTranscurrido.hace(persona.ultimoAcceso)
            val rol = FormatoAdmin.rol(persona.rol)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(vertical = Espacios.s)
                    .semantics(mergeDescendants = true) { },
                horizontalArrangement = Arrangement.spacedBy(Espacios.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AruyAvatar(persona.nombre, tamano = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(persona.nombre, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(rol, unio.takeIf { it.isNotEmpty() }?.let { "se unió $it" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (uso.isNotEmpty()) "último uso $uso" else "todavía no ha entrado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private val FormatoHora: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** "14:32" a partir de los milisegundos de la última actualización; null si todavía no hay. */
private fun textoHora(ms: Long?): String? =
    ms?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(FormatoHora) }
