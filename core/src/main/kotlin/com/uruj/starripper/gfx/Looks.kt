package com.uruj.starripper.gfx

import com.uruj.starripper.meta.Look
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** The colours of a tail. [q] runs from you (0) to its end (1), [along] is the way flown in world units. */
object Looks {
    val out = FloatArray(3)
    private fun set(r: Float, g: Float, b: Float) { out[0] = r; out[1] = g; out[2] = b }
    private fun ramp(q: Float, vararg c: Float) {
        val n = c.size / 3 - 1; val f = (q.coerceIn(0f, 0.999f)) * n; val i = f.toInt(); val t = f - i
        for (k in 0..2) out[k] = c[i * 3 + k] + (c[i * 3 + 3 + k] - c[i * 3 + k]) * t
    }
    private fun hue(h: Float) = set(0.55f + 0.55f * cos(6.2832f * h), 0.55f + 0.55f * cos(6.2832f * (h - 0.333f)), 0.55f + 0.55f * cos(6.2832f * (h - 0.667f)))

    fun color(l: Look, q: Float, along: Float, t: Float, r: Float, g: Float, b: Float): FloatArray {
        val heat = max(0.75f, max(r, max(g, b)))
        when (l) {
            Look.FED -> { set(r, g, b); return out }
            Look.EMBER -> ramp(q, 1.2f, 0.85f, 0.35f, 1.15f, 0.36f, 0.05f, 0.75f, 0.06f, 0.03f, 0.30f, 0.01f, 0.05f)
            Look.AURORA -> { val w = 0.5f + 0.5f * sin(along * 0.16f - t * 2f); ramp((q * 0.8f + w * 0.25f), 0.35f, 1.15f, 0.55f, 0.05f, 0.95f, 0.70f, 0.25f, 0.40f, 1.1f, 0.75f, 0.15f, 1.0f) }
            Look.GOLD -> { val s = max(0f, sin(along * 0.9f + sin(along * 0.23f) * 4f)); val k = 0.55f + 0.9f * s * s * s; set(1.15f * k, 0.72f * k, 0.18f * k) }
            Look.TWOFOLD -> { val s = ((sin(along * 0.42f) * 4f) * 0.5f + 0.5f).coerceIn(0f, 1f); set(0.10f + 1.05f * s, 0.85f - 0.70f * s, 1.05f - 0.25f * s) }
            Look.DAYBREAK -> ramp(q, 1.1f, 0.90f, 0.62f, 1.1f, 0.50f, 0.42f, 0.90f, 0.30f, 0.75f, 0.25f, 0.45f, 1.05f)
            Look.SILK -> { val h = along * 0.045f + t * 0.15f; hue(h); for (k in 0..2) out[k] = 0.62f + 0.38f * out[k] }
            Look.BLUE -> ramp(q, 0.95f, 1.1f, 1.3f, 0.18f, 0.55f, 1.35f, 0.05f, 0.18f, 1.0f, 0.10f, 0.03f, 0.55f)
            Look.PRISM -> { hue(q * 1.15f - t * 0.25f); for (k in 0..2) out[k] *= 1.1f }
            Look.FROST -> { val s = max(0f, sin(along * 1.7f) * sin(along * 0.61f + 1f)); val k = 0.65f + 1.1f * s * s; set(0.70f * k, 1.0f * k, 1.15f * k) }
            Look.WEEK -> { val i = (q * 7f).toInt().coerceAtMost(6); hue(i / 7f + 0.02f) }
            Look.VOID -> { val s = 0.5f + 0.5f * sin(along * 0.5f - t * 3f); set(0.30f + 0.35f * s, 0.02f + 0.05f * s, 0.75f + 0.55f * s) }
            Look.MAGMA -> { val s = max(0f, sin(along * 0.7f + sin(along * 0.31f) * 3f)); val k = s * s; set(0.45f + 0.95f * k, 0.03f + 0.55f * k * k, 0.02f + 0.10f * k * k) }
            Look.VENOM -> { val s = 0.5f + 0.5f * sin(along * 0.33f - t * 4f); set(0.25f + 0.55f * s, 1.15f, 0.08f + 0.10f * s); for (k in 0..2) out[k] *= 1f - 0.45f * q }
            Look.ROSE -> ramp(q, 1.2f, 0.85f, 0.88f, 1.15f, 0.22f, 0.45f, 0.80f, 0.05f, 0.35f, 0.30f, 0.02f, 0.30f)
            Look.SIGNAL -> { val s = if (sin(along * 0.55f - t * 9f) > 0.25f) 1.25f else 0.22f; set(0.15f * s, 1.0f * s, 0.85f * s) }
            Look.DUEL -> { val s = (0.5f + 0.5f * sin(along * 0.22f)).let { it * it * (3f - 2f * it) }; set(1.15f * s + 0.12f * (1f - s), 0.34f * s + 0.62f * (1f - s), 0.05f * s + 1.25f * (1f - s)) }
            Look.GLITTER -> { val s = max(0f, sin(along * 3.1f) * sin(along * 1.13f + t)); val k = 0.40f + 1.6f * s * s; hue(along * 0.02f); for (i in 0..2) out[i] = (0.75f + 0.25f * out[i]) * k }
            Look.NOVA -> { val w = max(0f, 1f - kotlin.math.abs(((q * 2.2f - t * 0.9f) % 1f + 1f) % 1f - 0.5f) * 3.2f); set(0.95f + 0.45f * w, 0.30f + 0.95f * w, 0.08f + 1.1f * w) }
            Look.MOTES -> { val s = max(0f, sin(along * 2.3f + t * 2f) * sin(along * 0.77f)); val k = 0.55f + 1.3f * s * s; set((0.95f - 0.55f * q) * k, 0.80f * k, (0.55f + 0.75f * q) * k) }
            Look.CHART -> { val f = ((along * 0.28f) % 1f + 1f) % 1f; val star = max(0f, 1f - kotlin.math.abs(f - 0.5f) * 9f); set(0.16f + 1.25f * star, 0.26f + 1.0f * star, 0.62f + 0.75f * star) }
            Look.MILKY -> { val s = 0.5f + 0.5f * sin(along * 0.19f + 2f * sin(along * 0.07f)); val d = max(0f, sin(along * 3.7f) * sin(along * 1.31f)); set(0.75f - 0.30f * s + d * 0.7f, 0.58f - 0.05f * s + d * 0.7f, 0.70f + 0.45f * s + d * 0.6f) }
            Look.NORTH -> { val s = 0.5f + 0.5f * sin(along * 0.12f + t); set(0.85f + 0.3f * s, 1.0f, 1.15f - 0.35f * s); for (k in 0..2) out[k] *= 1f - 0.25f * q }
        }
        for (k in 0..2) out[k] *= heat
        return out
    }
}
