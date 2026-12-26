package io.github.eggplants.findap.locate

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** One reading of the access point's signal, at the place it was taken. */
data class Sample(val position: Point, val rssi: Double)

/**
 * How likely each cell of a grid is to hold the access point, from 0 to 1 (the likeliest). Cell
 * (column, row) is centred on `origin + (column, row) * step`; [values] is row by row.
 */
class LikelihoodGrid(
    val origin: Point,
    val step: Double,
    val columns: Int,
    val rows: Int,
    val values: FloatArray,
) {
    fun center(column: Int, row: Int) = Point(origin.x + column * step, origin.y + row * step)

    operator fun get(column: Int, row: Int): Float = values[row * columns + column]
}

/**
 * Where the access point most likely is. [txPower] is the fitted signal at 1 m, [exponent] the path
 * loss exponent (2 in free space, 3 to 4 indoors), [rmse] how far the readings are from the model
 * in dB, and [spread] how far the likely places are from [position] in metres.
 */
data class Estimate(
    val position: Point,
    val txPower: Double,
    val exponent: Double,
    val rmse: Double,
    val spread: Double,
    val grid: LikelihoodGrid,
)

sealed interface LocateResult {
    /** Why the readings say nothing yet, checked in this order. */
    enum class Reason {
        FEW_READINGS,
        SMALL_AREA,

        /** On a straight walk both sides of it fit the readings equally well. */
        STRAIGHT_LINE,

        /** With no change in the signal there is nothing to tell the distance by. */
        FLAT_SIGNAL,
    }

    data class NeedMore(
        val reason: Reason,
        val samples: Int,
        val extent: Double,
        val width: Double,
        val rssiRange: Double,
    ) : LocateResult

    data class Found(val estimate: Estimate) : LocateResult
}

/**
 * Fits the log-distance path loss model `rssi = P0 - 10 n log10(d)` to readings taken at known
 * places. For a candidate place of the access point, P0 and n follow by linear least squares; the
 * place itself comes from a grid search over the area around the walk, refined around the best
 * cell. The residuals of every cell make the likelihood map the hunt screen draws.
 */
object ApLocator {
    const val MIN_SAMPLES = 5

    /** The diagonal of the readings' bounding box, in metres, below which nothing is fitted. */
    const val MIN_EXTENT = 3.0

    /**
     * The [width] of the readings below which the walk counts as a straight line: 10 m straight on
     * and 3 m to the side is about 0.7 m, with 2 m to the side 0.45 m.
     */
    const val MIN_WIDTH = 0.6

    /**
     * The strongest reading less the weakest, in dB, below which nothing is fitted. Low on purpose:
     * walking around an access point in the middle of the walk changes its signal by only a few dB.
     * Wider noise than that shows as the estimate's spread instead.
     */
    const val MIN_RSSI_RANGE = 4.0

    /**
     * The height of the access point above the phone, in metres. It keeps `d` from reaching 0 at a
     * reading's own place, which would make that reading weigh without bound.
     */
    private const val HEIGHT = 1.0

    private const val MIN_EXPONENT = 1.6
    private const val MAX_EXPONENT = 6.0

    /** The exponent to use where the readings say nothing about it (all at about one distance). */
    private const val DEFAULT_EXPONENT = 3.0

    /** Below this the readings' noise is not trusted to be: RSSI wanders by a few dB anyway. */
    private const val MIN_NOISE_DB = 3.0

    private const val COARSE_CELLS = 48
    private const val FINE_CELLS = 20

