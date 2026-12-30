package com.xadar.app.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.xadar.app.geo.Quaternion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Follows how the phone is held, using the fused gyroscope, accelerometer and compass. */
class OrientationTracker(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: manager.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

    private val raw = FloatArray(4)
    private var target: Quaternion? = null
    private var smooth: Quaternion? = null

    val available get() = sensor != null

    private val _reliable = MutableStateFlow(true)
    /** False while the compass needs calibrating. */
    val reliable: StateFlow<Boolean> = _reliable

    fun start() {
        sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        manager.unregisterListener(this)
        target = null
        smooth = null
    }

    /**
     * Device-to-world matrix for the next frame, or null before the first reading. Small changes
     * are damped so circles do not jitter; large ones are followed at once so they do not lag.
     */
    fun frame(): DoubleArray? {
        val to = target ?: return null
        val from = smooth ?: to
        val follow = (0.12 + from.angleTo(to) * 8).coerceAtMost(1.0)
        return from.towards(to, follow).also { smooth = it }.toMatrix()
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getQuaternionFromVector(raw, event.values)
        target = Quaternion(raw[0].toDouble(), raw[1].toDouble(), raw[2].toDouble(), raw[3].toDouble())
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        _reliable.value = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
    }
}
