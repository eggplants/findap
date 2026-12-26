package io.github.eggplants.findap.ui.list

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.eggplants.findap.R
import io.github.eggplants.findap.wifi.ScanStatus
import io.github.eggplants.findap.wifi.WifiScanner

/**
 * What keeps scans from working, each with the button that fixes it: the permission, location and
 * Wi-Fi switched off, and the throttling (which only slows them down).
 */
@Composable
fun StatusCards(status: ScanStatus, onPermissionResult: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    // Once the user refused for good, Android no longer shows the dialog: only the app's page in
    // the system settings can grant the permission then.
    var blocked by rememberSaveable { mutableStateOf(false) }
    val contract = ActivityResultContracts.RequestMultiplePermissions()
    val request =
        rememberLauncherForActivityResult(contract) { granted ->
            blocked =
                activity != null &&
                    granted.any { (permission, ok) ->
                        !ok && !activity.shouldShowRequestPermissionRationale(permission)
                    }
            onPermissionResult()
        }

    fun open(action: String) = runCatching {
        context.startActivity(Intent(action))
    }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!status.permitted) {
            StatusCard(
                Icons.Outlined.LocationOn,
                R.string.permission_title,
                R.string.permission_body,
                if (blocked) R.string.open_settings else R.string.permission_grant,
                urgent = true,
            ) {
                if (blocked) {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }
                } else {
                    request.launch(WifiScanner.permissions.toTypedArray())
                }
            }
        }
        if (!status.locationOn) {
            StatusCard(
                Icons.Default.LocationOff,
                R.string.location_off_title,
                R.string.location_off_body,
                R.string.open_settings,
                urgent = true,
            ) {
                open(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            }
        }
        if (!status.wifiOn) {
            StatusCard(
                Icons.Default.WifiOff,
                R.string.wifi_off_title,
                R.string.wifi_off_body,
                R.string.wifi_turn_on,
                urgent = true,
            ) {
                // Apps may not switch Wi-Fi on themselves since Android 10.
                open(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Settings.Panel.ACTION_WIFI
                    } else {
                        Settings.ACTION_WIFI_SETTINGS
                    },
                )
            }
        }
        if (status.ready && status.throttled) {
            StatusCard(
                Icons.Default.Speed,
                R.string.throttle_title,
                R.string.throttle_body,
                R.string.throttle_open,
                urgent = false,
            ) {
                open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            }
        }
    }
}

@Composable
private fun StatusCard(
    icon: ImageVector,
    title: Int,
    body: Int,
    action: Int,
    urgent: Boolean,
    onAction: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors =
            if (urgent) {
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            } else {
                CardDefaults.cardColors()
            },
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null)
                Text(
                    stringResource(title),
                    Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                stringResource(body),
                Modifier.padding(top = 8.dp, end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onAction, Modifier.align(Alignment.End)) {
                Text(stringResource(action))
            }
        }
    }
}
