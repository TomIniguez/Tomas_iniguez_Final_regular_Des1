package ar.edu.dai.robotmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val ColorCritico = Color(0xFFB3261E)
private val ColorAceptada = Color(0xFF1B6E3A)
private val ColorAviso = Color(0xFF8A5A00)

/** Pantalla sin estado de negocio: dibuja [estado] y comunica acciones. */
@Composable
fun RobotScreen(
    estado: RobotUiState,
    onActualizar: () -> Unit,
    onFiltro: (Filtro) -> Unit,
    onBusqueda: (String) -> Unit,
    onSolicitar: (String) -> Unit,
    onConsultarOperador: () -> Unit
) {
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
                Text("DAI · Final práctico", style = MaterialTheme.typography.labelMedium)
            }
            item { OperadorCard(estado.operador, onConsultarOperador) }
            item {
                OutlinedTextField(
                    value = estado.busqueda, onValueChange = onBusqueda,
                    label = { Text("Buscar por nombre o ID") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Button(
                    onClick = onActualizar, enabled = !estado.actualizando,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (estado.actualizando) "Actualizando…" else "Actualizar") }
                if (estado.actualizando) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            item { SelectorFiltro(estado.filtro, onFiltro) }
            contenidoFlota(estado, onActualizar, onSolicitar)
        }
    }
}

private fun LazyListScope.contenidoFlota(
    estado: RobotUiState,
    onActualizar: () -> Unit,
    onSolicitar: (String) -> Unit
) {
    when (val p = estado.pantalla) {
        PantallaFlota.CargaInicial -> item {
            Mensaje("Cargando la flota por primera vez…")
        }
        is PantallaFlota.ErrorSinDatos -> item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No se pudo obtener la flota y no hay datos guardados.", fontWeight = FontWeight.Bold)
                    Text(p.mensaje, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onActualizar, enabled = !estado.actualizando) { Text("Reintentar") }
                }
            }
        }
        is PantallaFlota.FlotaVacia -> {
            p.avisoError?.let { item { Aviso(it) } }
            item { Mensaje("Flota vacía confirmada por el servidor") }
        }
        is PantallaFlota.ConRobots -> {
            p.avisoError?.let { item { Aviso(it) } }
            item {
                Text(
                    "Robots: ${p.robots.size} de ${p.totalGuardados}",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (p.robots.isEmpty()) {
                item {
                    Mensaje(
                        if (estado.filtro == Filtro.CRITICOS) "Ningún robot en condición crítica"
                        else "Ningún robot coincide con la búsqueda"
                    )
                }
            }
            items(p.robots, key = { it.id }) { robot ->
                RobotCard(robot, onSolicitar = { onSolicitar(robot.id) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorFiltro(filtro: Filtro, onFiltro: (Filtro) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = filtro == Filtro.TODOS, onClick = { onFiltro(Filtro.TODOS) },
            label = { Text("Todos") }
        )
        FilterChip(
            selected = filtro == Filtro.CRITICOS, onClick = { onFiltro(Filtro.CRITICOS) },
            label = { Text("Críticos") }
        )
    }
}

@Composable
private fun OperadorCard(estado: EstadoOperador, onConsultar: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Operador", style = MaterialTheme.typography.titleSmall)
            val cargando = estado is EstadoOperador.Cargando
            OutlinedButton(onClick = onConsultar, enabled = !cargando) { Text("Consultar operador") }
            if (cargando) LinearProgressIndicator(Modifier.fillMaxWidth())
            val texto = when (estado) {
                EstadoOperador.Inactivo -> "Sin consulta"
                EstadoOperador.Cargando -> "Consultando operador…"
                is EstadoOperador.Ok -> "${estado.ficha.origen}: ${estado.ficha.nombre} (${estado.ficha.usuario})"
                is EstadoOperador.Error -> estado.mensaje
            }
            Text(texto, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RobotCard(robot: RobotItem, onSolicitar: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${robot.id} · ${robot.nombre}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (robot.critico) {
                    Text("CRÍTICO", color = ColorCritico, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
            Text("Sector: ${robot.sector}")
            Text(
                "Estado: ${robot.estado} · Batería: ${robot.bateria}%",
                color = if (robot.critico) ColorCritico else Color.Unspecified
            )
            LinearProgressIndicator(
                progress = { (robot.bateria / 100f).coerceIn(0f, 1f) },
                color = if (robot.bateria < 20) ColorCritico else MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Antigüedad de telemetría: ${robot.antiguedadSeg}s", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onSolicitar, enabled = robot.puedeSolicitar, modifier = Modifier.fillMaxWidth()) {
                Text("Solicitar operación")
            }
            if (!robot.puedeSolicitar) {
                robot.motivosBloqueo.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = ColorAviso)
                }
            }
            robot.resultado?.let {
                val color = when (it.tipo) {
                    TipoResultado.EN_CURSO -> MaterialTheme.colorScheme.primary
                    TipoResultado.ACEPTADA -> ColorAceptada
                    TipoResultado.RECHAZADA -> ColorCritico
                    TipoResultado.DESCONOCIDA -> ColorAviso
                }
                Text(it.texto, color = color, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Mensaje(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun Aviso(texto: String) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3D6))
    ) {
        Text(texto, color = ColorAviso, modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium)
    }
}
