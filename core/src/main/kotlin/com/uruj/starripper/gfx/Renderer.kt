package com.uruj.starripper.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.Disposable
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Sim
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws one frame in light, not in screen colours, then develops it like film:
 * clouds, sky, tail, stars, matter, bent light, glow, grade.
 */
class Renderer : Disposable {
    val full = FullScreen()
    val noise = Noise.fields()
    val white = Noise.white()
    val particles = Particles()
    private val ribbons = Ribbons()
    val bloom = Bloom(full)
    private val sNeb = Gl.shader("full", "nebula")
    private val sSky = Gl.shader("full", "sky")
    private val sSun = Gl.shader("sun", "sun")
    private val sHead = Gl.shader("sun", "head")
    private val sLens = Gl.shader("full", "lens")
    val sFinal = Gl.shader("full", "final")

    private val maxSuns = 90
    private val sunV = FloatArray(maxSuns * 4 * 13)
    private val suns = quads(maxSuns); private val heads = quads(1)

    private var neb: FrameBuffer? = null
    private var scene: FrameBuffer? = null
    private var bent: FrameBuffer? = null
    var outW = 0; private set
    var outH = 0; private set
    /** Sharpness of the light picture against the screen. The only thing the frame-rate guard may touch. */
    var scale = 0.8f; private set

    private fun quads(n: Int) = Mesh(false, n * 4, n * 6, Gl.attr(2, "a_pos"), Gl.attr(2, "a_uv"), Gl.attr(3, "a_color"), Gl.attr(4, "a_misc"), Gl.attr(2, "a_tear")).apply {
        val ix = ShortArray(n * 6)
        for (i in 0 until n) { val v = i * 4; intArrayOf(v, v + 1, v + 2, v + 2, v + 3, v).forEachIndexed { k, j -> ix[i * 6 + k] = j.toShort() } }
        setIndices(ix)
    }

    private val stride = 13

    fun resize(w: Int, h: Int, s: Float = scale) {
        outW = w; outH = h; scale = s
        neb?.dispose(); scene?.dispose(); bent?.dispose()
        val sw = (w * s).toInt(); val sh = (h * s).toInt()
        scene = Gl.target(sw, sh); bent = Gl.target(sw, sh)
        neb = Gl.target(w / 5, h / 5)
        bloom.resize(sw, sh, if (min(sw, sh) > 500) 6 else 5)
    }

