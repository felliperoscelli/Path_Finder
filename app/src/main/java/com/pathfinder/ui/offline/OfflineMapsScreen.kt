package com.pathfinder.ui.offline

import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pathfinder.data.db.OfflineAreaEntity
import com.pathfinder.data.db.TrailSummary
import com.pathfinder.map.DownloadState
import com.pathfinder.map.MapLayer
import com.pathfinder.map.EsriImagery
import com.pathfinder.map.OfflineMapManager
import com.pathfinder.map.TopoMap
import com.pathfinder.ui.components.TopoMap
import com.pathfinder.ui.components.centerOnMe
import com.pathfinder.ui.components.rememberLocationPermission
import com.pathfinder.ui.components.rememberMyLocationOverlay
import com.pathfinder.ui.components.VisibleBoundsListener
import com.pathfinder.ui.components.rememberTopoMapView
import com.pathfinder.ui.map.TrailLayer
import kotlinx.coroutines.launch
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polygon
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private const val MIN_SELECTABLE_ZOOM = 8

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineMapsScreen(
    onBack: () -> Unit,
    viewModel: OfflineMapsViewModel = viewModel(factory = OfflineMapsViewModelFactory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val areas by viewModel.savedAreas.collectAsStateWithLifecycle()
    val satelliteValidUntil by viewModel.satelliteValidUntil.collectAsStateWithLifecycle()
    // O download é só de curvas de nível; o mapa mostra a mesma camada que será baixada.
    val mapView = rememberTopoMapView(fixedLayer = MapLayer.TOPO)
    val areaLayer = remember(mapView) { AreaLayer(mapView) }
    var areaName by rememberSaveable { mutableStateOf("") }
    val trails by viewModel.trailList.collectAsStateWithLifecycle()
    val focusedTrail by viewModel.focusedTrail.collectAsStateWithLifecycle()
    val trailLayer = remember(mapView) { TrailLayer(mapView, onPointClick = {}, onPointMoved = { _, _ -> }) }
    val permission = rememberLocationPermission()
    val myLocation = rememberMyLocationOverlay(mapView, permission.granted)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    VisibleBoundsListener(mapView) { bounds, _ -> viewModel.onVisibleBoundsChanged(bounds) }
    LaunchedEffect(areas) { areaLayer.show(areas) }
    // Trilha escolhida: desenha e enquadra (a área visível é a que será baixada).
    LaunchedEffect(focusedTrail) {
        val points = focusedTrail?.orderedPoints
        if (points.isNullOrEmpty()) {
            trailLayer.remove()
        } else {
            myLocation?.disableFollowLocation()
            trailLayer.showPoints(points)
            // Folga em volta: os botões ficam em cima do mapa e a área baixada cobre o entorno.
            trailLayer.zoomToTrail(scale = 1.6f)
            if (areaName.isBlank()) areaName = focusedTrail?.trail?.name.orEmpty()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mapas offline") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // O mapa (osmdroid) desenha além da própria borda: recorta, e a lista tem fundo.
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                TopoMap(mapView, Modifier.fillMaxSize())
                FramingButtons(
                    trails = trails,
                    selectedTrailId = focusedTrail?.trail?.id,
                    onTrail = viewModel::focusTrail,
                    onMyLocation = {
                        when {
                            !permission.granted -> permission.request()
                            myLocation?.centerOnMe(mapView) != true -> scope.launch {
                                snackbar.showSnackbar("Aguardando sinal do GPS…")
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surface)) {
                item {
                    DownloadPanel(
                        state = state,
                        areaName = areaName,
                        onAreaNameChange = { areaName = it },
                        onZoomRange = viewModel::setZoomRange,
                        onDownload = { viewModel.startDownload(areaName) },
                        onCancel = viewModel::cancelDownload,
                    )
                    HorizontalDivider()
                    SharpSatellitePanel(
                        state = state,
                        validUntil = satelliteValidUntil,
                        onMaxZoom = viewModel::setSatelliteMaxZoom,
                        onDownload = viewModel::startSatelliteDownload,
                        onCancel = viewModel::cancelDownload,
                    )
                    HorizontalDivider()
                    Text(
                        "Áreas baixadas",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                    )
                    if (areas.isEmpty()) {
                        Text(
                            "Nenhuma área baixada ainda.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                items(areas, key = { it.id }) { area ->
                    AreaRow(
                        area = area,
                        onClick = { areaLayer.zoomTo(area) },
                        onDelete = { viewModel.deleteArea(area) },
                    )
                }
            }
        }
    }

    state.message?.let { msg ->
        AlertDialog(
            onDismissRequest = viewModel::dismissMessage,
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = viewModel::dismissMessage) { Text("OK") } },
        )
    }
}

@Composable
private fun DownloadPanel(
    state: OfflineUiState,
    areaName: String,
    onAreaNameChange: (String) -> Unit,
    onZoomRange: (Int, Int) -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Enquadre a área do evento (botões \"Trilha\" e \"Minha posição\" no mapa) e baixe enquanto houver internet.",
            style = MaterialTheme.typography.bodyMedium,
        )
        val progress = state.download as? DownloadState.Progress
        if (state.satelliteDownload is DownloadState.Progress) {
            Text("Aguarde o download do satélite terminar.", style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        if (progress != null) {
            val fraction = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f
            Text("Baixando… ${progress.done} de ${progress.total} tiles (zoom ${progress.zoom})")
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = onCancel) { Text("Cancelar") }
            return@Column
        }

        OutlinedTextField(
            value = areaName,
            onValueChange = onAreaNameChange,
            label = { Text("Nome da área") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Níveis de zoom: ${state.minZoom} a ${state.maxZoom}")
        RangeSlider(
            value = state.minZoom.toFloat()..state.maxZoom.toFloat(),
            onValueChange = { r -> onZoomRange(r.start.roundToInt(), r.endInclusive.roundToInt()) },
            valueRange = MIN_SELECTABLE_ZOOM.toFloat()..TopoMap.MAX_ZOOM.toFloat(),
            steps = TopoMap.MAX_ZOOM - MIN_SELECTABLE_ZOOM - 1,
        )
        Text(
            "${state.tileCount} tiles · cerca de ${"%.0f".format(state.estimatedMegabytes)} MB",
            color = if (state.tooLarge) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (state.tooLarge) {
            Text(
                "Área grande demais (máximo ${OfflineMapManager.MAX_TILES_PER_AREA} tiles). " +
                    "Aproxime o mapa ou reduza o zoom máximo.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Button(
            onClick = onDownload,
            enabled = state.bounds != null && !state.tooLarge,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Download, null)
            Text("Baixar área visível", Modifier.padding(start = 8.dp))
        }
    }
}

/**
 * Atalhos para enquadrar a área a baixar: a posição do usuário ou uma trilha inteira (com os
 * pontos desenhados), em vez de procurar a região arrastando o mapa.
 */
@Composable
private fun FramingButtons(
    trails: List<TrailSummary>,
    selectedTrailId: Long?,
    onTrail: (Long?) -> Unit,
    onMyLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onMyLocation) {
            Icon(Icons.Filled.MyLocation, null, Modifier.size(18.dp))
            Text("Minha posição", Modifier.padding(start = 6.dp))
        }
        Box {
            FilledTonalButton(onClick = { menu = true }) {
                Icon(Icons.Filled.Route, null, Modifier.size(18.dp))
                Text("Trilha", Modifier.padding(start = 6.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (trails.isEmpty()) {
                    DropdownMenuItem(text = { Text("Nenhuma trilha com pontos") }, onClick = { menu = false }, enabled = false)
                }
                trails.forEach { t ->
                    DropdownMenuItem(
                        text = { Text(t.trail.name) },
                        leadingIcon = if (t.trail.id == selectedTrailId) ({ Icon(Icons.Filled.Check, null) }) else null,
                        onClick = { menu = false; onTrail(t.trail.id) },
                    )
                }
                if (selectedTrailId != null) {
                    DropdownMenuItem(text = { Text("Esconder a trilha") }, onClick = { menu = false; onTrail(null) })
                }
            }
        }
    }
}

/**
 * Satélite nítido da Esri para o dia do evento: a Esri só permite guardar por 24 h, então ele
 * é baixado separado das curvas de nível e com o prazo à vista.
 */
@Composable
private fun SharpSatellitePanel(
    state: OfflineUiState,
    validUntil: Long,
    onMaxZoom: (Int) -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Satélite nítido para hoje", style = MaterialTheme.typography.titleSmall)
        if (!EsriImagery.available) {
            Text(
                "Sem chave da Esri configurada: o satélite usa só a imagem de 10 m da EOX.",
                style = MaterialTheme.typography.bodySmall,
            )
            return@Column
        }
        Text(
            "Baixa a imagem de satélite nítida da área visível para usar sem internet. Vale por 24 h " +
                "(regra da Esri): baixe no dia do evento, com Wi-Fi.",
            style = MaterialTheme.typography.bodyMedium,
        )
        val now = System.currentTimeMillis()
        if (validUntil > now) {
            val until = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(validUntil))
            Text("Último satélite baixado: vale até $until.", color = MaterialTheme.colorScheme.primary)
        }
        val progress = state.satelliteDownload as? DownloadState.Progress
        if (progress != null) {
            val fraction = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f
            Text("Baixando satélite… ${progress.done} de ${progress.total} tiles (zoom ${progress.zoom})")
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = onCancel) { Text("Cancelar") }
            return@Column
        }
        Text("Zoom ${OfflineMapManager.SATELLITE_MIN_ZOOM} a ${state.satelliteMaxZoom}")
        Slider(
            value = state.satelliteMaxZoom.toFloat(),
            onValueChange = { onMaxZoom(it.roundToInt()) },
            valueRange = SATELLITE_LOWEST_MAX.toFloat()..EsriImagery.MAX_ZOOM.toFloat(),
            steps = EsriImagery.MAX_ZOOM - SATELLITE_LOWEST_MAX - 1,
        )
        Text(
            "${state.satelliteTileCount} tiles · cerca de ${"%.0f".format(state.satelliteMegabytes)} MB",
            color = if (state.satelliteTooLarge) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (state.satelliteTooLarge) {
            Text(
                "Área grande demais (máximo ${OfflineMapManager.MAX_SATELLITE_TILES} tiles). " +
                    "Aproxime o mapa ou reduza o zoom máximo.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Button(
            onClick = onDownload,
            enabled = state.bounds != null && !state.satelliteTooLarge && !state.downloading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.SatelliteAlt, null)
            Text("Baixar satélite nítido", Modifier.padding(start = 8.dp))
        }
    }
}

/** O zoom máximo do satélite começa em 16: menos que isso a EOX já mostra o mesmo. */
private const val SATELLITE_LOWEST_MAX = 16

@Composable
private fun AreaRow(area: OfflineAreaEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val date = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(area.createdAt))
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(Icons.Filled.Layers, null) },
        headlineContent = { Text(area.name) },
        supportingContent = { Text("Zoom ${area.minZoom}–${area.maxZoom} · ${area.tileCount} tiles · $date") },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, "Apagar") }
            }
        },
    )
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Apagar área?") },
            text = { Text("O mapa de \"${area.name}\" deixará de funcionar sem internet.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } },
        )
    }
}

/** Mostra no mapa o contorno das áreas já baixadas. */
private class AreaLayer(private val mapView: MapView) {
    private val polygons = mutableListOf<Polygon>()

    fun show(areas: List<OfflineAreaEntity>) {
        mapView.overlays.removeAll(polygons.toSet())
        polygons.clear()
        areas.forEach { area ->
            polygons += Polygon(mapView).apply {
                points = listOf(
                    GeoPoint(area.north, area.west),
                    GeoPoint(area.north, area.east),
                    GeoPoint(area.south, area.east),
                    GeoPoint(area.south, area.west),
                )
                fillPaint.color = Color.argb(30, 46, 94, 62)
                outlinePaint.color = Color.rgb(46, 94, 62)
                outlinePaint.strokeWidth = 4f
                title = area.name
            }
        }
        mapView.overlays.addAll(polygons)
        mapView.invalidate()
    }

    fun zoomTo(area: OfflineAreaEntity) {
        mapView.zoomToBoundingBox(area.boundingBox(), true, 32)
    }

    private fun OfflineAreaEntity.boundingBox() = BoundingBox(north, east, south, west)
}
