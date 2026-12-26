package io.github.eggplants.findap.ui.hunt

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.eggplants.findap.AppContainer
import io.github.eggplants.findap.R
import io.github.eggplants.findap.locate.ApLocator
import io.github.eggplants.findap.locate.LocateResult
import io.github.eggplants.findap.locate.Measurement
import io.github.eggplants.findap.locate.Trend
import io.github.eggplants.findap.locate.trendOf
import io.github.eggplants.findap.ui.list.signalColor
import kotlinx.coroutines.delay

/**
 * The search for one access point: its signal now and how it changed, and the map of the walk with
 * where the readings put the access point.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HuntScreen(container: AppContainer, bssid: String, hunt: Int, onBack: () -> Unit) {
    // One model per hunt. The activity's store keeps the finished ones until it is destroyed;
    // they are stopped, and hold no more than a walk's points.
    val model = viewModel(key = "$bssid#$hunt") { HuntViewModel(container, bssid) }
    val state by model.state.collectAsStateWithLifecycle()
    val estimate by model.estimate.collectAsStateWithLifecycle()
    val settings by container.settings.state.collectAsStateWithLifecycle()

    LifecycleStartEffect(model) {
        model.start()
        onStopOrDispose { model.stop() }
    }
    val view = LocalView.current
    if (settings.keepScreenOn) {
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }
    // Ticks so that the age of the last reading counts up between readings.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }
    HuntContent(
        bssid,
        state,
        estimate,
        model.motionAvailable,
        now,
        onBack = onBack,
        onReset = model::reset,
    )
}

/** The hunt as it is drawn, from its state alone; [nowMs] is elapsedRealtime. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HuntContent(
    bssid: String,
    state: HuntState,
    estimate: LocateResult?,
    motionAvailable: Boolean,
    nowMs: Long,
    onBack: () -> Unit,
    onReset: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = {
                    Column {
                        Text(
                            state.latest?.ssid?.ifEmpty { null }
                                ?: stringResource(R.string.list_hidden_ssid),
                            maxLines = 1,
                        )
                        Text(
                            bssid,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onReset) {
                        Icon(Icons.Default.RestartAlt, stringResource(R.string.hunt_reset))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SignalCard(state, nowMs)
            Card(Modifier.fillMaxWidth().weight(1f)) {
                HuntMap(
                    state.path,
                    state.heading,
                    state.measurements,
                    (estimate as? LocateResult.Found)?.estimate,
                    Modifier.fillMaxSize(),
                )
            }
            EstimateText(estimate, state)
            Text(
                stringResource(
                    if (motionAvailable) {
                        R.string.hunt_map_hint
                    } else {
                        R.string.hunt_sensors_missing
                    },
                ),
                Modifier.padding(bottom = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SignalCard(state: HuntState, now: Long) {
    val latest = state.latest
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    latest?.let { stringResource(R.string.dbm, it.rssi) }
                        ?: stringResource(R.string.hunt_not_seen),
                    style =
                        if (latest != null) {
                            MaterialTheme.typography.displayMedium
                        } else {
                            MaterialTheme.typography.headlineSmall
                        },
                    fontWeight = FontWeight.Bold,
                    color =
                        latest?.let { signalColor(it.rssi) } ?: MaterialTheme.colorScheme.onSurface,
                )
                if (latest != null) {
                    val age = ((now - latest.timestampMicros / 1000) / 1000).coerceAtLeast(0)
                    Text(
                        stringResource(R.string.hunt_age, age.toInt()),
                        Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrendChip(state.measurements)
                Text(
                    stringResource(
                        when {
                            state.connected -> R.string.hunt_source_connected
                            state.throttled -> R.string.hunt_source_scan_throttled
                            else -> R.string.hunt_source_scan
                        },
                    ),
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                )
            }
            Sparkline(state.measurements, Modifier.fillMaxWidth().height(48.dp))
        }
    }
}

@Composable
private fun TrendChip(measurements: List<Measurement>) {
    val trend = trendOf(measurements.map { it.rssi }) ?: return
    val (icon, label) =
        when (trend) {
            Trend.WARMER -> Icons.AutoMirrored.Filled.TrendingUp to R.string.hunt_warmer
            Trend.COLDER -> Icons.AutoMirrored.Filled.TrendingDown to R.string.hunt_colder
            Trend.STEADY -> Icons.AutoMirrored.Filled.TrendingFlat to R.string.hunt_steady
        }
    AssistChip(
        onClick = {},
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, null) },
    )
}

/** The last readings, -100 dBm at the bottom and -30 at the top. */
@Composable
private fun Sparkline(measurements: List<Measurement>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val recent = measurements.takeLast(60)
    Canvas(modifier) {
        if (recent.size < 2) return@Canvas

        fun y(rssi: Int) = size.height * (1 - ((rssi + 100) / 70f).coerceIn(0f, 1f))
        val dx = size.width / (recent.size - 1)
        val line = Path()
        recent.forEachIndexed { i, m ->
            if (i == 0) line.moveTo(0f, y(m.rssi)) else line.lineTo(i * dx, y(m.rssi))
        }
        drawPath(line, color, style = Stroke(2.dp.toPx()))
        drawCircle(color, 3.dp.toPx(), Offset((recent.size - 1) * dx, y(recent.last().rssi)))
    }
}

@Composable
private fun EstimateText(result: LocateResult?, state: HuntState) {
    val text =
        when (result) {
            is LocateResult.Found -> {
                val e = result.estimate
                stringResource(
                    R.string.hunt_estimate,
                    e.position.distanceTo(state.path.last()),
                    e.spread,
                )
            }
            is LocateResult.NeedMore ->
                when (result.reason) {
                    LocateResult.Reason.FEW_READINGS,
                    LocateResult.Reason.SMALL_AREA ->
                        stringResource(
                            R.string.hunt_need_more,
                            result.samples,
                            ApLocator.MIN_SAMPLES,
                            result.extent,
                            ApLocator.MIN_EXTENT,
                        )
                    LocateResult.Reason.STRAIGHT_LINE -> stringResource(R.string.hunt_straight_line)
                    LocateResult.Reason.FLAT_SIGNAL ->
                        stringResource(R.string.hunt_flat_signal, result.rssiRange)
                }
            null -> stats(state)
        }
    Column {
        Text(text, style = MaterialTheme.typography.titleSmall)
        if (result != null) {
            Text(
                stats(state),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun stats(state: HuntState): String =
    pluralStringResource(R.plurals.hunt_steps, state.steps, state.steps) +
        " · " +
        pluralStringResource(
            R.plurals.hunt_readings,
            state.measurements.size,
            state.measurements.size,
        )
