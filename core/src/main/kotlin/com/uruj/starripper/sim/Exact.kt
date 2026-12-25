package com.uruj.starripper.sim

import kotlin.math.floor

/*
 * Sine and friends, worked out with nothing but plus, minus, times and divide.
 * Those four give the same bits on every phone and every computer. The system's own versions may differ in the last digit,
 * and in a sky full of swings one last digit is a different run a few seconds later. So a flight written down on a phone
 * flies exactly the same way anywhere else.
 */
private const val HALF_PI_HI = 1.5707963267341256
private const val HALF_PI_LO = 6.077100506506192e-11
private const val LN2_HI = 0.6931471803691238
private const val LN2_LO = 1.9082149292705877e-10

private fun sinPart(r: Double): Double { val z = r * r; return r + r * z * (-1.0 / 6 + z * (1.0 / 120 + z * (-1.0 / 5040 + z * (1.0 / 362880 + z * (-1.0 / 39916800 + z * (1.0 / 6227020800.0)))))) }
private fun cosPart(r: Double): Double { val z = r * r; return 1.0 + z * (-0.5 + z * (1.0 / 24 + z * (-1.0 / 720 + z * (1.0 / 40320 + z * (-1.0 / 3628800 + z * (1.0 / 479001600.0 + z * (-1.0 / 87178291200.0))))))) }
private fun wave(a: Double, shift: Int): Float {
    val k = floor(a / (HALF_PI_HI + HALF_PI_LO) + 0.5); val r = a - k * HALF_PI_HI - k * HALF_PI_LO
    return when ((k.toLong() + shift).toInt() and 3) { 0 -> sinPart(r); 1 -> cosPart(r); 2 -> -sinPart(r); else -> -cosPart(r) }.toFloat()
}
internal fun sin(a: Float): Float = wave(a.toDouble(), 0)
internal fun cos(a: Float): Float = wave(a.toDouble(), 1)

private fun atanPart(z0: Double): Double {          // z0 from 0 to 1
    val far = z0 > 0.41421356237309503; val z = if (far) (z0 - 1.0) / (z0 + 1.0) else z0; val q = z * z
    var s = 0.0; var n = 25; while (n >= 1) { s = (if (n and 2 == 0) 1.0 else -1.0) / n + q * s; n -= 2 }
    return z * s + (if (far) 0.7853981633974483 else 0.0)
}
internal fun atan2(y: Float, x: Float): Float {
    val a = if (x < 0f) -x.toDouble() else x.toDouble(); val b = if (y < 0f) -y.toDouble() else y.toDouble()
    if (a == 0.0 && b == 0.0) return 0f
    var t = if (b <= a) atanPart(b / a) else 1.5707963267948966 - atanPart(a / b)
    if (x < 0f) t = 3.141592653589793 - t
    return (if (y < 0f) -t else t).toFloat()
}

private fun expOf(a: Double): Double {
    if (a < -700.0) return 0.0
    val x = if (a > 700.0) 700.0 else a
    val k = floor(x / (LN2_HI + LN2_LO) + 0.5); val r = x - k * LN2_HI - k * LN2_LO
    var s = 1.0; var n = 13; while (n >= 1) { s = 1.0 + s * r / n; n-- }
    return s * Double.fromBits((k.toLong() + 1023L) shl 52)
}
private fun lnOf(a: Double): Double {          // a above 0, and never a denormal
    val bits = a.toRawBits(); var k = ((bits ushr 52) and 0x7ff).toInt() - 1023; var m = Double.fromBits((bits and 0xfffffffffffffL) or 0x3ff0000000000000L)
    if (m > 1.4142135623730951) { m *= 0.5; k++ }
    val s = (m - 1.0) / (m + 1.0); val q = s * s; var t = 0.0; var n = 19; while (n >= 1) { t = 1.0 / n + q * t; n -= 2 }
    return 2.0 * s * t + k * LN2_LO + k * LN2_HI
}
internal fun ln(a: Float): Float = lnOf(a.toDouble()).toFloat()
internal fun exp(a: Float): Float = expOf(a.toDouble()).toFloat()
internal fun Float.pow(e: Float): Float = if (e == 0f) 1f else if (this <= 0f) 0f else expOf(e.toDouble() * lnOf(toDouble())).toFloat()

/** The same, for tests. */
object OwnMaths { fun sin(a: Float) = com.uruj.starripper.sim.sin(a); fun cos(a: Float) = com.uruj.starripper.sim.cos(a); fun atan2(y: Float, x: Float) = com.uruj.starripper.sim.atan2(y, x); fun exp(a: Float) = com.uruj.starripper.sim.exp(a); fun pow(a: Float, e: Float) = a.pow(e) }
