package com.pathfinder.map

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.modules.TileDownloader
import org.osmdroid.util.MapTileIndex
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import kotlin.coroutines.resume

/** Estado de um download de área de mapa. */
sealed interface DownloadState {
    data class Progress(val done: Int, val total: Int, val zoom: Int) : DownloadState
    data class Finished(val total: Int) : DownloadState
    data class Failed(val errors: Int) : DownloadState
}

/**
 * Baixa tiles para o cache local do osmdroid, permitindo usar o mapa sem internet durante o
 * evento: as curvas de nível (OpenTopoMap, válidas por 1 ano) e o satélite nítido da Esri
 * (válido pelo prazo do cabeçalho do serviço, 24 h).
 */
@Suppress("DEPRECATION") // CacheManagerTask do osmdroid é um AsyncTask
class OfflineMapManager(private val context: Context) {

    /**
     * Inicia o download de [bounds] entre os zooms indicados. O download é
     * cancelado se o coletor do Flow for cancelado.
     */
    fun download(
        bounds: GeoBounds,
        minZoom: Int,
        maxZoom: Int,
        source: OnlineTileSourceBase = TopoMap.OPEN_TOPO_MAP,
    ): Flow<DownloadState> = callbackFlow {
        val writer = SqlTileWriter()
        val manager = CacheManager(source, writer, minZoom, maxZoom)
        var total = 0
        val callback = object : CacheManager.CacheManagerCallback {
            override fun setPossibleTilesInArea(possible: Int) {
                total = possible
            }

            override fun downloadStarted() {
                trySend(DownloadState.Progress(0, total, minZoom))
            }

            override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) {
                trySend(DownloadState.Progress(progress, total, currentZoomLevel))
            }

            override fun onTaskComplete() {
                trySend(DownloadState.Finished(total))
                close()
            }

            override fun onTaskFailed(errors: Int) {
                trySend(DownloadState.Failed(errors))
                close()
            }
        }
        val task = manager.downloadAreaAsyncNoUI(context, bounds.toBoundingBox(), minZoom, maxZoom, callback)
        awaitClose {
            task.cancel(true)
            writer.onDetach()
        }
    }

    /**
     * Download com [workers] conexões ao mesmo tempo, para fornecedores que aceitam (o
     * satélite da Esri). O OpenTopoMap pede no máximo 2 e usa [download]. A validade de cada
     * tile vem da política da fonte (24 h na Esri).
     */
    fun downloadParallel(
        bounds: GeoBounds,
        minZoom: Int,
        maxZoom: Int,
        source: OnlineTileSourceBase,
        workers: Int = PARALLEL_WORKERS,
    ): Flow<DownloadState> = channelFlow {
        val tiles = TileMath.tiles(bounds, minZoom, maxZoom)
        val total = tiles.size
        send(DownloadState.Progress(0, total, minZoom))
        val queue = Channel<Triple<Int, Int, Int>>(Channel.UNLIMITED)
        tiles.forEach { queue.trySend(it) }
        queue.close()
        val done = AtomicInteger()
        val errors = AtomicInteger()
        val writer = SqlTileWriter()
        try {
            coroutineScope {
                repeat(workers) {
                    launch(Dispatchers.IO) {
                        val downloader = TileDownloader()
                        for ((z, x, y) in queue) {
                            ensureActive()
                            val ok = runCatching {
                                downloader.downloadTile(MapTileIndex.getTileIndex(z, x, y), writer, source) != null
                            }.getOrDefault(false)
                            if (!ok) errors.incrementAndGet()
                            val n = done.incrementAndGet()
                            if (n % PROGRESS_STEP == 0 || n == total) send(DownloadState.Progress(n, total, z))
                        }
                    }
                }
            }
        } finally {
            writer.onDetach()
        }
        send(if (errors.get() == 0) DownloadState.Finished(total) else DownloadState.Failed(errors.get()))
    }

    /** Remove do cache os tiles de uma área. */
    suspend fun deleteTiles(
        bounds: GeoBounds,
        minZoom: Int,
        maxZoom: Int,
        source: OnlineTileSourceBase = TopoMap.OPEN_TOPO_MAP,
    ) {
        val writer = SqlTileWriter()
        try {
            suspendCancellableCoroutine { cont ->
                val manager = CacheManager(source, writer, minZoom, maxZoom)
                val task = CacheManager.CacheManagerTask(
                    manager, manager.cleaningAction, bounds.toBoundingBox(), minZoom, maxZoom
                )
                task.addCallback(object : CacheManager.CacheManagerCallback {
                    override fun onTaskComplete() = cont.resume(Unit)
                    override fun onTaskFailed(errors: Int) = cont.resume(Unit)
                    override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) = Unit
                    override fun downloadStarted() = Unit
                    override fun setPossibleTilesInArea(total: Int) = Unit
                })
                manager.execute(task)
                cont.invokeOnCancellation { task.cancel(true) }
            }
        } finally {
            writer.onDetach()
        }
    }

    private fun GeoBounds.toBoundingBox() = BoundingBox(north, east, south, west)

    companion object {
        /** Limite de tiles por área, para não sobrecarregar o servidor nem o aparelho. */
        const val MAX_TILES_PER_AREA = 20_000L

        /** Tamanho médio aproximado de um tile do OpenTopoMap, para estimativa. */
        const val AVERAGE_TILE_BYTES = 25_000L

        /** Satélite nítido: até este número de tiles por vez (a cota grátis da Esri é de 2 milhões). */
        const val MAX_SATELLITE_TILES = 10_000L

        /** Zoom inicial do satélite nítido; abaixo disso a imagem da EOX já basta. */
        const val SATELLITE_MIN_ZOOM = 13

        /** Tamanho médio aproximado de um tile de satélite (JPEG). */
        const val AVERAGE_SATELLITE_TILE_BYTES = 20_000L

        /** Conexões simultâneas no download do satélite. */
        const val PARALLEL_WORKERS = 4
        private const val PROGRESS_STEP = 10
    }
}
