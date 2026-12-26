package io.github.eggplants.findap.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/** What stands between the app and scan results. */
data class ScanStatus(
    val permitted: Boolean,
    val locationOn: Boolean,
    val wifiOn: Boolean,
    /** Android's limit of 4 scans in 2 minutes for an app (9 and later). */
    val throttled: Boolean,
) {
    val ready: Boolean
        get() = permitted && locationOn && wifiOn
}

data class ScanSnapshot(
    val status: ScanStatus,
    val results: List<AccessPoint>,
    /** Whether Android took the latest scan request; null before the first. */
    val lastRequestTaken: Boolean?,
    val connectedBssid: String?,
)

/** The connection's access point and its signal now. */
data class Connection(val bssid: String, val rssi: Int, val timeNanos: Long)

/**
 * Wi-Fi scans as flows that run while they are collected, so a screen scans only while it is on
 * screen. The calls need the permissions the UI asks for first; without them Android throws or
 * answers with nothing, which is caught and shown as not [ScanStatus.permitted].
 */
@SuppressLint("MissingPermission")
class WifiScanner(context: Context) {
    private val app = context.applicationContext
    private val wifi = app.getSystemService(WifiManager::class.java)
    private val location = app.getSystemService(LocationManager::class.java)

    /** When a scan was last asked for (elapsedRealtime), by any collector. Main thread only. */
    private var lastRequestMs: Long? = null

    fun status() =
        ScanStatus(
            permitted = has(Manifest.permission.ACCESS_FINE_LOCATION),
            locationOn = LocationManagerCompat.isLocationEnabled(location),
            wifiOn = wifi.isWifiEnabled,
            throttled =
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> wifi.isScanThrottleEnabled
                    else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                },
        )

    /**
     * Asks for a scan now and then and sends every result that comes, those of scans other apps or
     * the system asked for too. With throttling on, asking more often than every 30 seconds only
     * gets refused.
     */
    fun scans(): Flow<ScanSnapshot> = callbackFlow {
        var lastTaken: Boolean? = null

        fun publish() {
            trySend(ScanSnapshot(status(), results(), lastTaken, connection()?.bssid))
        }
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = publish()
            }
        ContextCompat.registerReceiver(
            app,
            receiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        launch {
            while (true) {
                // Checked often, so that the cards follow the settings the user changes; scans
                // are asked for at their own pace, counted across collectors, since a new
                // screen collecting must not spend another of the 4 throttled scans.
                val status = status()
                val now = SystemClock.elapsedRealtime()
                val interval = if (status.throttled) THROTTLED_INTERVAL_MS else INTERVAL_MS
                val last = lastRequestMs
                if (status.ready && (last == null || now - last >= interval)) {
                    lastRequestMs = now
                    @Suppress("DEPRECATION")
                    lastTaken = runCatching { wifi.startScan() }.getOrDefault(false)
                }
                publish()
                delay(POLL_MS)
            }
        }
        awaitClose { app.unregisterReceiver(receiver) }
    }

    /** The connection's RSSI every [CONNECTION_INTERVAL_MS], which no throttling slows down. */
    fun connections(): Flow<Connection?> = flow {
        while (true) {
            emit(connection())
            delay(CONNECTION_INTERVAL_MS)
        }
    }

    private fun results(): List<AccessPoint> = runCatching {
        wifi.scanResults.orEmpty().map(::toAccessPoint)
    }
        .getOrDefault(emptyList())

    private fun connection(): Connection? {
        // Deprecated for NetworkCallback's TransportInfo, which reports only on changes; the
        // hunt wants the RSSI at a steady pace.
        @Suppress("DEPRECATION")
        val info = runCatching { wifi.connectionInfo }.getOrNull() ?: return null
        val bssid = info.bssid ?: return null
        // What Android answers without the location permission or connection.
        if (bssid == "02:00:00:00:00:00" || info.networkId == -1) return null
        return Connection(bssid.lowercase(), info.rssi, SystemClock.elapsedRealtimeNanos())
    }

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        /** Android's maximum for an app is 4 in 2 minutes, while throttled. */
        const val THROTTLED_INTERVAL_MS = 30_000L
        const val INTERVAL_MS = 3_000L

        /** How often the status is checked and sent. */
        const val POLL_MS = 3_000L
        const val CONNECTION_INTERVAL_MS = 2_000L

        /** The coarse one must be asked for with the precise one; only the precise one counts. */
        val permissions =
            listOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
            )
    }
}

private fun toAccessPoint(r: ScanResult): AccessPoint {
    val ssid =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            r.wifiSsid?.toString()
        } else {
            legacySsid(r)
        }
    val capabilities = r.capabilities.orEmpty()
    return AccessPoint(
        bssid = r.BSSID.lowercase(),
        ssid = cleanSsid(ssid),
        frequencyMhz = r.frequency,
        rssi = r.level,
        timestampMicros = r.timestamp,
        secured = listOf("WEP", "PSK", "SAE", "EAP", "OWE").any { it in capabilities },
    )
}

@Suppress("DEPRECATION") // For ScanResult.getWifiSsid, which Android 12 and older lack.
private fun legacySsid(r: ScanResult): String? = r.SSID