    fun draw(s: Sim, fx: Fx, alpha: Float, aim: Boolean, grey: Float = 0f, fade: Float = 1f) {
        val scene = scene!!; val bent = bent!!; val neb = neb!!
        val hw = fx.half(); val hh = hw * outH / outW
        val cx = fx.camX + fx.shakeX; val cy = fx.camY + fx.shakeY
        val vw = hw * 2f; val vh = hh * 2f
        val gx = s.galaxy
        val ex = s.px + (s.x - s.px) * alpha; val ey = s.py + (s.y - s.py) * alpha
        val t = fx.time

        // clouds
        Gl.opaque()
        neb.begin()
        sNeb.bind(); noise.bind(0)
        sNeb.setUniformi("u_noise", 0); sNeb.setUniformf("u_cam", cx, cy); sNeb.setUniformf("u_view", vw, vh); sNeb.setUniformf("u_time", t)
        rgb(sNeb, "u_deep", gx.deep); rgb(sNeb, "u_gasA", gx.gasA); rgb(sNeb, "u_gasB", gx.gasB); rgb(sNeb, "u_hot", gx.hot)
        sNeb.setUniformf("u_pulse", fx.pulse)
        full.draw(sNeb)
        neb.end()

        scene.begin()
        sSky.bind(); white.bind(1); neb.colorBufferTexture.bind(0)
        sSky.setUniformi("u_neb", 0); sSky.setUniformi("u_white", 1)
        sSky.setUniformf("u_cam", cx, cy); sSky.setUniformf("u_view", vw, vh); sSky.setUniformf("u_time", t); sSky.setUniformf("u_dim", fx.sky)
        sSky.setUniformf("u_px", vw / (outW * 0.8f), vh / (outH * 0.8f))
        full.draw(sSky)

        // the painting so far, then the tail
        Gl.additive()
        ribbons.begin()
        pathLine(s, cx, cy, hw, hh)
        tail(s, fx, ex, ey)
        ribbons.draw(noise, t, cx, cy, hw, hh)

        Gl.premultiplied()
        drawSuns(s, cx, cy, hw, hh, t)

        Gl.additive()
        ribbons.begin()
        tornMatter(s, fx, ex, ey)
        ribbons.draw(noise, t, cx, cy, hw, hh)
        if (aim) aim(s, ex, ey)
        particles.draw(noise, t, cx, cy, hw, hh)
        val head = (1f - fx.hole) * fx.presence
        if (head > 0.01f) drawHead(s, fx, ex, ey, cx, cy, hw, hh, head)
        scene.end()

        // bend it
        Gl.opaque()
        bent.begin()
        sLens.bind(); noise.bind(1); scene.colorBufferTexture.bind(0)
        sLens.setUniformi("u_scene", 0); sLens.setUniformi("u_noise", 1)
        sLens.setUniformf("u_view", vw, vh); sLens.setUniformf("u_you", ex - cx, ey - cy)
        val rs = fx.holeRadius(s)
        sLens.setUniformf("u_rs", if (rs > 0.02f) rs else 0f)
        sLens.setUniformf("u_bend", 3.2f + min(5.5f, s.mass / 38f))
        sLens.setUniformf("u_disk", fx.disk)
        sLens.setUniformf("u_color", 0.08f + s.cr, 0.05f + s.cg * 0.9f, 0.03f + s.cb)
        val lean = 0.27f + 0.05f * sin(t * 0.7f); val roll = 0.38f * sin(t * 0.23f) - s.vx * 0.010f
        sLens.setUniformf("u_normal", -sin(roll) * cos(lean), cos(roll) * cos(lean), sin(lean))
        sLens.setUniformf("u_time", t)
        for (i in 0 until 4) { val k = fx.shocks[i]; sLens.setUniformf("u_shock[$i]", k.x - cx, k.y - cy, k.r, k.k) }
        full.draw(sLens)
        bent.end()

        bloom.run(bent.colorBufferTexture)

        Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        develop(bent.colorBufferTexture, t, if (fx.fringe > 0.004f) fx.fringe else 0f, fx.flash, fx.flashColor.r, fx.flashColor.g, fx.flashColor.b, fade, grey, 0.105f, (ex - cx) / vw + 0.5f, (ey - cy) / vh + 0.5f, if (fx.hole > 0.05f) rs * 2.62f / vh else 0f, danger = fx.danger, shade = 1f)
    }

