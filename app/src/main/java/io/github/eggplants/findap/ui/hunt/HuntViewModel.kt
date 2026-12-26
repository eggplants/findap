package io.github.eggplants.findap.ui.hunt

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.eggplants.findap.AppContainer
import io.github.eggplants.findap.locate.ApLocator
import io.github.eggplants.findap.locate.HuntSession
import io.github.eggplants.findap.locate.LocateResult
import io.github.eggplants.findap.locate.Measurement
import io.github.eggplants.findap.locate.Point
import io.github.eggplants.findap.motion.MotionEvent
import io.github.eggplants.findap.wifi.AccessPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the hunt screen draws: a copy of the session's state, taken after every change. */
data class HuntState(
    val latest: AccessPoint? = null,
    /** Whether the target is the access point connected to, which updates without scans. */
    val connected: Boolean = false,
    val throttled: Boolean = false,
    val path: List<Point> = listOf(Point.ORIGIN),
    val heading: Double = 0.0,
    val measurements: List<Measurement> = emptyList(),
    val steps: Int = 0,
    /** Bumped on every reset, so that the estimate of an old session is never shown. */
    val generation: Int = 0,
)

/**
 * Runs one hunt for [bssid] while the screen is started ([start] / [stop]): scans, the connection's
 * RSSI, steps and heading all go into a [HuntSession]. The session is kept while the screen is
 * stopped, so a glance at another app does not lose the walk, though the steps taken meanwhile are.
 */
class HuntViewModel(private val container: AppContainer, val bssid: String) : ViewModel() {
    private var session = HuntSession(bssid, SystemClock.elapsedRealtimeNanos())
    private var generation = 0
    private var connected = false
    private var throttled = container.scanner.status().throttled
    private var job: Job? = null

    private val _state = MutableStateFlow(HuntState())
    val state: StateFlow<HuntState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val estimate: StateFlow<LocateResult?> =
        _state
            .distinctUntilChangedBy { it.generation to it.measurements.size }
            .mapLatest { s ->
                val samples = session.samples()
                withContext(Dispatchers.Default) { ApLocator.locate(samples) }
                    .takeIf { s.generation == generation }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val motionAvailable: Boolean
        get() = container.motion.available

    fun start() {
        if (job != null) return
        job = viewModelScope.launch {
            launch {
                container.scanner.scans().collect { snapshot ->
                    throttled = snapshot.status.throttled
                    session.onScan(snapshot.results)
                    publish()
                }
            }
            launch {
                container.scanner.connections().collect { c ->
                    connected = c?.bssid == bssid
                    if (c != null && connected && session.onConnectedRssi(c.rssi, c.timeNanos)) {
                        publish()
                    }
                }
            }
            launch {
                container.motion.events().collect { event ->
                    when (event) {
                        is MotionEvent.Heading -> if (session.onHeading(event.radians)) publish()
                        is MotionEvent.Step -> {
                            session.onStep(
                                event.timeNanos,
                                container.settings.state.value.stepLength.toDouble(),
                            )
                            publish()
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Forgets the walk and the readings; the way the user faces now becomes up on the map. */
    fun reset() {
        // Keep showing the signal: it is what the user looks at while turning to start again.
        session = HuntSession(bssid, SystemClock.elapsedRealtimeNanos(), session.latest)
        generation++
        publish()
    }

    private fun publish() {
        _state.value =
            HuntState(
                latest = session.latest,
                connected = connected,
                throttled = throttled,
                path = session.track.path.map { it.point },
                heading = session.heading,
                measurements = session.measurements,
                steps = session.track.steps,
                generation = generation,
            )
    }
}
