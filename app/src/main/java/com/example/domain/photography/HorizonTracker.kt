package com.example.domain.photography

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure math helper + Android accelerometer/gravity horizon tracker.
 * Uses DisplayManager to safely handle display rotation across API 24-37+.
 */
object HorizonMath {
    const val FLAT_XY_THRESHOLD = 1.5f

    /**
     * Returns true when the phone is lying nearly flat (face up or down), where
     * in-plane roll angle becomes numerically unstable from sensor noise.
     */
    fun isFlat(gx: Float, gy: Float): Boolean = hypot(gx, gy) < FLAT_XY_THRESHOLD

    /**
     * Computes horizon roll angle in degrees from gravity vector (gx, gy) and display rotation.
     * Returns 0° when the phone horizon is level or lying flat.
     */
    fun computeRollDegrees(gx: Float, gy: Float, displayRotation: Int): Float {
        if (isFlat(gx, gy)) return 0f
        val rawRad = atan2(gx.toDouble(), gy.toDouble())
        val rawDeg = Math.toDegrees(rawRad).toFloat()
        val adjusted = when (displayRotation) {
            Surface.ROTATION_90 -> rawDeg - 90f
            Surface.ROTATION_180 -> rawDeg - 180f
            Surface.ROTATION_270 -> rawDeg + 90f
            else -> rawDeg
        }
        return normalizeRoll(adjusted)
    }

    fun normalizeRoll(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }
}

class HorizonTracker(
    private val context: Context,
    private val onRollChanged: (Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private var smoothedRoll = 0f
    private var active = false

    fun start() {
        if (active) return
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        active = true
    }

    fun stop() {
        if (!active) return
        sensorManager?.unregisterListener(this)
        active = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val e = event ?: return
        val gx = e.values[0]
        val gy = e.values[1]
        if (HorizonMath.isFlat(gx, gy)) {
            smoothedRoll = 0f
            onRollChanged(0f)
            return
        }
        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val roll = HorizonMath.computeRollDegrees(gx, gy, rotation)
        val delta = HorizonMath.normalizeRoll(roll - smoothedRoll)
        smoothedRoll = HorizonMath.normalizeRoll(smoothedRoll + 0.22f * delta)
        onRollChanged((smoothedRoll * 10f).roundToInt() / 10f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