    fun locate(samples: List<Sample>): LocateResult {
        val extent = extent(samples)
        val walkWidth = width(samples)
        val rssiRange =
            if (samples.isEmpty()) 0.0 else samples.maxOf { it.rssi } - samples.minOf { it.rssi }
        val reason =
            when {
                samples.size < MIN_SAMPLES -> LocateResult.Reason.FEW_READINGS
                extent < MIN_EXTENT -> LocateResult.Reason.SMALL_AREA
                walkWidth < MIN_WIDTH -> LocateResult.Reason.STRAIGHT_LINE
                rssiRange < MIN_RSSI_RANGE -> LocateResult.Reason.FLAT_SIGNAL
                else -> null
            }
        if (reason != null) {
            return LocateResult.NeedMore(reason, samples.size, extent, walkWidth, rssiRange)
        }
        val minX = samples.minOf { it.position.x }
        val maxX = samples.maxOf { it.position.x }
        val minY = samples.minOf { it.position.y }
        val maxY = samples.maxOf { it.position.y }
        // The access point may well be beyond where the user walked.
        val margin = max(10.0, extent)
        val left = minX - margin
        val bottom = minY - margin
        val width = maxX - minX + 2 * margin
        val height = maxY - minY + 2 * margin
        val step = max(width, height) / COARSE_CELLS
        val columns = (width / step).toInt() + 1
        val rows = (height / step).toInt() + 1

        val sse = DoubleArray(columns * rows)
        var best = 0
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val i = row * columns + column
                sse[i] = fit(samples, Point(left + column * step, bottom + row * step)).sse
                if (sse[i] < sse[best]) best = i
            }
        }

        // Refine around the best cell, one coarse step either way.
        val coarseBest = Point(left + (best % columns) * step, bottom + (best / columns) * step)
        val fineStep = 2 * step / FINE_CELLS
        var bestFit = fit(samples, coarseBest)
        var bestPlace = coarseBest
        for (j in 0..FINE_CELLS) {
            for (i in 0..FINE_CELLS) {
                val place =
                    Point(coarseBest.x - step + i * fineStep, coarseBest.y - step + j * fineStep)
                val f = fit(samples, place)
                if (f.sse < bestFit.sse) {
                    bestFit = f
                    bestPlace = place
                }
            }
        }

        // The residuals' variance with P0, n and the place (2) fitted, but never below the floor.
        val dof = max(1, samples.size - 4)
        val variance = max(bestFit.sse / dof, MIN_NOISE_DB * MIN_NOISE_DB)
        val minSse = sse[best]
        val values = FloatArray(sse.size)
        var weight = 0.0
        var meanX = 0.0
        var meanY = 0.0
        for (i in sse.indices) {
            val l = exp(-(sse[i] - minSse) / (2 * variance))
            values[i] = l.toFloat()
            weight += l
            meanX += l * (left + (i % columns) * step)
            meanY += l * (bottom + (i / columns) * step)
        }
        meanX /= weight
        meanY /= weight
        var spread = 0.0
        for (i in sse.indices) {
            val dx = left + (i % columns) * step - bestPlace.x
            val dy = bottom + (i / columns) * step - bestPlace.y
            spread += values[i] * (dx * dx + dy * dy)
        }
        spread = sqrt(spread / weight)

        return LocateResult.Found(
            Estimate(
                position = bestPlace,
                txPower = bestFit.txPower,
                exponent = bestFit.exponent,
                rmse = sqrt(bestFit.sse / samples.size),
                spread = max(spread, step / 2),
                grid = LikelihoodGrid(Point(left, bottom), step, columns, rows, values),
            ),
        )
    }

    /**
     * How far the readings' places spread across their main direction, in metres: the standard
     * deviation along the minor axis of their covariance. Near 0 for a straight walk.
     */
    fun width(samples: List<Sample>): Double {
        if (samples.size < 2) return 0.0
        val mx = samples.sumOf { it.position.x } / samples.size
        val my = samples.sumOf { it.position.y } / samples.size
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        for (s in samples) {
            val dx = s.position.x - mx
            val dy = s.position.y - my
            sxx += dx * dx
            syy += dy * dy
            sxy += dx * dy
        }
        sxx /= samples.size
        syy /= samples.size
        sxy /= samples.size
        val half = (sxx - syy) / 2
        val minor = (sxx + syy) / 2 - sqrt(half * half + sxy * sxy)
        return sqrt(max(0.0, minor))
    }

    /** The diagonal of the bounding box of the readings' places. */
    fun extent(samples: List<Sample>): Double {
        if (samples.isEmpty()) return 0.0
        val xs = samples.map { it.position.x }
        val ys = samples.map { it.position.y }
        return Point(xs.min(), ys.min()).distanceTo(Point(xs.max(), ys.max()))
    }

    internal data class Fit(val txPower: Double, val exponent: Double, val sse: Double)

    /** The best P0 and n with the access point at [place], and the squared error left. */
    internal fun fit(samples: List<Sample>, place: Point): Fit {
        val n = samples.size
        val x = DoubleArray(n)
        var meanX = 0.0
        var meanR = 0.0
        for (i in 0 until n) {
            val d = sqrt(samples[i].position.distanceTo(place).let { it * it } + HEIGHT * HEIGHT)
            x[i] = -10 * log10(d)
            meanX += x[i]
            meanR += samples[i].rssi
        }
        meanX /= n
        meanR /= n
        var sxx = 0.0
        var sxr = 0.0
        for (i in 0 until n) {
            sxx += (x[i] - meanX) * (x[i] - meanX)
            sxr += (x[i] - meanX) * (samples[i].rssi - meanR)
        }
        val exponent =
            if (sxx < 1e-9) DEFAULT_EXPONENT else (sxr / sxx).coerceIn(MIN_EXPONENT, MAX_EXPONENT)
        val txPower = meanR - exponent * meanX
        var sse = 0.0
        for (i in 0 until n) {
            val e = samples[i].rssi - txPower - exponent * x[i]
            sse += e * e
        }
        return Fit(txPower, exponent, sse)
    }
}
