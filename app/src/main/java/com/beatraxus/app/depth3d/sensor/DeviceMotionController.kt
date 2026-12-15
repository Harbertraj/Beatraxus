package com.beatraxus.app.depth3d.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager

/**
 * Turns the way the phone is held into a view position for Motion Parallax: [onView] gets x and y, each -1..1, where
 * 0, 0 is "as it was held a moment ago". The reference follows the phone slowly, so holding it still in a new pose
 * brings the picture back to the centre and the effect only shows the movement.
 *
 * Uses the game rotation vector (gyroscope and accelerometer, no compass), which is steady and not disturbed by
 * magnets. Start it only while the effect is in use; it is a continuous sensor.
 */
class DeviceMotionController(
    private val context: Context,
    private val onView: (x: Float, y: Float) -> Unit
) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation = FloatArray(9)
    private val remapped = FloatArray(9)
    private val orientation = FloatArray(3)
    private var referenceRoll = 0f
    private var referencePitch = 0f
    private var hasReference = false
    private var running = false

    fun start(): Boolean {
        if (running) return true
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: return false
        hasReference = false
        running = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        return running
    }

    fun stop() {
        if (!running) return
        manager.unregisterListener(this)
        running = false
        onView(0f, 0f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotation, event.values)
        // Axes that follow the screen, so tilting means the same in portrait and in landscape.
        val (axisX, axisY) = when (displayRotation()) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(rotation, axisX, axisY, remapped)
        SensorManager.getOrientation(remapped, orientation)
        val pitch = orientation[1]
        val roll = orientation[2]
        if (!hasReference) {
            referencePitch = pitch
            referenceRoll = roll
            hasReference = true
        }
        // Turning the right edge away from you (positive roll) moves your eye to the left of the screen's axis, and
        // tipping the top edge away (positive pitch) moves it below the axis: both flip the sign.
        val x = (-(roll - referenceRoll) / RANGE_RADIANS).coerceIn(-1f, 1f)
        val y = (-(pitch - referencePitch) / RANGE_RADIANS).coerceIn(-1f, 1f)
        referenceRoll += (roll - referenceRoll) * FOLLOW
        referencePitch += (pitch - referencePitch) * FOLLOW
        onView(x, y)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int =
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation

    companion object {
        /** A tilt of about 12 degrees moves the view all the way to the side. */
        private const val RANGE_RADIANS = 0.21f
        /** Share of the difference the reference follows per sensor reading (about two seconds to settle). */
        private const val FOLLOW = 0.012f

        fun isAvailable(context: Context): Boolean =
            (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
                .getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null
    }
}
