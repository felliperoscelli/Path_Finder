package com.pathfinder.map

import android.content.Context
import android.graphics.drawable.Drawable
import org.osmdroid.tileprovider.MapTileProviderArray
import org.osmdroid.tileprovider.modules.DatabaseFileArchive
import org.osmdroid.tileprovider.modules.MapTileDownloader
import org.osmdroid.tileprovider.modules.MapTileModuleProviderBase
import org.osmdroid.tileprovider.modules.NetworkAvailabliltyCheck
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver

/**
 * Tiles de satélite da Esri: primeiro o cache do aparelho, **só se ainda estiver na validade
 * do cabeçalho** (vencido é apagado, como o contrato exige), depois a internet. Sem tile, a
 * camada fica transparente e aparece a imagem da EOX por baixo.
 */
class EsriTileProvider(context: Context) :
    MapTileProviderArray(EsriImagery.TILE_SOURCE, SimpleRegisterReceiver(context.applicationContext)) {

    private val writer = SqlTileWriter()

    init {
        mTileProviderList.add(FreshCacheModule(writer, EsriImagery.TILE_SOURCE))
        mTileProviderList.add(MapTileDownloader(EsriImagery.TILE_SOURCE, writer, NetworkAvailabliltyCheck(context.applicationContext)))
    }

    override fun getTileWriter() = writer

    override fun detach() {
        super.detach()
        writer.onDetach()
    }

    companion object {
        /** Apaga do aparelho os tiles da Esri que passaram da validade (chamado na abertura do app). */
        fun purgeExpired(now: Long = System.currentTimeMillis()) {
            val cleaner = ExpiredTileCleaner()
            try {
                cleaner.deleteExpired(EsriImagery.NAME, now)
            } finally {
                cleaner.onDetach()
            }
        }
    }
}

/** Lê do cache local só tiles dentro da validade; os vencidos são apagados na hora. */
private class FreshCacheModule(
    private val writer: SqlTileWriter,
    private val source: ITileSource,
) : MapTileModuleProviderBase(2, 40) {
    override fun getName() = "Cache Esri (só tiles válidos)"
    override fun getThreadGroupName() = "esri-cache"
    override fun getUsesDataConnection() = false
    override fun getMinimumZoomLevel() = source.minimumZoomLevel
    override fun getMaximumZoomLevel() = source.maximumZoomLevel
    override fun setTileSource(tileSource: ITileSource?) = Unit
    override fun getTileLoader(): TileLoader = Loader()

    private inner class Loader : TileLoader() {
        override fun loadTile(pMapTileIndex: Long): Drawable? {
            val expires = writer.getExpirationTimestamp(source, pMapTileIndex) ?: return null
            if (expires <= System.currentTimeMillis()) {
                writer.remove(source, pMapTileIndex)
                return null
            }
            return writer.loadTile(source, pMapTileIndex)
        }
    }
}

/** Acesso ao banco de tiles do osmdroid para apagar os vencidos de um fornecedor. */
private class ExpiredTileCleaner : SqlTileWriter() {
    fun deleteExpired(provider: String, now: Long) {
        db?.delete(
            DatabaseFileArchive.TABLE,
            "${DatabaseFileArchive.COLUMN_PROVIDER} = ? AND ${SqlTileWriter.COLUMN_EXPIRES} <= ?",
            arrayOf(provider, now.toString()),
        )
    }
}
