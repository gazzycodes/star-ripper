package com.uruj.starripper.gfx

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.Disposable
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/** All loose matter. Plain arrays and one instanced draw call, so thousands cost little. */
class Particles : Disposable {
    companion object {
        const val MAX = 4200
        // how a particle looks
        const val SPARK = 0f; const val CLOUD = 1f; const val RING = 2f; const val FLASH = 3f; const val AIM = 4f; const val HOOP = 5f; const val BOMB = 6f
        // how it moves
        const val DRIFT = 0; const val FALL = 1; const val STILL = 2
        private const val F = 11
        private const val SIDES = 40
    }

    private val x = FloatArray(MAX); private val y = FloatArray(MAX)
    private val vx = FloatArray(MAX); private val vy = FloatArray(MAX)
    private val life = FloatArray(MAX); private val span = FloatArray(MAX)
    private val size = FloatArray(MAX); private val grow = FloatArray(MAX)
    private val stretch = FloatArray(MAX); private val drag = FloatArray(MAX)
    private val look = FloatArray(MAX); private val seed = FloatArray(MAX); private val glow = FloatArray(MAX)
    private val r = FloatArray(MAX); private val g = FloatArray(MAX); private val b = FloatArray(MAX)
    private val move = IntArray(MAX)
    var count = 0; private set
    private val data = FloatArray((MAX + 64) * F)
    private var n = 0
    private val over = FloatArray(260 * F); private var m = 0
    private val solid = FloatArray(80 * F); private var q = 0

