package com.xadar.app.geo

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Turns world directions into camera directions.
 *
 * [rotation] is the row-major device-to-world matrix from Android's rotation vector sensor, where
 * world x is east, y north and z up. The rear camera looks along the device's -z axis.
 * [displayDegrees] is how far the screen content is rotated from the natural orientation.
 */
class CameraPose(private val rotation: DoubleArray, private val displayDegrees: Int) {

    /** x right on screen, y up on screen, z forward out of the rear camera. */
    fun toCamera(world: Vec3): Vec3 {
        val r = rotation
        val dx = r[0] * world.x + r[3] * world.y + r[6] * world.z
        val dy = r[1] * world.x + r[4] * world.y + r[7] * world.z
        val dz = r[2] * world.x + r[5] * world.y + r[8] * world.z
        return when (displayDegrees) {
            90 -> Vec3(-dy, dx, -dz)
            180 -> Vec3(-dx, -dy, -dz)
            270 -> Vec3(dy, -dx, -dz)
            else -> Vec3(dx, dy, -dz)
        }
    }
}

/** What the camera image looks like on screen; derived from the lens and sensor size. */
data class Lens(
    val focalMm: Double,
    val sensorLongMm: Double,
    val sensorShortMm: Double,
    /** Long side divided by short side of the preview stream. */
    val imageAspect: Double,
    /** Degrees the sensor is mounted relative to the device's natural orientation. */
    val sensorOrientation: Int,
) {
    /** Focal length in view pixels, for a preview that is scaled to fill the view and cropped. */
    fun focalPx(viewWidth: Double, viewHeight: Double, displayDegrees: Int): Double {
        // A stream wider than the sensor uses its full length; a narrower one is cropped.
        val usedLongMm = min(sensorLongMm, sensorShortMm * imageAspect)
        val longIsVertical = abs(sensorOrientation - displayDegrees) % 180 == 90
        val along = if (longIsVertical) viewHeight else viewWidth
        val across = if (longIsVertical) viewWidth else viewHeight
        return focalMm / usedLongMm * max(along, across * imageAspect)
    }

    companion object {
        /** A typical phone main camera, for devices that do not report their lens. */
        val TYPICAL = Lens(5.4, 7.0, 5.25, 16.0 / 9.0, 90)
    }
}

object Projection {
    /** Offset in pixels from the view centre (y down), or null if behind the camera. */
    fun project(camera: Vec3, focalPx: Double): Pair<Double, Double>? {
        if (camera.z < 0.05) return null
        return camera.x / camera.z * focalPx to -camera.y / camera.z * focalPx
    }

    /**
     * Unit screen direction (y down) in which to turn the phone to reach an off-screen target.
     *
     * For targets ahead, that is simply where they lie. For targets behind, the shortest turn may
     * be over the top of your head, so the vertical part is faded out and the arrow says left or
     * right instead. That does not apply when the camera points near straight up or down.
     */
    fun turnDirection(camera: Vec3, worldUp: Vec3): Pair<Double, Double> {
        var x = camera.x
        var y = camera.y
        val level = hypot(worldUp.x, worldUp.y)
        if (camera.z < 0 && level > 1e-6) {
            val ux = worldUp.x / level
            val uy = worldUp.y / level
            val vertical = x * ux + y * uy
            val fade = min(1.0, -camera.z * 2) * level
            x -= vertical * fade * ux
            y -= vertical * fade * uy
        }
        val n = hypot(x, y)
        return if (n < 1e-9) 1.0 to 0.0 else x / n to -y / n
    }
}
