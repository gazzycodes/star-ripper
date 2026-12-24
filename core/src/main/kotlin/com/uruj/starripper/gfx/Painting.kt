package com.uruj.starripper.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.utils.Disposable
import com.uruj.starripper.sim.PathPoint
import com.uruj.starripper.sim.Sim
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The run as one long exposure: every swing a strand of silk, every dead star a glint. Draws itself, then rests. */
class Painting(private val r: Renderer) : Disposable {
    companion object { const val W = 1080; const val H = 1350; private const val F = 8; private const val CHUNK = 7000; private const val STRANDS = 13 }

    private val shader = Gl.shader("paint", "paint")
    private val light = Gl.target(W, H)
    private val film = FrameBuffer(Pixmap.Format.RGBA8888, W, H, false)
    private val bloom = Bloom(r.full).apply { resize(W, H, 6) }
    private val neb = Gl.target(W / 5, H / 5)
    private val sNeb = Gl.shader("full", "nebula"); private val sSky = Gl.shader("full", "sky")
    val texture: Texture get() = film.colorBufferTexture
    private val meshes = ArrayList<Mesh>(); private val counts = ArrayList<Int>()
    private var glints: Mesh? = null; private var glintCount = 0
    private var sim: Sim? = null
    var ready = false; private set
    private var shown = -1f

