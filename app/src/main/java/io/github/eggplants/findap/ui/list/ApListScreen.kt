package io.github.eggplants.findap.ui.list

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eggplants.findap.R
import io.github.eggplants.findap.wifi.AccessPoint
import io.github.eggplants.findap.wifi.ScanSnapshot
import io.github.eggplants.findap.wifi.WifiScanner

/** Every access point the scans hear, strongest first; picking one starts the hunt for it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApListScreen(scanner: WifiScanner, onSelect: (AccessPoint) -> Unit, onSettings: () -> Unit) {
    // Restarts the scans when a permission was granted, so that the first one need not wait for
    // the next status check.
    var generation by remember { mutableIntStateOf(0) }
    val scans = remember(generation) { scanner.scans() }
    val snapshot by
        scans.collectAsStateWithLifecycle(
            ScanSnapshot(scanner.status(), emptyList(), null, null),
        )
    ApListContent(
        snapshot,
        SystemClock.elapsedRealtime(),
        onSelect,
        onSettings,
        onPermissionResult = { generation++ },
    )
}

/** The list as it is drawn, from a snapshot alone; [nowMs] is elapsedRealtime. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApListContent(
    snapshot: ScanSnapshot,
    nowMs: Long,
    onSelect: (AccessPoint) -> Unit,
    onSettings: () -> Unit,
    onPermissionResult: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Default.Settings, stringResource(R.string.settings))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        // A BSSID may come twice, from scans of two bands at once; LazyColumn's keys must not.
        val aps =
            snapshot.results
                .sortedByDescending { it.timestampMicros }
                .distinctBy { it.bssid }
                .sortedByDescending { it.rssi }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = padding,
        ) {
            item {
                if (snapshot.status.ready && snapshot.lastRequestTaken == null) {
                    LinearProgressIndicator(Modifier.padding(horizontal = 16.dp))
                }
                StatusCards(
                    snapshot.status,
                    onPermissionResult = onPermissionResult,
                    Modifier.padding(16.dp),
                )
                if (
                    snapshot.status.ready &&
                        snapshot.lastRequestTaken == false &&
                        !snapshot.status.throttled
                ) {
                    Text(
                        stringResource(R.string.list_scan_refused),
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (snapshot.status.ready && aps.isEmpty()) {
                item {
                    Box(Modifier.padding(32.dp).fillMaxSize(), Alignment.Center) {
                        Text(
                            stringResource(R.string.list_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(aps, key = { it.bssid }) { ap ->
                ApItem(
                    ap,
                    connected = ap.bssid == snapshot.connectedBssid,
                    ageSeconds = ((nowMs - ap.timestampMicros / 1000) / 1000).toInt(),
                    onClick = { onSelect(ap) },
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ApItem(ap: AccessPoint, connected: Boolean, ageSeconds: Int, onClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        leadingContent = {
            Icon(Icons.Default.Wifi, null, tint = signalColor(ap.rssi))
        },
        overlineContent =
            if (connected) {
                { Text(stringResource(R.string.list_connected)) }
            } else {
                null
            },
        supportingContent = {
            val band = ap.band
            val channel = ap.channel
            val where =
                if (band != null && channel != null) {
                    stringResource(R.string.band_channel, band.label, channel)
                } else {
                    "${ap.frequencyMhz} MHz"
                }
            val age =
                if (ageSeconds >= 10) {
                    " · " + stringResource(R.string.list_seen_ago, ageSeconds)
                } else {
                    ""
                }
            Text("${ap.bssid} · $where$age", fontFamily = FontFamily.Monospace)
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ap.secured) {
                    Icon(
                        Icons.Default.Lock,
                        null,
                        Modifier.padding(end = 8.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.dbm, ap.rssi),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    ) {
        Text(
            ap.ssid.ifEmpty { stringResource(R.string.list_hidden_ssid) },
            fontWeight = if (connected) FontWeight.Bold else null,
        )
    }
}

/** Red for weak, through amber, to green for strong: -90 dBm and below to -40 and above. */
fun signalColor(rssi: Int): Color {
    val t = ((rssi + 90) / 50f).coerceIn(0f, 1f)
    return Color.hsv(120f * t, 0.7f, 0.85f)
}
