package io.github.eggplants.findap.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

sealed interface MotionEvent {
    /** Radians clockwise from an axis of the sensor's own; only its changes mean anything. */
    data class Heading(val radians: Double) : MotionEvent

    data class Step(val timeNanos: Long) : MotionEvent
}

/**
 * Steps and the heading, while collected. The heading comes from the game rotation vector
 * (gyroscope and accelerometer, no compass), which iron in walls and floors does not turn; it
 * drifts slowly instead, which a search of a few minutes does not notice. Devices without a
 * gyroscope fall back to the rotation vector with the compass.
 */
class MotionSensors(context: Context) {
    private val sensors = context.applicationContext.getSystemService(SensorManager::class.java)

    private val rotation: Sensor? =
        sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometer: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val available: Boolean
        get() = rotation != null && accelerometer != null

    fun events(): Flow<MotionEvent> = callbackFlow {
        val detector = StepDetector()
        val matrix = FloatArray(9)
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor) {
                        rotation -> {
                            SensorManager.getRotationMatrixFromVector(matrix, event.values)
                            headingOf(matrix)?.let { trySend(MotionEvent.Heading(it)) }
                        }
                        accelerometer -> {
                            // Scan results are stamped with elapsedRealtime; sensor events'
                            // own timestamps are on that clock only on most devices.
                            val now = SystemClock.elapsedRealtimeNanos()
                            val (x, y, z) = event.values
                            if (detector.onSample(now, x, y, z)) trySend(MotionEvent.Step(now))
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            }
        for (sensor in listOfNotNull(rotation, accelerometer)) {
            sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        awaitClose { sensors.unregisterListener(listener) }
    }
}
