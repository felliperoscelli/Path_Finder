package com.pathfinder.net

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.pathfinder.PathFinderApp
import com.pathfinder.recording.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Mantém a rede local (Nearby) ligada em segundo plano durante o evento. */
class MeshService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as PathFinderApp).container }
    private var watcher: Job? = null
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    @Volatile private var locationAllowed = false
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { container.networkHub.publishMyPosition(it, batteryPercent()) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground("Ligando a rede…")
        if (intent?.action == ACTION_RESTART) {
            // Novo código do evento ou nome: religa a rede com os dados atuais.
            watcher?.cancel()
            watcher = null
            container.nearby.stop()
        }
        if (intent?.action == ACTION_STOP) {
            container.cloudRelay.stop()
            container.nearby.stop()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (watcher == null) {
            watcher = scope.launch {
                val s = container.settingsRepository.current()
                shareLocation(s.positionIntervalSeconds * 1000L)
                // Internet só com o consentimento e com código do evento (sem código, misturaria eventos).
                launch {
                    container.settingsRepository.settings
                        .map { if (it.cloudSharing) EventCode.normalize(it.eventCode) else "" }
                        .distinctUntilChanged()
                        .collect { code -> if (code.isEmpty()) container.cloudRelay.stop() else container.cloudRelay.start(code) }
                }
                container.mesh.eventCode = EventCode.normalize(s.eventCode)
                container.nearby.start(s.userName, s.role.name, s.eventCode)
                container.nearby.state.collect { state ->
                    val n = state.connected.size
                    val text = when {
                        state.error != null -> state.error
                        n == 0 -> "Procurando aparelhos…"
                        n == 1 -> "1 aparelho conectado"
                        else -> "$n aparelhos conectados"
                    }
                    getSystemService(NotificationManager::class.java)
                        .notify(Notifications.ID_NETWORK, Notifications.network(this@MeshService, text))
                }
            }
        }
        // Se o sistema encerrar o processo, o serviço volta e religa a rede.
        return START_STICKY
    }

    private fun goForeground(text: String) {
        val notification = Notifications.network(this, text)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            startForeground(Notifications.ID_NETWORK, notification)
            return
        }
        val device = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        locationAllowed = hasLocationPermission() && try {
            ServiceCompat.startForeground(this, Notifications.ID_NETWORK, notification, device or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            true
        } catch (e: SecurityException) {
            // Religado pelo sistema com o app fechado: o Android 14 não deixa usar o GPS assim.
            false
        }
        if (!locationAllowed) ServiceCompat.startForeground(this, Notifications.ID_NETWORK, notification, device)
    }

    /** Com a rede ligada, a posição deste aparelho vai para o grupo (fora da navegação). */
    @Suppress("MissingPermission") // verificado em goForeground()
    private fun shareLocation(intervalMs: Long) {
        if (!locationAllowed) return
        fused.removeLocationUpdates(locationCallback)
        val request = LocationRequest.Builder(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs)
            .build()
        fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun batteryPercent(): Int? =
        getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }

    override fun onDestroy() {
        fused.removeLocationUpdates(locationCallback)
        container.cloudRelay.stop()
        container.nearby.stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.pathfinder.net.STOP"
        const val ACTION_RESTART = "com.pathfinder.net.RESTART"

        /** Religa a rede, se estiver ligada (ex.: depois de mudar o código do evento). */
        fun restartIfRunning(context: Context, running: Boolean) {
            if (running) {
                ContextCompat.startForegroundService(context, Intent(context, MeshService::class.java).setAction(ACTION_RESTART))
            }
        }

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, MeshService::class.java))

        fun stop(context: Context) {
            context.startService(Intent(context, MeshService::class.java).setAction(ACTION_STOP))
        }
    }
}