    /** The last step: glow, contrast, colour, grain. Also used by the light painting. */
    fun develop(tex: com.badlogic.gdx.graphics.Texture, t: Float, fringe: Float, flash: Float, fr: Float, fg: Float, fb: Float, fade: Float, grey: Float, amount: Float, hx: Float = 0f, hy: Float = 0f, hr: Float = 0f, bloom: Bloom = this.bloom, danger: Float = 0f, shade: Float = 0f) {
        Gl.opaque()
        sFinal.bind(); white.bind(2); bloom.result.bind(1); tex.bind(0)
        sFinal.setUniformi("u_tex", 0); sFinal.setUniformi("u_bloom", 1); sFinal.setUniformi("u_white", 2)
        sFinal.setUniformf("u_bloomAmt", amount); sFinal.setUniformf("u_time", t % 64f); sFinal.setUniformf("u_fringe", fringe)
        sFinal.setUniformf("u_flash", flash); sFinal.setUniformf("u_flashColor", fr, fg, fb)
        sFinal.setUniformf("u_dark", hx, hy, hr, outW.toFloat() / outH); sFinal.setUniformf("u_danger", danger); sFinal.setUniformf("u_shade", shade); sFinal.setUniformf("u_fade", fade); sFinal.setUniformf("u_grey", grey)
        full.draw(sFinal)
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)
    }

    private fun rgb(p: ShaderProgram, n: String, c: com.uruj.starripper.sim.Rgb) = p.setUniformf(n, c.r, c.g, c.b)

    private fun pathLine(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float) {
        val p = s.path; val n = p.size
        if (n < 8) return
        // only the stretch that can still be on screen
        var from = max(1, n - 900)
        ribbons.start(3f)
        var broken = true
        var i = from
        val lim = (hw + hh) * 1.3f
        while (i < n - 1) {
            val a = p[i - 1]; val b = p[i]; val c = p[i + 1]
            val near = kotlin.math.abs(b.x - cx) < lim && kotlin.math.abs(b.y - cy) < lim
            if (!near) { if (!broken) { ribbons.end(); ribbons.start(3f); broken = true }; i++; continue }
            var tx = c.x - a.x; var ty = c.y - a.y; val l = hypot(tx, ty) + 1e-4f; tx /= l; ty /= l
            val age = (n - i) / 900f
            val k = 0.30f * (1f - age)
            ribbons.point(b.x, b.y, -ty, tx, 0.10f, 0f, 0f, k, b.r, b.g, b.b)
            broken = false
            i++
        }
        ribbons.end()
    }

    private fun tail(s: Sim, fx: Fx, ex: Float, ey: Float) {
        val n = fx.tailCount
        if (n < 6 || fx.presence < 0.02f) return
        val len = min(n - 1, (120f * (1.15f + 0.9f * min(1f, s.mass / 110f))).toInt())
        ribbons.start(0f, 1.1f)
        var k = 0
        val step = 2
        while (k < len) {
            val i = (fx.tailHead - 1 - k + Fx.TAIL * 2) % Fx.TAIL
            val a = (fx.tailHead - 1 - max(0, k - step) + Fx.TAIL * 2) % Fx.TAIL
            val b = (fx.tailHead - 1 - min(n - 1, k + step) + Fx.TAIL * 2) % Fx.TAIL
            var tx = fx.tx[a] - fx.tx[b]; var ty = fx.ty[a] - fx.ty[b]
            val l = hypot(tx, ty) + 1e-4f; tx /= l; ty /= l
            val age = k.toFloat() / len
            val wide = fx.tw[i] * (0.55f + 0.95f * sqrt(age)) * (1f - 0.35f * age) * 1.5f
            val x = if (k == 0) ex else fx.tx[i]; val y = if (k == 0) ey else fx.ty[i]
            ribbons.point(x, y, -ty, tx, wide, fx.tl[i], age, fx.tk[i] * fx.presence, fx.tr[i], fx.tg[i], fx.tb[i])
            k += step
        }
        ribbons.end()
    }

    private fun tornMatter(s: Sim, fx: Fx, ex: Float, ey: Float) {
        for (i in s.stars.indices) {
            val t = s.stars[i]
            if (t.tear < 0.03f || t.dead) continue
            val ux = cos(t.tearAngle); val uy = sin(t.tearAngle)
            for (strand in 0 until 2) {
                val x0 = t.x + ux * t.r * (1f + 0.55f * t.tear); val y0 = t.y + uy * t.r * (1f + 0.55f * t.tear)
                val lag = if (strand == 0) 0.045f else 0.085f
                val mx = (x0 + ex) * 0.5f - s.vx * lag; val my = (y0 + ey) * 0.5f - s.vy * lag
                ribbons.start(1f, 2.6f)
                for (j in 0..16) {
                    val q = j / 16f; val p = 1f - q
                    val x = p * p * x0 + 2f * p * q * mx + q * q * ex; val y = p * p * y0 + 2f * p * q * my + q * q * ey
                    var tx = p * (mx - x0) + q * (ex - mx); var ty = p * (my - y0) + q * (ey - my)
                    val l = hypot(tx, ty) + 1e-4f; tx /= l; ty /= l
                    val w = t.r * 0.62f * p * p + s.radius * 0.75f * q + 0.12f
                    val r = t.color.r + (s.cr - t.color.r) * q * 0.4f; val g = t.color.g + (s.cg - t.color.g) * q * 0.4f; val b = t.color.b + (s.cb - t.color.b) * q * 0.4f
                    ribbons.point(x, y, -ty, tx, w, q * 9f + strand * 31f, 0.12f, t.tear * (if (strand == 0) 1.25f else 0.8f), r, g, b)
                }
                ribbons.end()
            }
        }
        val t = s.tether ?: return
        val dx = t.x - ex; val dy = t.y - ey; val d = hypot(dx, dy) + 1e-3f
        val a = s.radius * 0.9f; val b = d - t.r * 0.96f
        if (b <= a) return
        ribbons.start(2f)
        for (j in 0..20) {
            val q = j / 20f; val at = a + (b - a) * q
            val arch = 4f * q * (1f - q)
            ribbons.point(ex + dx / d * at, ey + dy / d * at, -dy / d, dx / d, 0.55f, at * 3f, arch, 0.85f, 0.45f + t.color.r * 0.5f, 0.6f + t.color.g * 0.4f, 0.85f + t.color.b * 0.3f)
        }
        ribbons.end()
    }

    private fun aim(s: Sim, ex: Float, ey: Float) {
        val g = s.target
        if (g != null && s.tether == null) {
            val c = if (g.kind == Kind.CINDER) 0.35f else 1f
            particles.once(g.x, g.y, g.r + 0.85f, 0.75f, 0.9f, 1f, 0.85f * c, Particles.AIM, 0.05f)
        }
        if (s.tether != null) {      // where letting go would send you
            val sp = hypot(s.vx, s.vy) + 1e-3f
            for (i in 1..9) {
                val d = s.radius + 1.1f * i
                particles.once(ex + s.vx / sp * d, ey + s.vy / sp * d, 0.17f - 0.010f * i, 0.8f, 0.92f, 1f, 1.1f * (1f - i / 10f), Particles.SPARK)
            }
        }
    }

    private fun quad(v: FloatArray, at: Int, x: Float, y: Float, r: Float, q: Float, cr: Float, cg: Float, cb: Float, a: Float, b: Float, c: Float, d: Float, tx: Float, ty: Float) {
        var n = at
        for (k in 0 until 4) {
            val sx = if (k == 0 || k == 3) -q else q; val sy = if (k < 2) -q else q
            v[n] = x + sx * r; v[n + 1] = y + sy * r; v[n + 2] = sx; v[n + 3] = sy; v[n + 4] = cr; v[n + 5] = cg; v[n + 6] = cb
            v[n + 7] = a; v[n + 8] = b; v[n + 9] = c; v[n + 10] = d; v[n + 11] = tx; v[n + 12] = ty
            n += stride
        }
    }

    private fun drawSuns(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float) {
        var n = 0
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (o.dead || n >= maxSuns) continue
            val m = o.r * 2.6f
            if (o.x < cx - hw - m || o.x > cx + hw + m || o.y < cy - hh - m || o.y > cy + hh + m) continue
            val kind = when (o.kind) { Kind.SUN -> 0f; Kind.CINDER -> 1f; Kind.GIANT -> 2f }
            val young = (1f - o.age / 0.9f).coerceIn(0f, 1f)
            val k = 1f + young * 2.5f
            quad(sunV, n * 4 * stride, o.x, o.y, o.r, 2.6f, o.color.r * k, o.color.g * k, o.color.b * k, o.seed, 1f - o.h, o.tear, kind, cos(o.tearAngle), sin(o.tearAngle))
            n++
        }
        if (n == 0) return
        suns.setVertices(sunV, 0, n * 4 * stride)
        sSun.bind(); noise.bind(0)
        sSun.setUniformi("u_noise", 0); sSun.setUniformf("u_time", t); sSun.setUniformf("u_cam", cx, cy); sSun.setUniformf("u_half", hw, hh)
        suns.render(sSun, GL20.GL_TRIANGLES, 0, n * 6)
    }

    private val headV = FloatArray(4 * 13)
    private fun drawHead(s: Sim, fx: Fx, ex: Float, ey: Float, cx: Float, cy: Float, hw: Float, hh: Float, k: Float) {
        val sp = hypot(s.vx, s.vy) + 1e-3f
        val blink = if (s.safe > 0f) 0.65f + 0.35f * sin(fx.time * 40f) else 1f
        quad(headV, 0, ex, ey, s.radius * 0.95f, 6f, s.cr, s.cg, s.cb, fx.dense, k * blink, min(1f, sp / 32f), 0f, s.vx / sp, s.vy / sp)
        heads.setVertices(headV)
        sHead.bind(); noise.bind(0)
        sHead.setUniformi("u_noise", 0); sHead.setUniformf("u_time", fx.time); sHead.setUniformf("u_cam", cx, cy); sHead.setUniformf("u_half", hw, hh)
        heads.render(sHead, GL20.GL_TRIANGLES)
    }

    override fun dispose() {
        neb?.dispose(); scene?.dispose(); bent?.dispose()
        listOf(full, noise, white, particles, ribbons, bloom, sNeb, sSky, sSun, sHead, sLens, sFinal, suns, heads).forEach { (it as Disposable).dispose() }
    }
}