    init { film.colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear) }

    fun build(s: Sim) {
        clear()
        sim = s
        if (s.path.size < 10) return
        // a long run would paint over itself until only white is left, so its swings are laid out along the arm of a galaxy instead
        val arm = if (s.splashes.size > 26) Arm(s.path) else null
        val src: List<PathPoint> = arm?.points ?: s.path
        // turn it so its long side stands up, then fit it with room to breathe
        var mx = 0.0; var my = 0.0
        for (p in src) { mx += p.x; my += p.y }; mx /= src.size; my /= src.size
        var xx = 0.0; var yy = 0.0; var xy = 0.0
        for (p in src) { val a = p.x - mx; val b = p.y - my; xx += a * a; yy += b * b; xy += a * b }
        val turn = if (arm != null) 0f else (Math.PI / 2 - 0.5 * atan2(2 * xy, xx - yy)).toFloat() + 0.10f
        val c = cos(turn); val sn = sin(turn)
        var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
        fun tx(x: Float, y: Float) = ((x - mx) * c - (y - my) * sn).toFloat()
        fun ty(x: Float, y: Float) = ((x - mx) * sn + (y - my) * c).toFloat()
        for (p in src) { val a = tx(p.x, p.y); val b = ty(p.x, p.y); x0 = min(x0, a); x1 = max(x1, a); y0 = min(y0, b); y1 = max(y1, b) }
        val k = min(W * (if (arm != null) 0.90f else 0.80f) / max(8f, x1 - x0), H * (if (arm != null) 0.82f else 0.72f) / max(8f, y1 - y0)).coerceAtMost(34f)
        val ox = W * 0.5f - (x0 + x1) * 0.5f * k; val oy = H * 0.54f - (y0 + y1) * 0.5f * k

        // even spacing keeps the strands smooth and the count sane
        var total = 0f
        for (i in 1 until src.size) total += hypot(src[i].x - src[i - 1].x, src[i].y - src[i - 1].y)
        val gap = max(total / (if (arm != null) 3400f else 2400f), 0.30f)
        val pts = ArrayList<PathPoint>(); pts += src[0]; var run = 0f
        for (i in 1 until src.size) { run += hypot(src[i].x - src[i - 1].x, src[i].y - src[i - 1].y); if (run >= gap) { pts += src[i]; run = 0f } }
        // round off the corners between samples
        val raw = ArrayList(pts); pts.clear()
        fun cr(a: Float, b: Float, c: Float, d: Float, t: Float) = 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t)
        for (i in 0 until raw.size - 1) {
            val a = raw[max(0, i - 1)]; val b = raw[i]; val c = raw[i + 1]; val d = raw[min(raw.size - 1, i + 2)]
            val parts = if (gap * k > 2.5f) 3 else 2
            for (j in 0 until parts) { val t = j / parts.toFloat(); fun m(e: Float, f: Float) = e + (f - e) * t
                pts += PathPoint(cr(a.x, b.x, c.x, d.x, t), cr(a.y, b.y, c.y, d.y, t), m(b.speed, c.speed), m(b.mass, c.mass), m(b.r, c.r), m(b.g, c.g), m(b.b, c.b)) }
        }
        val n = pts.size
        if (n < 4) return
        val strands = if (arm != null) 9 else STRANDS
        gain = if (arm != null) min(1.15f, sqrt(30000f / max(1f, total * k)) * 1.15f) else 1f
        val step = total / n
        val px = FloatArray(n) { tx(pts[it].x, pts[it].y) * k + ox }; val py = FloatArray(n) { ty(pts[it].x, pts[it].y) * k + oy }
        val seed = (s.seed % 1000) * 0.731f
        fun wave(u: Float, a: Float) = sin(u * 0.051f + a) * 0.6f + sin(u * 0.117f + a * 2.3f + 1f) * 0.4f
        val buf = FloatArray(CHUNK * 2 * F); var m = 0
        fun flush() {
            if (m >= 4 * F) { val me = Mesh(true, m / F, 0, Gl.attr(2, "a_pos"), Gl.attr(2, "a_uv"), Gl.attr(4, "a_color")); me.setVertices(buf, 0, m); meshes += me; counts += m / F }
            m = 0
        }
        val thick = (0.55f + 0.030f * k).coerceIn(0.9f, 2.2f)
        for (st in 0 until strands) {
            val q = st / (strands - 1f) * 2f - 1f
            val last = st == strands / 2
            for (i in 0 until n) {
                if (m + 2 * F > buf.size) { flush(); if (i > 0) for (b in i - 1 until i) m = put(buf, m, px, py, n, b, q, k, seed, pts, thick, last, step, ::wave) }
                m = put(buf, m, px, py, n, i, q, k, seed, pts, thick, last, step, ::wave)
            }
            flush()
        }

        val g = s.splashes
        glintCount = min(g.size, 600)
        if (glintCount > 0) {
            val v = FloatArray(glintCount * 6 * F); var o = 0
            for (i in 0 until glintCount) {
                val sp = g[i]; val wx = arm?.x(sp.at, sp.x, sp.y) ?: sp.x; val wy = arm?.y(sp.at, sp.x, sp.y) ?: sp.y; val x = tx(wx, wy) * k + ox; val y = ty(wx, wy) * k + oy; val rad = (sp.r * k * 2.4f).coerceIn(16f, 150f)
                for (e in intArrayOf(0, 1, 2, 2, 3, 0)) {
                    val sx = if (e == 0 || e == 3) -1f else 1f; val sy = if (e < 2) -1f else 1f
                    v[o] = x + sx * rad; v[o + 1] = y + sy * rad; v[o + 2] = sx; v[o + 3] = sy; v[o + 4] = sp.color.r; v[o + 5] = sp.color.g; v[o + 6] = sp.color.b; v[o + 7] = 1f; o += F
                }
            }
            glints = Mesh(true, glintCount * 6, 0, Gl.attr(2, "a_pos"), Gl.attr(2, "a_uv"), Gl.attr(4, "a_color")).apply { setVertices(v) }
        }
        ready = true; shown = -1f
    }

    private var gain = 1f

    /** Every swing keeps its true shape; only the road between them is bent into a spiral. */
    private class Arm(path: List<PathPoint>) {
        private val n = path.size
        private val mx = FloatArray(n); private val my = FloatArray(n); private val gx = FloatArray(n); private val gy = FloatArray(n); private val ca = FloatArray(n); private val sa = FloatArray(n)
        private val limit: Float
        val points: List<PathPoint>
        init {
            // where you were on average over a few seconds. What is left after taking that away is the swing itself
            val half = 110; val sx = DoubleArray(n + 1); val sy = DoubleArray(n + 1)
            for (i in 0 until n) { sx[i + 1] = sx[i] + path[i].x; sy[i + 1] = sy[i] + path[i].y }
            for (pass in 0 until 1) for (i in 0 until n) { val a = max(0, i - half); val b = min(n, i + half + 1); mx[i] = ((sx[b] - sx[a]) / (b - a)).toFloat(); my[i] = ((sy[b] - sy[a]) / (b - a)).toFloat() }
            val sizes = FloatArray(n) { hypot(path[it].x - mx[it], path[it].y - my[it]) }.also { it.sort() }
            val wide = max(4f, sizes[(n * 0.75f).toInt()]); limit = wide * 1.35f
            val secs = n / 40f; val pace = min(wide * 0.42f, 1500f / secs)
            val b = wide * 2.3f / 6.2831855f; val first = 1.1f
            for (i in 0 until n) {
                val along = pace * i / 40f; val th = sqrt(first * first + 2f * along / b); val r = b * th
                gx[i] = cos(th) * r; gy[i] = sin(th) * r * 1.16f; ca[i] = cos(th); sa[i] = sin(th)
            }
            points = List(n) { i -> val p = path[i]; PathPoint(x(i, p.x, p.y), y(i, p.x, p.y), p.speed, p.mass, p.r, p.g, p.b) }
        }
        private fun soft(d: Float) = if (d < 1e-3f) 1f else limit * kotlin.math.tanh(d / limit) / d
        fun x(at: Int, x: Float, y: Float): Float { val i = at.coerceIn(0, n - 1); val dx = x - mx[i]; val dy = y - my[i]; val k = soft(hypot(dx, dy)); return gx[i] + (dx * ca[i] - dy * sa[i]) * k }
        fun y(at: Int, x: Float, y: Float): Float { val i = at.coerceIn(0, n - 1); val dx = x - mx[i]; val dy = y - my[i]; val k = soft(hypot(dx, dy)); return gy[i] + (dx * sa[i] + dy * ca[i]) * k }
    }

    private fun put(b: FloatArray, at: Int, px: FloatArray, py: FloatArray, n: Int, i: Int, q: Float, k: Float, seed: Float, pts: List<PathPoint>, thick: Float, core: Boolean, gap: Float, wave: (Float, Float) -> Float): Int {
        val a = max(0, i - 1); val c = min(n - 1, i + 1)
        var dx = px[c] - px[a]; var dy = py[c] - py[a]; val l = hypot(dx, dy) + 1e-4f; dx /= l; dy /= l
        val p = pts[i]
        val u = i * gap
        // the band turns over itself where the wave crosses zero, like ribbon
        val spread = (0.55f + 0.018f * min(p.mass, 160f)) * k * (0.35f + 0.65f * min(1f, p.speed / 30f)) * 1.25f
        val off = q * spread * wave(u, seed) + spread * 0.25f * wave(u * 0.6f, seed + 5f)
        val x = px[i] - dy * off; val y = py[i] + dx * off
        val h = thick * (if (core) 1.5f else 1f) * 1.7f
        val t = i / (n - 1f)
        val ends = min(1f, t * 30f)
        val al = (if (core) 0.62f else 0.17f) * (0.45f + 0.55f * min(1f, p.speed / 26f)) * ends * gain
        val w = if (core) 0.22f else 0.02f
        val hue = q * 0.16f
        var m = at
        for (s in 0..1) {
            val d = if (s == 0) h else -h
            b[m] = x - dy * d; b[m + 1] = y + dx * d; b[m + 2] = t; b[m + 3] = if (s == 0) 1f else -1f
            b[m + 4] = (p.r * (1f + hue) + w) * 1.5f; b[m + 5] = (p.g + w) * 1.5f; b[m + 6] = (p.b * (1f - hue) + w) * 1.5f; b[m + 7] = al
            m += F
        }
        return m
    }

    /** [draw] 0 to 1 is how much of the run has been drawn. Does nothing once the picture is finished. */
    fun frame(draw: Float) {
        val s = sim ?: return
        if (!ready || shown >= 1f) return
        shown = draw
        Gl.opaque()
        neb.begin(); sNeb.bind(); r.noise.bind(0)
        sNeb.setUniformi("u_noise", 0); sNeb.setUniformf("u_cam", (s.seed % 97) * 31f, (s.seed % 53) * 17f); sNeb.setUniformf("u_view", 46f, 57f); sNeb.setUniformf("u_time", 0f)
        val g = s.galaxy
        sNeb.setUniformf("u_deep", g.deep.r, g.deep.g, g.deep.b); sNeb.setUniformf("u_gasA", g.gasA.r * 0.4f, g.gasA.g * 0.4f, g.gasA.b * 0.4f)
        sNeb.setUniformf("u_gasB", g.gasB.r * 0.5f, g.gasB.g * 0.5f, g.gasB.b * 0.5f); sNeb.setUniformf("u_hot", g.hot.r * 0.2f, g.hot.g * 0.2f, g.hot.b * 0.2f); sNeb.setUniformf("u_pulse", 0f); sNeb.setUniformf("u_shape", g.shape)
        r.full.draw(sNeb); neb.end()
        light.begin()
        sSky.bind(); r.white.bind(1); neb.colorBufferTexture.bind(0)
        sSky.setUniformi("u_neb", 0); sSky.setUniformi("u_white", 1); sSky.setUniformf("u_cam", 3f, 8f); sSky.setUniformf("u_view", 40f, 50f); sSky.setUniformf("u_time", 0f)
        sSky.setUniformf("u_dim", 0.55f); sSky.setUniformf("u_px", 0.030f, 0.030f)
        r.full.draw(sSky)
        Gl.additive()
        shader.bind(); shader.setUniformf("u_map", 2f / W, 2f / H, -1f, -1f)
        shader.setUniformf("u_kind", 0f); shader.setUniformf("u_draw", draw)
        for (i in meshes.indices) meshes[i].render(shader, GL20.GL_TRIANGLE_STRIP, 0, counts[i])
        glints?.let { shader.setUniformf("u_kind", 1f); it.render(shader, GL20.GL_TRIANGLES, 0, (glintCount * draw).toInt() * 6) }
        light.end()
        bloom.run(light.colorBufferTexture)
        film.begin()
        r.develop(light.colorBufferTexture, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0.10f, bloom = bloom)
        film.end()
    }

    /** Adds the caption and reads the picture back for sharing. */
    fun export(caption: () -> Unit): Pixmap {
        frame(1f)
        film.begin()
        caption()
        val p = Pixmap.createFromFrameBuffer(0, 0, W, H)
        film.end()
        return p
    }

    private fun clear() { meshes.forEach { it.dispose() }; meshes.clear(); counts.clear(); glints?.dispose(); glints = null; glintCount = 0; ready = false; sim = null }
    override fun dispose() { clear(); shader.dispose(); light.dispose(); film.dispose(); bloom.dispose(); neb.dispose(); sNeb.dispose(); sSky.dispose() }
}
