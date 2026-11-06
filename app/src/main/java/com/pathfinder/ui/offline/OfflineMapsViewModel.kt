package com.pathfinder.ui.offline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pathfinder.data.OfflineAreaRepository
import com.pathfinder.data.TrailRepository
import com.pathfinder.data.db.OfflineAreaEntity
import com.pathfinder.data.db.TrailSummary
import com.pathfinder.data.db.TrailWithPoints
import com.pathfinder.data.settings.SettingsRepository
import com.pathfinder.map.DownloadState
import com.pathfinder.map.EsriImagery
import com.pathfinder.map.GeoBounds
import com.pathfinder.map.OfflineMapManager
import com.pathfinder.map.TileMath
import com.pathfinder.map.TopoMap
import com.pathfinder.ui.appContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OfflineUiState(
    val bounds: GeoBounds? = null,
    val minZoom: Int = 10,
    val maxZoom: Int = TopoMap.MAX_ZOOM,
    val download: DownloadState? = null,
    val message: String? = null,
    /** Satélite nítido (Esri): zoom máximo escolhido e download em andamento. */
    val satelliteMaxZoom: Int = 18,
    val satelliteDownload: DownloadState? = null,
) {
    val tileCount: Long = bounds?.let { TileMath.tileCount(it, minZoom, maxZoom) } ?: 0
    val estimatedMegabytes: Double = tileCount * OfflineMapManager.AVERAGE_TILE_BYTES / 1_000_000.0
    val tooLarge: Boolean = tileCount > OfflineMapManager.MAX_TILES_PER_AREA

    val satelliteTileCount: Long =
        bounds?.let { TileMath.tileCount(it, OfflineMapManager.SATELLITE_MIN_ZOOM, satelliteMaxZoom) } ?: 0
    val satelliteMegabytes: Double = satelliteTileCount * OfflineMapManager.AVERAGE_SATELLITE_TILE_BYTES / 1_000_000.0
    val satelliteTooLarge: Boolean = satelliteTileCount > OfflineMapManager.MAX_SATELLITE_TILES

    /** Um download por vez (curvas de nível ou satélite). */
    val downloading: Boolean = download is DownloadState.Progress || satelliteDownload is DownloadState.Progress
}

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineMapsViewModel(
    private val areas: OfflineAreaRepository,
    private val manager: OfflineMapManager,
    private val settings: SettingsRepository,
    trails: TrailRepository,
) : ViewModel() {

    /** Trilhas com pontos, para enquadrar a área a baixar. */
    val trailList: StateFlow<List<TrailSummary>> = trails.observeTrails()
        .map { list -> list.filter { it.pointCount > 0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val focusedTrailId = MutableStateFlow<Long?>(null)

    /** Trilha escolhida para enquadrar e desenhar no mapa (null = nenhuma). */
    val focusedTrail: StateFlow<TrailWithPoints?> = focusedTrailId
        .flatMapLatest { id -> if (id == null) flowOf(null) else trails.observeTrail(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun focusTrail(id: Long?) {
        focusedTrailId.value = id
    }

    private val _state = MutableStateFlow(OfflineUiState())
    val state: StateFlow<OfflineUiState> = _state.asStateFlow()

    val savedAreas: StateFlow<List<OfflineAreaEntity>> = areas.observeAreas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Até quando vale o satélite nítido baixado (0 = nenhum). */
    val satelliteValidUntil: StateFlow<Long> = settings.settings.map { it.sharpSatelliteValidUntil }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private var downloadJob: Job? = null

    fun onVisibleBoundsChanged(bounds: GeoBounds) {
        if (!_state.value.downloading) _state.update { it.copy(bounds = bounds) }
    }

    fun setZoomRange(min: Int, max: Int) {
        _state.update { it.copy(minZoom = min, maxZoom = max) }
    }

    fun setSatelliteMaxZoom(max: Int) {
        _state.update { it.copy(satelliteMaxZoom = max) }
    }

    fun dismissMessage() = _state.update { it.copy(message = null, download = null, satelliteDownload = null) }

    fun startDownload(name: String) {
        val s = _state.value
        val bounds = s.bounds ?: return
        if (s.downloading || s.tooLarge) return
        downloadJob = viewModelScope.launch {
            manager.download(bounds, s.minZoom, s.maxZoom).collect { d ->
                _state.update { it.copy(download = d) }
                when (d) {
                    is DownloadState.Finished -> {
                        areas.save(
                            OfflineAreaEntity(
                                name = name.ifBlank { "Área sem nome" },
                                north = bounds.north,
                                south = bounds.south,
                                east = bounds.east,
                                west = bounds.west,
                                minZoom = s.minZoom,
                                maxZoom = s.maxZoom,
                                tileCount = d.total,
                                createdAt = System.currentTimeMillis(),
                            )
                        )
                        _state.update { it.copy(message = "Área baixada: ${d.total} tiles.") }
                    }
                    is DownloadState.Failed -> _state.update {
                        it.copy(message = "Download concluído com ${d.errors} falhas. Verifique a internet e tente de novo.")
                    }
                    is DownloadState.Progress -> Unit
                }
            }
        }
    }

    /**
     * Baixa o satélite nítido da área visível para usar sem internet por 24 h (o prazo que a
     * Esri permite). Os tiles já guardados da área são apagados antes, para todos vencerem
     * juntos e não ficar buraco no meio do evento.
     */
    fun startSatelliteDownload() {
        val s = _state.value
        val bounds = s.bounds ?: return
        if (!EsriImagery.available || s.downloading || s.satelliteTooLarge) return
        val minZoom = OfflineMapManager.SATELLITE_MIN_ZOOM
        downloadJob = viewModelScope.launch {
            _state.update { it.copy(satelliteDownload = DownloadState.Progress(0, s.satelliteTileCount.toInt(), minZoom)) }
            manager.deleteTiles(bounds, minZoom, s.satelliteMaxZoom, EsriImagery.TILE_SOURCE)
            val startedAt = System.currentTimeMillis()
            manager.downloadParallel(bounds, minZoom, s.satelliteMaxZoom, EsriImagery.TILE_SOURCE).collect { d ->
                _state.update { it.copy(satelliteDownload = d) }
                when (d) {
                    is DownloadState.Finished -> {
                        settings.update { it.copy(sharpSatelliteValidUntil = startedAt + EsriImagery.PREFETCH_VALIDITY_MS) }
                        _state.update { it.copy(message = "Satélite nítido baixado: ${d.total} tiles, válidos por 24 h.") }
                    }
                    is DownloadState.Failed -> _state.update {
                        it.copy(message = "Satélite baixado com ${d.errors} falhas. Verifique a internet e tente de novo.")
                    }
                    is DownloadState.Progress -> Unit
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.update { it.copy(download = null, satelliteDownload = null, message = "Download cancelado.") }
    }

    /**
     * Apaga a área. Os tiles só são removidos do cache se nenhuma outra área
     * salva se sobrepuser a ela, para não estragar áreas vizinhas.
     */
    fun deleteArea(area: OfflineAreaEntity) {
        viewModelScope.launch {
            areas.delete(area)
            val bounds = area.bounds()
            val overlaps = savedAreas.value.any { it.id != area.id && it.bounds().intersects(bounds) }
            if (!overlaps) manager.deleteTiles(bounds, area.minZoom, area.maxZoom)
        }
    }
}

fun OfflineAreaEntity.bounds() = GeoBounds(north, south, east, west)

val OfflineMapsViewModelFactory = viewModelFactory {
    initializer {
        val c = appContainer()
        OfflineMapsViewModel(c.offlineAreaRepository, c.offlineMapManager, c.settingsRepository, c.trailRepository)
    }
}
