package com.pathfinder.ui.map

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.OutlinedIconButton
import com.pathfinder.data.settings.CoordinateFormat
import com.pathfinder.ui.components.CoordinateEntryDialog
import com.pathfinder.ui.components.MapControls
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pathfinder.data.db.TrailWithPoints
import com.pathfinder.data.db.isBase
import com.pathfinder.geo.Formats
import com.pathfinder.geo.Geodesy
import com.pathfinder.geo.LatLon
import com.pathfinder.geo.Utm
import com.pathfinder.data.db.TrailPointEntity
import com.pathfinder.ui.components.MapIcons
import androidx.activity.compose.BackHandler
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import org.osmdroid.views.overlay.Marker
import com.pathfinder.navigation.NavigationRuntime
import com.pathfinder.recording.RecordingSession
import com.pathfinder.recording.RecordingState
import com.pathfinder.ui.components.TopoMap
import com.pathfinder.ui.components.centerOnMe
import com.pathfinder.ui.components.rememberLocationPermission
import com.pathfinder.ui.components.rememberMyLocationOverlay
import com.pathfinder.ui.components.rememberTopoMapView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import kotlin.math.roundToInt

/** Uma leitura de GPS com mais de 30 s não serve para marcar ponto. */
private const val MAX_FIX_AGE_MS = 30_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    trailId: Long?,
    onBack: () -> Unit,
    onOpenPoints: (Long) -> Unit,
    onNavigate: (Long) -> Unit,
    /** Começa a gravar ao abrir (trilha nova criada pelo botão "Gravar" do mapa em tempo real). */
    recordOnOpen: Boolean = false,
    viewModel: MapViewModel = viewModel(key = "map-$trailId", factory = MapViewModel.factory(trailId)),
) {
    val context = LocalContext.current
    val trail by viewModel.trail.collectAsStateWithLifecycle()
    val track by viewModel.track.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val format by viewModel.coordinateFormat.collectAsStateWithLifecycle()
    val mapView = rememberTopoMapView()
    val permission = rememberLocationPermission()
    val myLocation = rememberMyLocationOverlay(mapView, permission.granted)
    var editing by rememberSaveable { mutableStateOf(false) }
    var selectedPointId by rememberSaveable { mutableStateOf<Long?>(null) }
    val trailLayer = remember(mapView) {
        TrailLayer(
            mapView,
            onPointClick = { selectedPointId = it.id },
            onPointMoved = { p, g -> viewModel.movePoint(p.id, g.latitude, g.longitude) },
        )
    }
    LaunchedEffect(editing) { trailLayer.editing = editing }
    var framedTrail by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = PointDraftSaver) { mutableStateOf<PointDraft?>(null) }
    var typingPoint by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val recordingThis = trailId != null && recording.trailId == trailId
    val navigating by NavigationRuntime.state.collectAsStateWithLifecycle()
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // A gravação funciona mesmo sem notificações; elas só avisam com a tela desligada.
        if (trailId != null) RecordingSession.start(context, trailId)
    }

    fun startRecording() {
        val id = trailId ?: return
        when {
            !permission.granted -> permission.request()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> RecordingSession.start(context, id)
        }
    }

    fun markPointHere() {
        val now = System.currentTimeMillis()
        val fix = recording.lastFix?.takeIf { recordingThis && now - it.time < MAX_FIX_AGE_MS }
            ?: myLocation?.lastFix?.takeIf { now - it.time < MAX_FIX_AGE_MS }
        if (fix == null) {
            if (!permission.granted) permission.request()
            scope.launch {
                snackbar.showSnackbar("Sem sinal de GPS. Toque e segure no mapa para escolher a posição.")
            }
            return
        }
        val accuracy = if (fix.hasAccuracy()) "GPS ±${fix.accuracy.roundToInt()} m" else "GPS"
        draft = PointDraft(fix.latitude, fix.longitude, if (fix.hasAltitude()) fix.altitude else null, accuracy)
    }

    LaunchedEffect(Unit) {
        if (!permission.granted) permission.request()
    }
    // Uma vez só (não repete ao girar a tela ou voltar para esta tela).
    var autoRecorded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(recordOnOpen, permission.granted) {
        // Como o botão "Gravar" do painel: não grava durante uma navegação.
        if (recordOnOpen && !autoRecorded && permission.granted && !recordingThis && !navigating.isActive) {
            autoRecorded = true
            startRecording()
        }
    }

    // Toque longo no mapa: primeiro um pino laranja onde a pessoa tocou (dá para arrastar);
    // só depois de confirmar abre o formulário do ponto, que cobre o mapa.
    var picked by rememberSaveable { mutableStateOf<Pair<Double, Double>?>(null) }
    val haptic = LocalHapticFeedback.current
    val pickMarker = remember(mapView) {
        Marker(mapView).apply {
            icon = MapIcons.pin(mapView.context, "+", MapIcons.PIN_PICK)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            isDraggable = true
            setOnMarkerClickListener { _, _ -> true }
            setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                override fun onMarkerDragStart(marker: Marker) = Unit
                override fun onMarkerDrag(marker: Marker) = Unit
                override fun onMarkerDragEnd(marker: Marker) {
                    picked = marker.position.latitude to marker.position.longitude
                }
            })
        }
    }
    LaunchedEffect(picked) {
        val p = picked
        if (p == null) {
            mapView.overlays.remove(pickMarker)
        } else {
            pickMarker.position = GeoPoint(p.first, p.second)
            if (pickMarker !in mapView.overlays) mapView.overlays.add(pickMarker)
        }
        mapView.invalidate()
    }
    BackHandler(enabled = picked != null) { picked = null }

    if (trailId != null) {
        MapLongPress(mapView) { p ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            picked = p.latitude to p.longitude
            // Centraliza o pino para o cartão de baixo não cobri-lo.
            mapView.controller.animateTo(p)
        }
    }

    LaunchedEffect(trail) {
        val points = trail?.orderedPoints ?: return@LaunchedEffect
        trailLayer.showPoints(points)
        if (!framedTrail && points.isNotEmpty()) {
            trailLayer.zoomToTrail()
            framedTrail = true
        }
    }
    LaunchedEffect(track) { trailLayer.showTrack(track) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(trail?.trail?.name ?: "Mapa") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
                },
                actions = {
                    if (trailId != null) {
                        IconButton(onClick = { editing = !editing }) {
                            if (editing) Icon(Icons.Filled.Check, "Concluir edição")
                            else Icon(Icons.Filled.Edit, "Editar pontos")
                        }
                        IconButton(onClick = { trailLayer.zoomToTrail() }) {
                            Icon(Icons.Filled.CenterFocusStrong, "Ver trilha inteira")
                        }
                        IconButton(onClick = { onNavigate(trailId) }) {
                            Icon(Icons.Filled.Explore, "Navegar")
                        }
                        IconButton(onClick = { onOpenPoints(trailId) }) {
                            Icon(Icons.AutoMirrored.Filled.List, "Lista de pontos")
                        }
                    }
                },
            )
        },
        bottomBar = {
            val t = trail
            if (t != null) {
                RecordingPanel(
                    trail = t,
                    recording = recording,
                    recordingThis = recordingThis,
                    navigating = navigating.isActive,
                    onStart = ::startRecording,
                    onStop = { RecordingSession.stop(context) },
                    onMarkPoint = ::markPointHere,
                    onTypePoint = { typingPoint = true },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            TopoMap(mapView, Modifier.fillMaxSize())
            MapControls(mapView, Modifier.align(Alignment.CenterEnd).padding(12.dp)) {
                when {
                    !permission.granted -> permission.request()
                    myLocation?.centerOnMe(mapView) != true -> scope.launch {
                        snackbar.showSnackbar("Aguardando sinal do GPS…")
                    }
                }
            }
            if (editing) {
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        "Modo edição: toque e segure um ponto e arraste para movê-lo. " +
                            "Toque num ponto para renomear ou apagar.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            picked?.let { (lat, lon) ->
                PickCard(
                    latitude = lat,
                    longitude = lon,
                    format = format,
                    lastPoint = trail?.orderedPoints?.lastOrNull(),
                    onAdd = {
                        draft = PointDraft(lat, lon, null, "Posição escolhida no mapa")
                        picked = null
                    },
                    onCancel = { picked = null },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                )
            }
        }
    }

    // "Marcar ponto aqui?" quando o usuário fica parado durante a gravação.
    val stop = recording.stopSuggestion
    if (recordingThis && stop != null && draft == null && selectedPointId == null) {
        val seconds = ((System.currentTimeMillis() - stop.sinceMillis) / 1000).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = RecordingSession::dismissStopSuggestion,
            title = { Text("Marcar ponto aqui?") },
            text = { Text("Você está parado há $seconds s.") },
            confirmButton = {
                TextButton(onClick = {
                    draft = PointDraft(stop.latitude, stop.longitude, stop.altitude, "Média das leituras enquanto parado")
                    RecordingSession.dismissStopSuggestion()
                }) { Text("Marcar ponto") }
            },
            dismissButton = {
                TextButton(onClick = RecordingSession::dismissStopSuggestion) { Text("Agora não") }
            },
        )
    }

    if (typingPoint) {
        CoordinateEntryDialog(
            title = "Novo ponto por coordenadas",
            initial = null,
            preferUtm = format == CoordinateFormat.UTM,
            onConfirm = {
                typingPoint = false
                draft = PointDraft(it.latitude, it.longitude, null, "Coordenada digitada")
            },
            onDismiss = { typingPoint = false },
        )
    }

    draft?.let { d ->
        val points = trail?.orderedPoints.orEmpty()
        NewPointDialog(
            draft = d,
            points = points,
            suggestedIndex = remember(d) { viewModel.suggestedIndex(d) },
            previewAt = { index -> viewModel.preview(d, index) },
            format = format,
            defaultName = remember(d) { viewModel.nextPointName() },
            onConfirm = { name, notes, photo, index ->
                viewModel.addPoint(d, name, notes, photo, index)
                draft = null
            },
            onDismiss = { draft = null },
        )
    }

    val selected = selectedPointId?.let { id -> trail?.points?.firstOrNull { it.id == id } }
    if (selected != null) {
        EditPointDialog(
            point = selected,
            points = trail?.orderedPoints.orEmpty(),
            format = format,
            declinationDegrees = trail?.trail?.declinationDegrees,
            isBase = trail?.trail?.isBase(selected) == true,
            onSave = { name, notes, photo, newIndex ->
                viewModel.updatePoint(selected.id, name, notes, photo, newIndex.takeIf { it != selected.sequence })
                selectedPointId = null
            },
            onDelete = {
                viewModel.deletePoint(selected.id)
                selectedPointId = null
            },
            onMoveTo = {
                viewModel.movePoint(selected.id, it.latitude, it.longitude)
                selectedPointId = null
            },
            onSetBase = { viewModel.setBase(selected.latitude, selected.longitude) },
            onDismiss = { selectedPointId = null },
        )
    }
}

