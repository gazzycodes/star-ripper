package com.uruj.starripper.gfx

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.GL30
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.glutils.FloatTextureData
import com.badlogic.gdx.utils.Disposable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Where light goes near a black hole. A ray stays in one plane, so its way depends only on how far beside the hole it was aimed:
 * each way is worked out once here, and a pixel looks up where its ray crosses the disk and where it ends instead of following it step by step.
 *
 * [ways]: across, how far beside the hole; up, the direction seen from the hole. Holds 1 / distance and the ray's heading there.
 * [ends]: where the ray is when it has left, its slope there, and whether it fell in.
 */
class Rays : Disposable {
    companion object {
        const val W = 512; const val H = 512; const val LOW = -5.5f; const val HIGH = 1.6f; const val FAR = 10f; const val POWER = 2.5f
        const val EDGE = 2.598f
        /** How far beside the hole column [i] aims. Most columns lie where a hair decides whether light falls in. */
        fun beside(i: Int): Float { val q = (i + 0.5f) / W * 2f - 1f; val far = kotlin.math.abs(q).pow(POWER); return if (q < 0f) EDGE - far * EDGE else EDGE + far * (FAR - EDGE) }
    }
    val ways: Texture; val ends: Texture

    init {
        val a = FloatArray(W * H * 4); val b = FloatArray(W * 4)
        for (i in 0 until W) {
            val aim = max(beside(i), 0.0005f)
            var x = aim; var z = 11f; var vx = 0f; var vz = -1f; val turn = x * vz - z * vx; val h2 = turn * turn; var fell = false
            var at = atan2(z, x); var row = H - 1
            fun angle(k: Int) = LOW + (k + 0.5f) / H * (HIGH - LOW)
            fun put(k: Int, u: Float, hx: Float, hz: Float) { val o = (k * W + i) * 4; a[o] = u; a[o + 1] = hx; a[o + 2] = hz; a[o + 3] = 1f }
            while (row >= 0 && angle(row) > at) { put(row, 1f / sqrt(x * x + z * z), 0f, -1f); row-- }
            for (n in 0 until 44) {
                val r = sqrt(x * x + z * z)
                if (r < 1f) { fell = true; break }
                if (z < -9f || r > 15f) break
                val st = (r * 0.17f).coerceIn(0.09f, 1.4f); val pull = -1.5f * h2 / (r * r * r * r * r)
                vx += x * pull * st; vz += z * pull * st
                val nx = x + vx * st; val nz = z + vz * st; var to = atan2(nz, nx); while (to > at + 0.01f) to -= 2f * PI.toFloat()
                val sp = sqrt(vx * vx + vz * vz)
                while (row >= 0 && angle(row) > to) {          // where the straight piece from here to there lies in that direction
                    val c = kotlin.math.cos(angle(row)); val s = kotlin.math.sin(angle(row)); val d0 = x * s - z * c; val d1 = nx * s - nz * c; val q = d0 / (d0 - d1)
                    val hx = x + (nx - x) * q; val hz = z + (nz - z) * q; put(row, 1f / sqrt(hx * hx + hz * hz), vx / sp, vz / sp); row--
                }
                x = nx; z = nz; at = to
            }
            val sp = sqrt(vx * vx + vz * vz); while (row >= 0) { put(row, if (fell) 1f else 0.05f, vx / sp, vz / sp); row-- }
            b[i * 4] = x; b[i * 4 + 1] = z; b[i * 4 + 2] = vx / max(-vz, 0.12f); b[i * 4 + 3] = if (fell) 1f else 0f
        }
        ways = table(W, H, a); ends = table(W, 1, b)
    }

    private fun table(w: Int, h: Int, v: FloatArray): Texture {
        val d = FloatTextureData(w, h, GL30.GL_RGBA16F, GL20.GL_RGBA, GL20.GL_FLOAT, false); d.prepare(); d.buffer.put(v); d.buffer.flip()
        return Texture(d).apply { setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge) }
    }
    override fun dispose() { ways.dispose(); ends.dispose() }
}