    private val mesh = Mesh(true, 4, 0, Gl.attr(2, "a_corner")).apply {
        setVertices(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        enableInstancedRendering(false, MAX + 64, Gl.attr(4, "i_a"), Gl.attr(4, "i_b"), Gl.attr(3, "i_c"))
    }
    /** Only the rim of a circle. A wide thin ring is almost all hole, and a square around it would paint that hole for nothing. */
    private val band = Mesh(true, 2 * (SIDES + 1), 0, Gl.attr(2, "a_corner")).apply {
        setVertices(FloatArray(4 * (SIDES + 1)) { i -> val a = (i / 4) * 6.2831855f / SIDES; val far = if (i % 4 < 2) 1.004f / kotlin.math.cos(3.1415927f / SIDES) else 0.25f; far * (if (i % 2 == 0) kotlin.math.cos(a) else kotlin.math.sin(a)) })
        enableInstancedRendering(false, 260, Gl.attr(4, "i_a"), Gl.attr(4, "i_b"), Gl.attr(3, "i_c"))
    }
    private val shader = Gl.shader("particle", "particle")

    fun clear() { count = 0 }

    fun add(px: Float, py: Float, pvx: Float, pvy: Float, secs: Float, sz: Float, cr: Float, cg: Float, cb: Float, gl: Float,
            lk: Float = SPARK, mv: Int = DRIFT, st: Float = 0.035f, dr: Float = 1.2f, gr: Float = 0f, sd: Float = 0f) {
        val i = if (count < MAX) count++ else ((px * 1000).toInt() and 0x7fffffff) % MAX
        x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy; life[i] = secs; span[i] = secs; size[i] = sz; grow[i] = gr
        stretch[i] = st; drag[i] = dr; look[i] = lk; seed[i] = sd; glow[i] = gl; r[i] = cr; g[i] = cg; b[i] = cb; move[i] = mv
    }

    /** [ex],[ey] is you; falling matter curves in and is gone when it reaches [er]. */
    fun update(dt: Float, ex: Float, ey: Float, evx: Float, evy: Float, er: Float, pull: Float) {
        var i = 0
        while (i < count) {
            life[i] -= dt
            var gone = life[i] <= 0f
            if (!gone) {
                when (move[i]) {
                    FALL -> {
                        val dx = ex - x[i]; val dy = ey - y[i]
                        val d = hypot(dx, dy) + 0.001f
                        if (d < er * 0.75f) gone = true
                        val a = 340f / (d + 1.1f)
                        vx[i] += dx / d * a * dt; vy[i] += dy / d * a * dt
                        // it's dragged along with you, so the stream wraps around instead of lagging behind
                        val k = 1f - exp(-dt * (2.2f + 5f / (d + 0.6f)))
                        vx[i] += (evx - vx[i]) * k; vy[i] += (evy - vy[i]) * k
                    }
                    DRIFT -> {
                        val k = exp(-drag[i] * dt)
                        vx[i] *= k; vy[i] *= k
                        if (pull > 0f) {
                            val dx = ex - x[i]; val dy = ey - y[i]
                            val d2 = dx * dx + dy * dy
                            if (d2 < 420f) {
                                val d = sqrt(d2) + 0.001f
                                if (d < er * 0.8f && look[i] == SPARK) gone = true
                                val a = pull * 190f / (d2 + 6f)
                                vx[i] += (dx / d - dy / d * 0.55f) * a * dt; vy[i] += (dy / d + dx / d * 0.55f) * a * dt
                            }
                        }
                    }
                }
                x[i] += vx[i] * dt; y[i] += vy[i] * dt
                size[i] += grow[i] * dt
            }
            if (gone) {
                val j = --count
                x[i] = x[j]; y[i] = y[j]; vx[i] = vx[j]; vy[i] = vy[j]; life[i] = life[j]; span[i] = span[j]; size[i] = size[j]; grow[i] = grow[j]
                stretch[i] = stretch[j]; drag[i] = drag[j]; look[i] = look[j]; seed[i] = seed[j]; glow[i] = glow[j]; r[i] = r[j]; g[i] = g[j]; b[i] = b[j]; move[i] = move[j]
            } else i++
        }
    }

    fun shift() { n = 0 }

    /** A one-frame shape: aim rings, preview dots. */
    fun once(px: Float, py: Float, sz: Float, cr: Float, cg: Float, cb: Float, gl: Float, lk: Float, sd: Float = 0f) {
        if (n / F >= MAX + 63) return
        put(px, py, sz, 0f, sz, lk, sd, gl, cr, cg, cb)
    }

    /** Like [once], but drawn last, on top of the bent light, so it always stays sharp. A HOOP's [sz] is its radius and [thick] is in world units. */
    fun hoop(px: Float, py: Float, radius: Float, thick: Float, cr: Float, cg: Float, cb: Float, gl: Float, dashed: Boolean = false) {
        if (m + F > over.size || gl < 0.004f) return
        val s = radius / (if (dashed) 0.94f else 0.90f)
        over[m] = px; over[m + 1] = py; over[m + 2] = s; over[m + 3] = 0f; over[m + 4] = s; over[m + 5] = if (dashed) AIM else HOOP
        over[m + 6] = thick / s; over[m + 7] = gl; over[m + 8] = cr; over[m + 9] = cg; over[m + 10] = cb
        m += F
    }
    /** The reach of a star that will blow up, and how much of it the heat has filled, 0 to 1. */
    fun bomb(px: Float, py: Float, radius: Float, fill: Float, cr: Float, cg: Float, cb: Float, gl: Float) = full(px, py, radius, BOMB, fill, gl, cr, cg, cb)
    fun dot(px: Float, py: Float, sz: Float, cr: Float, cg: Float, cb: Float, gl: Float) = full(px, py, sz, SPARK, 0f, gl, cr, cg, cb)
    private fun full(px: Float, py: Float, sz: Float, lk: Float, sd: Float, gl: Float, cr: Float, cg: Float, cb: Float) {
        if (q + F > solid.size) return
        solid[q] = px; solid[q + 1] = py; solid[q + 2] = sz; solid[q + 3] = 0f; solid[q + 4] = sz; solid[q + 5] = lk
        solid[q + 6] = sd; solid[q + 7] = gl; solid[q + 8] = cr; solid[q + 9] = cg; solid[q + 10] = cb
        q += F
    }

    fun drawOver(noise: com.badlogic.gdx.graphics.Texture, time: Float, cx: Float, cy: Float, hw: Float, hh: Float) {
        if (q > 0) send(solid, q, noise, time, cx, cy, hw, hh)
        if (m > 0) send(over, m, noise, time, cx, cy, hw, hh, hollow = true)
    }
    /** The same rings once more on the finished picture, where no glow can wash them out. */
    fun drawFinal(noise: com.badlogic.gdx.graphics.Texture, time: Float, cx: Float, cy: Float, hw: Float, hh: Float) {
        if (q > 0) send(solid, q, noise, time, cx, cy, hw, hh, 1f)
        if (m > 0) send(over, m, noise, time, cx, cy, hw, hh, 1f, hollow = true)
        m = 0; q = 0
    }

    private fun put(a: Float, b: Float, ax: Float, ay: Float, w: Float, lk: Float, sd: Float, gl: Float, cr: Float, cg: Float, cb: Float) {
        val d = data
        d[n] = a; d[n + 1] = b; d[n + 2] = ax; d[n + 3] = ay; d[n + 4] = w; d[n + 5] = lk; d[n + 6] = sd; d[n + 7] = gl; d[n + 8] = cr; d[n + 9] = cg; d[n + 10] = cb
        n += F
    }

    fun draw(noise: com.badlogic.gdx.graphics.Texture, time: Float, cx: Float, cy: Float, hw: Float, hh: Float) {
        for (i in 0 until count) {
            val m = size[i] + 1f + hypot(vx[i], vy[i]) * stretch[i]
            if (x[i] < cx - hw - m || x[i] > cx + hw + m || y[i] < cy - hh - m || y[i] > cy + hh + m) continue
            val t = life[i] / span[i]
            val fade = when (look[i]) {
                CLOUD -> (t * t) * minOf(1f, (1f - t) * 8f)
                RING -> t * t
                FLASH -> t * t * t
                else -> minOf(1f, t * 1.8f) * minOf(1f, (1f - t) * 14f + 0.25f)
            }
            val sp = hypot(vx[i], vy[i])
            var ax = size[i]; var ay = 0f
            if (look[i] == SPARK && sp > 0.5f) { val l = max(size[i], size[i] + sp * stretch[i]); ax = vx[i] / sp * l; ay = vy[i] / sp * l }
            put(x[i], y[i], ax, ay, size[i], look[i], seed[i], glow[i] * fade, r[i], g[i], b[i])
        }
        if (n == 0) return
        send(data, n, noise, time, cx, cy, hw, hh)
        n = 0
    }

    private fun send(d: FloatArray, len: Int, noise: com.badlogic.gdx.graphics.Texture, time: Float, cx: Float, cy: Float, hw: Float, hh: Float, final: Float = 0f, hollow: Boolean = false) {
        val mesh = if (hollow) band else mesh
        mesh.setInstanceData(d, 0, len)
        shader.bind()
        noise.bind(0)
        shader.setUniformi("u_noise", 0); shader.setUniformf("u_time", time)
        shader.setUniformf("u_over", final); shader.setUniformf("u_hollow", if (hollow) 1f else 0f)
        shader.setUniformf("u_cam", cx, cy); shader.setUniformf("u_half", hw, hh)
        mesh.render(shader, GL20.GL_TRIANGLE_STRIP, 0, if (hollow) 2 * (SIDES + 1) else 4)
    }

    override fun dispose() { mesh.dispose(); band.dispose(); shader.dispose() }
}