/** Confirmação do ponto escolhido com toque longo: onde fica e a que distância do último ponto. */
@Composable
private fun PickCard(
    latitude: Double,
    longitude: Double,
    format: CoordinateFormat,
    lastPoint: TrailPointEntity?,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Novo ponto aqui?", style = MaterialTheme.typography.titleMedium)
            val utm = Utm.fromLatLon(latitude, longitude)?.let(Formats::utm)
            Text(Formats.coordinate(format, latitude, longitude, utm), style = MaterialTheme.typography.bodyMedium)
            if (lastPoint != null) {
                val meters = Geodesy.distance(LatLon(lastPoint.latitude, lastPoint.longitude), LatLon(latitude, longitude))
                Text(
                    "A ${Formats.distance(meters)} do ponto ${lastPoint.sequence + 1} (${lastPoint.name})",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                "Toque e segure o pino laranja para arrastá-lo, ou toque e segure em outro lugar do mapa.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onCancel) { Text("Cancelar") }
                Button(onClick = onAdd) { Text("Adicionar ponto") }
            }
        }
    }
}

@Composable
private fun RecordingPanel(
    trail: TrailWithPoints,
    recording: RecordingState,
    recordingThis: Boolean,
    navigating: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onMarkPoint: () -> Unit,
    onTypePoint: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val points = trail.points
            val total = points.sumOf { it.distanceFromPreviousMeters ?: 0.0 }
            if (recordingThis) {
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) { delay(1_000); now = System.currentTimeMillis() }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FiberManualRecord, null, tint = Color(0xFFD32F2F))
                    Text(
                        " Gravando · ${elapsed(now - recording.startedAt)}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                val fix = recording.lastFix
                Text(
                    (if (fix != null && fix.hasAccuracy()) "GPS ±${fix.accuracy.roundToInt()} m" else "Aguardando GPS…") +
                        " · ${if (recording.trackPoints == 1) "1 amostra" else "${recording.trackPoints} amostras"} · ${if (points.size == 1) "1 ponto" else "${points.size} pontos"} · ${Formats.distance(total)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    if (recording.isRecording) "Outra trilha está sendo gravada"
                    else if (navigating) "Navegação em andamento: encerre-a para gravar"
                    else "${if (points.size == 1) "1 ponto" else "${points.size} pontos"} · ${Formats.distance(total)}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Toque e segure no mapa para marcar um ponto em qualquer lugar.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (recordingThis) {
                    FilledTonalButton(onClick = onStop) {
                        Icon(Icons.Filled.Stop, null)
                        Text(" Parar")
                    }
                } else {
                    FilledTonalButton(onClick = onStart, enabled = !recording.isRecording && !navigating) {
                        Icon(Icons.Filled.FiberManualRecord, null)
                        Text(" Gravar")
                    }
                }
                Button(onClick = onMarkPoint, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.AddLocationAlt, null)
                    Text(" Marcar ponto")
                }
                OutlinedIconButton(onClick = onTypePoint) {
                    Icon(Icons.Filled.Keyboard, "Digitar coordenadas")
                }
            }
        }
    }
}

private fun elapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
}

/** Mantém o ponto em edição se o Android recriar a tela (ex.: ao abrir a câmera). */
private val PointDraftSaver = listSaver<PointDraft?, Any?>(
    save = { d -> if (d == null) emptyList() else listOf(d.latitude, d.longitude, d.altitude, d.origin) },
    restore = { l ->
        if (l.isEmpty()) null else PointDraft(l[0] as Double, l[1] as Double, l[2] as Double?, l[3] as String)
    },
)

/** Toque longo no mapa: escolhe uma posição manualmente. */
@Composable
private fun MapLongPress(mapView: MapView, onLongPress: (GeoPoint) -> Unit) {
    val current by rememberUpdatedState(onLongPress)
    DisposableEffect(mapView) {
        val overlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?) = false
            override fun longPressHelper(p: GeoPoint?): Boolean {
                p?.let(current)
                return p != null
            }
        })
        mapView.overlays.add(0, overlay)
        onDispose { mapView.overlays.remove(overlay) }
    }
}
