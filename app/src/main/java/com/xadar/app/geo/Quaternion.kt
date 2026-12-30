package com.xadar.app.geo

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

data class Quaternion(val w: Double, val x: Double, val y: Double, val z: Double) {
    private fun dot(o: Quaternion) = w * o.w + x * o.x + y * o.y + z * o.z

    /** Rotation in radians between two orientations. */
    fun angleTo(o: Quaternion): Double = 2 * acos(abs(dot(o)).coerceAtMost(1.0))

    /** Part of the way to [o]: 0 stays here, 1 arrives. */
    fun towards(o: Quaternion, t: Double): Quaternion {
        // q and -q are the same orientation, so blend towards the nearer one.
        val s = if (dot(o) < 0) -t else t
        val k = 1 - t
        val a = w * k + o.w * s
        val b = x * k + o.x * s
        val c = y * k + o.y * s
        val d = z * k + o.z * s
        val n = sqrt(a * a + b * b + c * c + d * d)
        return if (n < 1e-9) o else Quaternion(a / n, b / n, c / n, d / n)
    }

    fun toMatrix() = doubleArrayOf(
        1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y),
        2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x),
        2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y),
    )
}
