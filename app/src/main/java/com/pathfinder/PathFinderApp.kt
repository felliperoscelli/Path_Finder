package com.pathfinder

import android.app.Application
import com.pathfinder.map.EsriTileProvider
import com.pathfinder.map.TopoMap
import com.pathfinder.recording.Notifications
import kotlin.concurrent.thread

class PathFinderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        TopoMap.configure(this)
        // Satélite da Esri: o contrato só permite guardar pelo prazo do cabeçalho (24 h).
        thread(name = "esri-purge") { runCatching { EsriTileProvider.purgeExpired() } }
        Notifications.createChannels(this)
        container = AppContainer(this)
    }
}
