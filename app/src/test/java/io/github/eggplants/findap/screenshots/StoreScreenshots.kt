package io.github.eggplants.findap.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.eggplants.findap.R
import io.github.eggplants.findap.locate.ApLocator
import io.github.eggplants.findap.locate.Measurement
import io.github.eggplants.findap.locate.Point
import io.github.eggplants.findap.locate.Sample
import io.github.eggplants.findap.ui.hunt.HuntContent
import io.github.eggplants.findap.ui.hunt.HuntState
import io.github.eggplants.findap.ui.list.ApListContent
import io.github.eggplants.findap.ui.theme.FindapTheme
import io.github.eggplants.findap.wifi.AccessPoint
import io.github.eggplants.findap.wifi.ScanSnapshot
import io.github.eggplants.findap.wifi.ScanStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The store listing's icon and phone screenshots, drawn from made-up scans and a made-up walk
 * through the real screens and the real [ApLocator]. 360 x 800 dp at xxhdpi is 1080 x 2400 px. Run
 * with `mise run screenshots`; other test runs leave this class out.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
class StoreScreenshots {
    @get:Rule val compose = createComposeRule()

    @Test
    fun icon() {
        // The adaptive icon's inner 72 of 108 dp, what launchers show, on its background.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(ContextCompat.getColor(context, R.color.icon_background))
        val full = size * 108 / 72
        val inset = (full - size) / 2
        ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)!!.apply {
            setBounds(-inset, -inset, full - inset, full - inset)
            draw(canvas)
        }
        bitmap.captureRoboImage("$IMAGES/icon.png")
    }

    @Test
    fun list() =
        shoot(1) {
            ApListContent(
                ScanSnapshot(
                    READY,
                    accessPoints,
                    lastRequestTaken = true,
                    connectedBssid = HOME_5G,
                ),
                NOW_MS,
                onSelect = {},
                onSettings = {},
                onPermissionResult = {},
            )
        }

    @Test fun walking() = shoot(2) { Hunt(readingsUpTo = 6) }

    @Test fun found() = shoot(3) { Hunt(readingsUpTo = null) }

    @Test fun foundDark() = shoot(4, darkTheme = true) { Hunt(readingsUpTo = null) }

    private fun shoot(
        number: Int,
        darkTheme: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        compose.setContent {
            FindapTheme(darkTheme = darkTheme, dynamicColor = false, content = content)
        }
        compose.onRoot().captureRoboImage("$IMAGES/phoneScreenshots/$number.png")
    }

    /** The hunt for the mesh node, with the first [readingsUpTo] readings or all of them. */
    @androidx.compose.runtime.Composable
    private fun Hunt(readingsUpTo: Int?) {
        val readings = readingsUpTo?.let { walk.measurements.take(it) } ?: walk.measurements
        val lastTime = readings.last().timeNanos
        val path = walk.path.filter { it.first <= lastTime }.map { it.second }
        val target = accessPoints.first { it.bssid == MESH }
        HuntContent(
            bssid = MESH,
            state =
                HuntState(
                    latest =
                        target.copy(rssi = readings.last().rssi, timestampMicros = lastTime / 1000),
                    path = path,
                    heading = walk.headingAt(path.size - 1),
                    measurements = readings,
                    steps = path.size - 1,
                ),
            estimate = ApLocator.locate(readings.map { Sample(it.position, it.rssi.toDouble()) }),
            motionAvailable = true,
            nowMs = lastTime / 1_000_000 + 1_000,
            onBack = {},
            onReset = {},
        )
    }

    /**
     * A walk of 0.7 m steps: 13 ahead, 9 to the right and 3 ahead again, swaying a little, with a
     * reading every other step from an access point at [AP] whose signal follows the path loss
     * model, give or take 2 dB.
     */
    private class Walk {
        val path = mutableListOf<Pair<Long, Point>>()
        private val headings = mutableListOf<Double>()
        val measurements = mutableListOf<Measurement>()

        init {
            val random = Random(7)
            var place = Point.ORIGIN
            var time = START_NANOS
            path += time to place
            headings += 0.0
            val legs = listOf(13 to 0.0, 9 to PI / 2, 3 to 0.0)
            var step = 0
            for ((count, heading) in legs) {
                repeat(count) {
                    val sway = 0.08 * sin(step * 1.3)
                    place += Point(0.7 * sin(heading + sway), 0.7 * cos(heading + sway))
                    time += 700_000_000L
                    step++
                    path += time to place
                    headings += heading + sway
                    if (step % 2 == 1) {
                        val d = sqrt(place.distanceTo(AP).let { it * it } + 1.0)
                        val rssi = -38 - 30 * log10(d) + random.nextDouble(-2.0, 2.0)
                        measurements += Measurement(time, place, rssi.toInt())
                    }
                }
            }
        }

        fun headingAt(index: Int) = headings[index]
    }

    private companion object {
        const val IMAGES = "../fastlane/metadata/android/en-US/images"
        const val NOW_MS = 3_600_000L
        const val START_NANOS = 3_000_000_000_000L
        const val HOME_5G = "02:5e:3a:41:9c:12"
        const val MESH = "02:5e:3a:41:d7:32"
        val AP = Point(9.0, 15.0)

        val walk = Walk()

        val READY =
            ScanStatus(permitted = true, locationOn = true, wifiOn = true, throttled = false)

        fun ap(
            bssid: String,
            ssid: String,
            mhz: Int,
            rssi: Int,
            ageS: Int,
            secured: Boolean = true,
        ) = AccessPoint(bssid, ssid, mhz, rssi, (NOW_MS - ageS * 1000L) * 1000, secured)

        val accessPoints =
            listOf(
                ap(HOME_5G, "Home", 5180, -47, 1),
                ap("02:5e:3a:41:9c:11", "Home", 2437, -53, 1),
                ap(MESH, "Home", 5500, -66, 2),
                ap("02:5e:3a:41:d7:31", "Home", 2437, -70, 2),
                ap("0a:91:c4:22:0e:7b", "Office-Guest", 5745, -72, 3),
                ap("12:7f:08:b3:51:a0", "", 2462, -77, 3),
                ap("02:3d:8a:6f:14:c9", "DIRECT-4F-Printer", 2412, -81, 4),
                ap("06:c2:19:e8:72:5d", "Cafe Free Wi-Fi", 2412, -86, 15, secured = false),
                ap("0e:44:b7:90:2a:e6", "Neighbour 6G", 6115, -89, 21),
            )
    }
}
