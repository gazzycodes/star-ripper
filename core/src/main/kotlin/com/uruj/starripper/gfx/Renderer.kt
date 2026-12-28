package com.uruj.starripper.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.Disposable
import com.uruj.starripper.sim.Heat
import com.uruj.starripper.sim.Hunter
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Pack
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Trail
import com.uruj.starripper.sim.Tuning
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.floor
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
    private val sFar = Gl.shader("star", "star")
    private val farV = FloatArray(MOST_FAR * 3)
    private val far = Mesh(true, 4, 0, Gl.attr(2, "a_corner")).apply { setVertices(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); enableInstancedRendering(false, MOST_FAR, Gl.attr(3, "i_cell")) }
    private companion object { const val MOST_FAR = 6000; val PAR = floatArrayOf(0.16f, 0.26f, 0.42f); val CELL = floatArrayOf(1.55f, 2.9f, 6.1f); val SEED = floatArrayOf(3.1f, 11.7f, 29.3f) }
    /** Every far star on the screen. Returns -1 when there are too many for that, which no zoom of the game reaches. */
    private fun cells(cx: Float, cy: Float, vw: Float, vh: Float): Int {
        var n = 0
        for (l in 0..2) {
            val x0 = floor((cx * PAR[l] - vw / 2) / CELL[l] + SEED[l]).toInt(); val x1 = floor((cx * PAR[l] + vw / 2) / CELL[l] + SEED[l]).toInt()
            val y0 = floor((cy * PAR[l] - vh / 2) / CELL[l] + SEED[l]).toInt(); val y1 = floor((cy * PAR[l] + vh / 2) / CELL[l] + SEED[l]).toInt()
            if (n / 3 + (x1 - x0 + 1) * (y1 - y0 + 1) > MOST_FAR) return -1
            for (y in y0..y1) for (x in x0..x1) { farV[n] = x.toFloat(); farV[n + 1] = y.toFloat(); farV[n + 2] = l.toFloat(); n += 3 }
        }
        return n
    }
    private val sSun = Gl.shader("sun", "sun")
    private val sHead = Gl.shader("sun", "head")
    private val sHunt = Gl.shader("sun", "hunter")
    private val sSnake = Gl.shader("sun", "serpent")
    private val sLens = Gl.shader("full", "lens"); private val rays = Rays()
    val sFinal = Gl.shader("full", "final")
    private val sGalaxy = Gl.shader("full", "galaxy")

    /** One galaxy for the map, straight onto the screen. Position and size in screen pixels. */
    fun galaxy(x: Float, y: Float, d: Float, g: com.uruj.starripper.sim.Galaxy, lit: Float, seed: Float, t: Float) {
        Gl.premultiplied(); Gdx.gl.glViewport(x.toInt(), y.toInt(), d.toInt(), d.toInt())
        sGalaxy.bind(); white.bind(1); noise.bind(0)
        sGalaxy.setUniformi("u_noise", 0); sGalaxy.setUniformi("u_white", 1); sGalaxy.setUniformf("u_time", t); sGalaxy.setUniformf("u_lit", lit); sGalaxy.setUniformf("u_seed", seed)
        val k = 1.6f; sGalaxy.setUniformf("u_a", g.gasA.r * k + g.stars[1].r * 0.22f, g.gasA.g * k + g.stars[1].g * 0.22f, g.gasA.b * k + g.stars[1].b * 0.22f)
        sGalaxy.setUniformf("u_b", g.gasB.r * k + g.stars[2].r * 0.22f, g.gasB.g * k + g.stars[2].g * 0.22f, g.gasB.b * k + g.stars[2].b * 0.22f); rgb(sGalaxy, "u_hot", g.hot)
        full.draw(sGalaxy)
        Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
    }

    /** For the bench: the far stars the old way, to compare the two pictures. */
    var slowSky = false
    /** Set while the flight log is on. */
    var clock: GpuClock? = null
    /** For the bench: called after each pass with its name. */
    var mark: ((String) -> Unit)? = null
    private val wellNames = Array(3) { "u_well[$it]" }
    private val shockNames = Array(4) { "u_shock[$it]" }
    private val maxSuns = 90
    private val sunV = FloatArray(maxSuns * 8 * 13)
    /** Eight corners each: a star fills its circle, and the four corners of a square would be painted for nothing. */
    private val suns = shapes(maxSuns, 8); private val heads = quads(1); private val beasts = quads(3)

    private var neb: FrameBuffer? = null
    private var scene: FrameBuffer? = null
    private var bent: FrameBuffer? = null
    var outW = 0; private set
    var outH = 0; private set
    /** Sharpness of the light picture against the screen. The only thing the frame-rate guard may touch. */
    var scale = 0.8f; private set

    private fun quads(n: Int) = shapes(n, 4)
    private fun shapes(n: Int, c: Int) = Mesh(false, n * c, n * (c - 2) * 3, Gl.attr(2, "a_pos"), Gl.attr(2, "a_uv"), Gl.attr(3, "a_color"), Gl.attr(4, "a_misc"), Gl.attr(2, "a_tear")).apply {
        val ix = ShortArray(n * (c - 2) * 3); var k = 0
        for (i in 0 until n) for (j in 1..c - 2) { ix[k++] = (i * c).toShort(); ix[k++] = (i * c + j).toShort(); ix[k++] = (i * c + j + 1).toShort() }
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
        clock?.from(0); neb.begin(); Gl.fresh()
        sNeb.bind(); noise.bind(0)
        sNeb.setUniformi("u_noise", 0); sNeb.setUniformf("u_cam", cx, cy); sNeb.setUniformf("u_view", vw, vh); sNeb.setUniformf("u_time", t)
        // the more dangerous it gets, the more the clouds burn
        val h = fx.heat * 0.62f
        warm(sNeb, "u_deep", gx.deep, 0.020f, 0.002f, 0.004f, h * 0.7f); warm(sNeb, "u_gasA", gx.gasA, 0.46f, 0.030f, 0.012f, h); warm(sNeb, "u_gasB", gx.gasB, 0.30f, 0.055f, 0.020f, h * 0.8f); warm(sNeb, "u_hot", gx.hot, 1.0f, 0.34f, 0.08f, h * 0.8f)
        sNeb.setUniformf("u_pulse", fx.pulse); sNeb.setUniformf("u_shape", gx.shape)
        full.draw(sNeb)
        neb.end(); clock?.to(0); mark?.invoke("clouds")

        clock?.from(1); scene.begin(); Gl.fresh()
        sSky.bind(); white.bind(1); neb.colorBufferTexture.bind(0)
        sSky.setUniformi("u_neb", 0); sSky.setUniformi("u_white", 1)
        sSky.setUniformf("u_cam", cx, cy); sSky.setUniformf("u_view", vw, vh); sSky.setUniformf("u_time", t); sSky.setUniformf("u_eclipse", fx.eclipse); sSky.setUniformf("u_dim", fx.sky * (1f - 0.72f * fx.dark))
        sSky.setUniformf("u_px", vw / (outW * 0.8f), vh / (outH * 0.8f))
        val stars = if (slowSky) -1 else cells(cx, cy, vw, vh); sSky.setUniformf("u_split", if (stars < 0) 0f else 1f)
        full.draw(sSky)
        if (stars > 0) {
            Gl.additive(); far.setInstanceData(farV, 0, stars); sFar.bind(); white.bind(0)
            sFar.setUniformi("u_white", 0); sFar.setUniformf("u_eclipse", fx.eclipse); sFar.setUniformf("u_cam", cx, cy); sFar.setUniformf("u_view", vw, vh); sFar.setUniformf("u_time", t); sFar.setUniformf("u_dim", fx.sky * (1f - 0.72f * fx.dark)); sFar.setUniformf("u_pixel", vw / (outW * 0.8f))
            far.render(sFar, GL20.GL_TRIANGLE_STRIP, 0, 4)
        }
        mark?.invoke("sky")

        // the painting so far, then the tail
        Gl.additive()
        ribbons.begin()
        pathLine(s, cx, cy, hw, hh)
        circles(s, cx, cy, hw, hh, t)
        tail(s, fx, ex, ey)
        ribbons.draw(noise, t, cx, cy, hw, hh)

        mark?.invoke("lines and tail")
        Gl.premultiplied()
        drawSuns(s, cx, cy, hw, hh, t, ex, ey, max(fx.dark, 0.55f * fx.eclipse)); mark?.invoke("suns")

        Gl.additive()
        ribbons.begin()
        tornMatter(s, fx, ex, ey)
        beams(s, cx, cy, hw, hh, t)
        dangers(s, cx, cy, hw, hh, t)
        ribbons.draw(noise, t, cx, cy, hw, hh)
        fuses(s, cx, cy, hw, hh, t)
        if (aim) aim(s, fx, ex, ey)
        particles.draw(noise, t, cx, cy, hw, hh)
        val head = (1f - fx.hole) * fx.presence
        if (head > 0.01f) drawHead(s, fx, ex, ey, cx, cy, hw, hh, head)
        val rs = fx.holeRadius(s)
        val still = wells(s, cx, cy, hw, hh) == 0 && rs <= 0.02f && fx.shocks.all { it.k <= 0.001f }        // nothing bends light now, so the picture is already done
        if (still) { beastly(s, cx, cy, hw, hh, t, alpha); particles.drawOver(noise, t, cx, cy, hw, hh) }
        scene.end(); clock?.to(1); mark?.invoke("matter")

        // bend it
        val done = if (still) scene else bent
        if (!still) {
        Gl.opaque()
        clock?.from(2); bent.begin(); Gl.fresh()
        sLens.bind(); rays.ways.bind(2); rays.ends.bind(3); sLens.setUniformi("u_ways", 2); sLens.setUniformi("u_ends", 3); noise.bind(1); scene.colorBufferTexture.bind(0)
        sLens.setUniformi("u_scene", 0); sLens.setUniformi("u_noise", 1)
        sLens.setUniformf("u_view", vw, vh); sLens.setUniformf("u_you", ex - cx, ey - cy)
        sLens.setUniformf("u_rs", if (rs > 0.02f) rs else 0f)
        sLens.setUniformf("u_bend", 3.2f + min(5.5f, s.mass / 38f))
        sLens.setUniformf("u_disk", fx.disk)
        sLens.setUniformf("u_color", 0.08f + s.cr, 0.05f + s.cg * 0.9f, 0.03f + s.cb)
        val lean = 0.27f + 0.05f * sin(t * 0.7f); val roll = 0.38f * sin(t * 0.23f) - s.vx * 0.010f
        val nx = -sin(roll) * cos(lean); val ny = cos(roll) * cos(lean); val nz = sin(lean); sLens.setUniformf("u_normal", nx, ny, nz)
        val nl = hypot(nx, ny); val sx = ny / nl; val sy = -nx / nl; sLens.setUniformf("u_side1", sx, sy, 0f); sLens.setUniformf("u_side2", -nz * sy, nz * sx, nx * sy - ny * sx)
        sLens.setUniformf("u_fine", Noise.N * vw / bent.width / max(rs, 0.02f) * 4f / 6.2832f)
        sLens.setUniformf("u_time", t)
        for (i in 0 until 4) { val k = fx.shocks[i]; sLens.setUniformf(shockNames[i], k.x - cx, k.y - cy, k.r, k.k) }
        for (i in 0 until 3) sLens.setUniformf(wellNames[i], well[i * 3], well[i * 3 + 1], well[i * 3 + 2], if (i < wellCount) 1f else 0f)
        full.draw(sLens)
        // the timing rings go on top of the bent light, so the hole can never hide them
        beastly(s, cx, cy, hw, hh, t, alpha)
        particles.drawOver(noise, t, cx, cy, hw, hh)
        bent.end(); clock?.to(2)
        }
        mark?.invoke("bend")

        clock?.from(3); bloom.run(done.colorBufferTexture); clock?.to(3); mark?.invoke("glow")

        clock?.from(4); Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        Gl.fresh()
        develop(done.colorBufferTexture, t, if (fx.fringe > 0.004f) fx.fringe else 0f, fx.flash, fx.flashColor.r, fx.flashColor.g, fx.flashColor.b, fade, grey, 0.105f, (ex - cx) / vw + 0.5f, (ey - cy) / vh + 0.5f, if (fx.hole > 0.05f) rs * 2.62f / vh else 0f, danger = fx.danger, shade = 1f)
        mark?.invoke("film"); Gl.premultiplied()
        plates(s, cx, cy, hw, hh, t)
        if (s.trail.it != null) serpent(s, cx, cy, hw, hh, t, alpha, true, grey)
        Gl.premultiplied()
        particles.drawFinal(noise, t, cx, cy, hw, hh); clock?.to(4); clock?.collect(); mark?.invoke("signs")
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

    private fun warm(p: ShaderProgram, n: String, c: com.uruj.starripper.sim.Rgb, r: Float, g: Float, b: Float, k: Float) = p.setUniformf(n, c.r + (r - c.r) * k, c.g + (g - c.g) * k, c.b + (b - c.b) * k)

    /** Hunters are drawn after the light is bent: whatever you are, you always see them as they are. */
    private fun beastly(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float, alpha: Float) {
        Gl.additive()
        if (s.trail.it != null) { serpent(s, cx, cy, hw, hh, t, alpha); Gl.additive() }
        if (s.pack.all.isEmpty()) return
        ribbons.begin(); lanes(s, alpha); wakes(s, t); ribbons.draw(noise, t, cx, cy, hw, hh)
        hunters(s, cx, cy, hw, hh, t, alpha)
        Gl.additive()
    }

    private val spine = Array(3) { FloatArray(200) }; private val snakeV = FloatArray(4 * 13)
    /** What swims in your trail: its body lies on the path you flew, its head points along it. */
    private fun serpent(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float, alpha: Float, over: Boolean = false, grey: Float = 0f) {
        val b = s.trail.it ?: return; val q = s.trail; val w = q.wide(); val back = (1f - alpha) * Tuning.DT; val k = b.shown; if (k < 0.01f) return
        val n = (b.length / 0.0065f).toInt().coerceIn(12, 199); val sx = spine[0]; val sy = spine[1]; val sl = spine[2]; var far = 0f; var seen = false
        for (i in 0..n) {          // it winds a little inside your trail, and never leaves it
            val ago = b.lag + back + b.length * i / n; val e = 0.02f
            var x = q.x(ago); var y = q.y(ago); var dx = q.x(ago - e) - q.x(ago + e); var dy = q.y(ago - e) - q.y(ago + e); val l = hypot(dx, dy) + 1e-4f; dx /= l; dy /= l
            if (i > 0) far += hypot(x - sx[i - 1], y - sy[i - 1])
            val wind = sin(far * 1.1f / w - t * 9f) * 0.30f * w * min(1f, far / (2f * w)); x -= dy * wind; y += dx * wind
            sx[i] = x; sy[i] = y; sl[i] = far; if (kotlin.math.abs(x - cx) < hw + 4f * w && kotlin.math.abs(y - cy) < hh + 4f * w) seen = true
        }
        if (!seen) return
        val hurt = b.hurt; val gold = 0.75f + 0.25f * sin(t * 8f); val tip = max(0.45f, Trail.PIECE / max(0.1f, b.length)).coerceAtMost(1f)
        ribbons.pix = 2f * hw / (outW * (if (over) 1f else scale)) / w; ribbons.over = if (over) 1f else 0f; ribbons.grey = grey
        ribbons.begin(); ribbons.start(7f)
        for (i in 0..n) {
            val a = max(0, i - 1); val c = min(n, i + 1); var dx = sx[a] - sx[c]; var dy = sy[a] - sy[c]; val l = hypot(dx, dy) + 1e-4f; dx /= l; dy /= l
            val g = i.toFloat() / n; val slim = (0.72f + 0.30f * sin(3.1416f * min(1f, 0.08f + g * 0.95f))) * (1f - g * g * g * 0.90f) * min(1f, 0.80f + g * 3f); val m = ((g - (1f - tip)) / tip).coerceIn(0f, 1f) * gold
            ribbons.point(sx[i], sy[i], -dy, dx, w * 2.3f * slim, sl[i] / w, g, k, 0.10f + 1.15f * m + 0.9f * hurt, 1.05f - 0.25f * m, 0.48f - 0.32f * m + 0.4f * hurt)
        }
        ribbons.end(); Gl.premultiplied(); ribbons.draw(noise, t, cx, cy, hw, hh); ribbons.over = 0f
        val dx = sx[0] - sx[2]; val dy = sy[0] - sy[2]; val l = hypot(dx, dy) + 1e-4f; val shiver = if (b.near) 0.05f * w * sin(t * 80f) else 0f
        quad(snakeV, 0, sx[0] + dx / l * w * 0.7f + shiver, sy[0] + dy / l * w * 0.7f, w * 1.55f, 2.6f, 0.10f + 0.9f * hurt, 1.05f, 0.48f, b.seed, b.ready, hurt, k, dx / l, dy / l, 4)
        heads.setVertices(snakeV); sSnake.bind(); noise.bind(0)
        sSnake.setUniformi("u_noise", 0); sSnake.setUniformf("u_time", t); sSnake.setUniformf("u_over", if (over) 1f else 0f); sSnake.setUniformf("u_grey", grey); sSnake.setUniformf("u_cam", cx, cy); sSnake.setUniformf("u_half", hw, hh)
        heads.render(sSnake, GL20.GL_TRIANGLES)
    }

    /** Embers it drags along. */
    private fun wakes(s: Sim, t: Float) {
        for (h in s.pack.all) {
            val v = hypot(h.vx, h.vy); if (v < 6f) continue
            val ux = -h.vx / v; val uy = -h.vy / v; val long = min(9f, v * 0.28f); val cold = h.mood == Hunter.Mood.TIRED
            ribbons.start(0f, 1.6f)
            for (j in 0..14) { val q = j / 14f; val w = sin(q * 5f - t * 7f + h.seed * 9f) * 0.35f * q * h.r; ribbons.point(h.x + ux * long * q - uy * w, h.y + uy * long * q + ux * w, -uy, ux, h.r * (0.55f + 0.5f * q), q * long + t * 9f, q, 0.85f, if (cold) 0.35f else 1.3f, if (cold) 0.6f else 0.16f, if (cold) 1f else 0.05f) }
            ribbons.end()
        }
    }

    /** Where a hunter is about to go: dashes while it aims, a hard line once it has made up its mind. */
    private fun lanes(s: Sim, alpha: Float) {
        for (h in s.pack.all) {
            if (h.mood != Hunter.Mood.AIM) continue
            val z = h.r / Pack.SIZE; val ux = cos(h.look); val uy = sin(h.look); val far = Pack.LUNGE * Pack.LUNGE_TIME * z; val k = h.ready
            val wide = (h.r * Pack.JAWS + s.radius)
            ribbons.start(if (h.locked) 3f else 5f)
            for (j in 0..12) { val q = j / 12f; val at = h.r * 0.8f + far * q; ribbons.point(h.x + ux * at, h.y + uy * at, -uy, ux, if (h.locked) 0.42f else 0.30f, at, if (h.locked) 0f else q * 0.7f, (0.5f + 1.1f * k) * (if (h.locked) 1.5f * (1f - 0.6f * q) else 1f), 1.6f, 0.26f, 0.08f) }
            ribbons.end()
            // and how wide its mouth is
            for (side in -1..1 step 2) { ribbons.start(3f); for (j in 0..8) { val q = j / 8f; val at = h.r + far * q; ribbons.point(h.x + ux * at - uy * side * wide, h.y + uy * at + ux * side * wide, -uy, ux, 0.10f, at, 0f, (0.15f + 0.55f * k) * (1f - 0.7f * q), 1.4f, 0.24f, 0.08f) }; ribbons.end() }
        }
    }

    private val beastV = FloatArray(3 * 4 * 13)
    private fun hunters(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float, alpha: Float) {
        var n = 0
        for (h in s.pack.all) {
            val m = h.r * 3.2f; val back = (1f - alpha) * Tuning.DT; val x = h.x - h.vx * back; val y = h.y - h.vy * back
            if (n >= 3 || x < cx - hw - m || x > cx + hw + m || y < cy - hh - m || y > cy + hh + m) continue
            val shiver = if (h.locked) 0.06f * sin(t * 90f) else 0f
            quad(beastV, n * 4 * stride, x + shiver, y - shiver, h.r * (1f + 0.10f * h.ready), 3.2f, 1.25f, 0.13f, 0.06f, h.seed, h.ready, h.hurt, when (h.mood) { Hunter.Mood.TIRED -> 1f; Hunter.Mood.LUNGE -> 2f; else -> 0f }, cos(h.look), sin(h.look), 4)
            // one spark over its head for every hit it still takes
            for (i in 0 until h.most) { val px = x + (i - (h.most - 1) * 0.5f) * h.r * 0.52f; val py = y + h.r * 2.05f; val on = i < h.life; particles.hoop(px, py, h.r * 0.17f, h.r * (if (on) 0.17f else 0.05f), 1f, if (on) 0.34f else 0.25f, if (on) 0.16f else 0.2f, if (on) 1f else 0.4f) }
            if (h.open) {          // open: a ring that closes shows for how long
                val q = h.openLeft; val b = 0.75f + 0.25f * sin(t * 18f)
                particles.hoop(x, y, h.r * 1.30f, 0.16f, 0.45f, 0.95f, 1f, 1.5f * b); particles.hoop(x, y, h.r * (1.30f + 1.9f * q), 0.11f, 0.45f, 0.90f, 1f, 0.9f)
                for (j in 0 until 4) { val g = t * 1.4f + j * 1.5708f; val d = h.r * (1.75f + 0.25f * b); particles.hoop(x + cos(g) * d, y + sin(g) * d, h.r * 0.10f, h.r * 0.10f, 0.6f, 1f, 1f, 1.3f) }
            }
            n++
        }
        if (n == 0) return
        Gl.premultiplied()
        beasts.setVertices(beastV, 0, n * 4 * stride)
        sHunt.bind(); noise.bind(0)
        sHunt.setUniformi("u_noise", 0); sHunt.setUniformf("u_time", t); sHunt.setUniformf("u_cam", cx, cy); sHunt.setUniformf("u_half", hw, hh)
        beasts.render(sHunt, GL20.GL_TRIANGLES, 0, n * 6)
    }

    /** Stars about to burn out, the golden one and the wormhole: heat and rings that say how long is left. */
    private fun fuses(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float) {
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (o.dead || (!o.burning && !o.golden) || kotlin.math.abs(o.x - cx) > hw + o.nova || kotlin.math.abs(o.y - cy) > hh + o.nova) continue
            if (o.golden) { val b = 0.8f + 0.2f * sin(t * 7f); particles.hoop(o.x, o.y, o.r + 1.5f, 0.10f, 1f, 0.75f, 0.25f, 0.9f * b); particles.hoop(o.x, o.y, o.r + 1.5f + 2.4f * ((t * 0.8f) % 1f), 0.06f, 1f, 0.75f, 0.25f, 0.7f * (1f - (t * 0.8f) % 1f)); continue }
            val q = (o.fuse / Heat.FUSE_WARN).coerceIn(0f, 1f); val stop = o === s.tether          // while you hold it the heat stands still, and turns gold
            val f = if (stop) 0.75f + 0.25f * sin(t * 9f) else if (q < 0.35f) 0.75f + 0.25f * sin(t * 45f) else 1f
            particles.bomb(o.x, o.y, o.nova, (o.r + (o.nova - o.r) * (1f - q)) / o.nova * 0.90f, 1f, if (stop) 0.72f else 0.16f, if (stop) 0.25f else 0.06f, (0.62f + 0.38f * (1f - q)) * f)
        }
        if (s.rare.open > 0.01f) { val k = s.rare.open; for (j in 0 until 3) { val q = (t * 0.7f + j / 3f) % 1f; particles.hoop(s.rare.hx, s.rare.hy, 2.6f + 5.5f * (1f - q), 0.09f, 0.35f, 0.75f, 1f, k * q * (1f - q) * 3.2f) } }
    }

    private val well = FloatArray(9); private var wellCount = 0
    /** The rogue holes on screen, at most three, for bending light. */
    private fun wells(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float): Int {
        wellCount = 0
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (o.kind != Kind.WELL || o.dead || wellCount >= 3 || kotlin.math.abs(o.x - cx) > hw + o.r * 8f || kotlin.math.abs(o.y - cy) > hh + o.r * 8f) continue
            well[wellCount * 3] = o.x - cx; well[wellCount * 3 + 1] = o.y - cy; well[wellCount * 3 + 2] = o.r; wellCount++
        }
        if (s.rare.open > 0.05f && wellCount < 3) { well[wellCount * 3] = s.rare.hx - cx; well[wellCount * 3 + 1] = s.rare.hy - cy; well[wellCount * 3 + 2] = 2.2f * s.rare.open; wellCount++ }
        return wellCount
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
            // where it can be seen the points are joined by curves, or a tight swing would show its corners
            if (i + 2 < n && kotlin.math.abs(b.x - cx) < hw + 1.5f && kotlin.math.abs(b.y - cy) < hh + 1.5f) { val e = p[i + 2]
                if (hypot(c.x - b.x, c.y - b.y) < 3f) for (j in 1..2) { val q = j / 3f; val q2 = q * q; val q3 = q2 * q
                    val m0x = (c.x - a.x) * 0.5f; val m0y = (c.y - a.y) * 0.5f; val m1x = (e.x - b.x) * 0.5f; val m1y = (e.y - b.y) * 0.5f
                    val x = (2 * q3 - 3 * q2 + 1) * b.x + (q3 - 2 * q2 + q) * m0x + (3 * q2 - 2 * q3) * c.x + (q3 - q2) * m1x; val y = (2 * q3 - 3 * q2 + 1) * b.y + (q3 - 2 * q2 + q) * m0y + (3 * q2 - 2 * q3) * c.y + (q3 - q2) * m1y
                    var ux = (6 * q2 - 6 * q) * (b.x - c.x) + (3 * q2 - 4 * q + 1) * m0x + (3 * q2 - 2 * q) * m1x; var uy = (6 * q2 - 6 * q) * (b.y - c.y) + (3 * q2 - 4 * q + 1) * m0y + (3 * q2 - 2 * q) * m1y; val ul = hypot(ux, uy) + 1e-4f; ux /= ul; uy /= ul
                    ribbons.point(x, y, -uy, ux, 0.10f, 0f, 0f, k, b.r + (c.r - b.r) * q, b.g + (c.g - b.g) * q, b.b + (c.b - b.b) * q) } }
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
            val c = Looks.color(fx.look, age, fx.tl[i], fx.time, fx.tr[i], fx.tg[i], fx.tb[i])
            // a black hole shows what lies right behind it as a ring, and there a tail that starts with an edge would tear it: so it swells up out of nothing, a little ahead of you
            if (k == 0 && fx.hole > 0.01f) for (j in 8 downTo 1) { val q = 1f - j / 8f; val ahead = fx.holeRadius(s) * 1.5f * j / 8f; ribbons.point(x + tx * ahead, y + ty * ahead, -ty, tx, wide, fx.tl[i] + ahead, age, fx.tk[i] * fx.presence * q * q * (3f - 2f * q), c[0], c[1], c[2]) }
            ribbons.point(x, y, -ty, tx, wide, fx.tl[i], age, fx.tk[i] * fx.presence, c[0], c[1], c[2])
            k += step
        }
        ribbons.end()
    }

    private fun tornMatter(s: Sim, fx: Fx, ex: Float, ey: Float) {
        val soft = fx.holeRadius(s) * 1.5f        // a strand that ends with an edge behind a black hole would show as an edge in its ring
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
                    val near = if (fx.hole > 0.01f) min(1f, hypot(x - ex, y - ey) / soft).let { 1f - fx.hole.coerceAtMost(1f) * (1f - it * it * (3f - 2f * it)) } else 1f
                    ribbons.point(x, y, -ty, tx, w, q * 9f + strand * 31f, 0.12f, t.tear * (if (strand == 0) 1.25f else 0.8f) * min(1f, q * 5f).let { it * it * (3f - 2f * it) } * near, r, g, b)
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

    private fun circle(x: Float, y: Float, r: Float, half: Float, k: Float, cr: Float, cg: Float, cb: Float, seg: Int = 56) {
        ribbons.start(3f)
        for (i in 0..seg) { val a = i * 6.2831855f / seg; val c = cos(a); val n = sin(a); ribbons.point(x + c * r, y + n * r, c, n, half, 0f, 0f, k, cr, cg, cb) }
        ribbons.end()
    }

    /** Shells left on a giant, and the paths of things that go round each other. */
    private fun circles(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float) {
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (o.dead) continue
            val reach = o.r + o.orbit * 2f + 6f
            if (o.x < cx - hw - reach || o.x > cx + hw + reach || o.y < cy - hh - reach || o.y > cy + hh + reach) continue
            if (o.kind == Kind.GIANT) {
                val left = o.layersLeft
                for (j in 0 until left) {
                    val top = j == left - 1
                    val worn = if (top) 1f - o.shell else 0f
                    val shiver = worn * 0.10f * sin(t * 31f + j)
                    circle(o.x, o.y, o.r + (if (o.plates) Tuning.PLATE + 0.45f + j * 0.30f else 0.55f + j * 0.42f) + shiver, if (top) 0.17f else 0.11f, (if (top) 0.95f - 0.35f * worn + 0.35f * o.tear else 0.42f), o.color.r + 0.25f + 0.5f * worn, o.color.g + 0.22f, o.color.b + 0.18f, 72)
                }
                // breathing in: rings run down to its skin
                val pull = o.haste(0f) - 1f
                if (pull > 0.02f) for (j in 0 until 3) { val q = (t * 0.9f + j / 3f) % 1f; circle(o.x, o.y, o.r + 0.6f + 7f * (1f - q), 0.35f, pull * 1.5f * q * (1f - q) * 3f, o.color.r + 0.2f, o.color.g + 0.08f, o.color.b + 0.05f, 72) }
            } else if (o.host != null) circle(o.cx, o.cy, o.orbit, 0.07f, 0.30f, 1f, 0.35f, 0.18f, 84)
            else if (o.kind == Kind.WELL) for (j in 0 until 2) { val q = (t * 0.35f + j * 0.5f + o.seed) % 1f; circle(o.x, o.y, o.r * 1.6f + 6.5f * (1f - q), 0.12f, 0.55f * q * (1f - q) * 4f * 0.5f, 1f, 0.42f, 0.16f) }
            else if (o.twin != null && o.phase <= (o.twin?.phase ?: 0f)) {
                val p = o.twin!!
                circle(o.cx, o.cy, o.orbit, 0.06f, 0.30f, 0.9f, 0.85f, 0.7f)
                // fire flowing between the pair
                val dx = p.x - o.x; val dy = p.y - o.y; val d = hypot(dx, dy) + 1e-3f; val ux = dx / d; val uy = dy / d
                ribbons.start(1f, 1.4f)
                for (j in 0..12) {
                    val q = o.r * 0.8f + (d - (o.r + p.r) * 0.8f) * j / 12f; val m = 2f * j / 12f - 1f
                    val w = 0.35f + 0.55f * m * m * min(o.r, p.r)
                    ribbons.point(o.x + ux * q, o.y + uy * q, -uy, ux, w, q * 2.2f, 0.10f, 0.55f, o.color.r + (p.color.r - o.color.r) * j / 12f, o.color.g + (p.color.g - o.color.g) * j / 12f, o.color.b + (p.color.b - o.color.b) * j / 12f)
                }
                ribbons.end()
            }
        }
    }

    private fun beams(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float) {
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (!o.beams || o.dead) continue
            val warn = o.beamWarn; val fire = o.beamFire
            if (!warn && !fire) continue
            val len = Tuning.BEAM_LENGTH * (if (o.kind == Kind.GIANT) 1.15f else 1f)
            val far = o.r + len
            if (o.x < cx - hw - far || o.x > cx + hw + far || o.y < cy - hh - far || o.y > cy + hh + far) continue
            val ux = cos(o.beamAngle); val uy = sin(o.beamAngle)
            val f = o.beamClock / o.beamPeriod
            // thin lines that brighten, then the real thing opening up and dying down
            val open = if (fire) min(1f, (f - Tuning.BEAM_FIRE) * 22f) * min(1f, (1f - f) * 14f) else 0f
            val near = if (warn) (f - 0.42f) / (Tuning.BEAM_FIRE - 0.42f) else 0f
            for (side in -1..1 step 2) {
                ribbons.start(if (fire) 4f else 5f)
                for (j in 0..10) {
                    val q = j / 10f; val at = o.r * 0.92f + (len + o.r * 0.08f) * q
                    val w = if (fire) Tuning.BEAM_HALF * 1.9f * open * (0.75f + 0.25f * min(1f, q * 5f)) else 0.16f + 0.12f * near
                    ribbons.point(o.x + ux * side * at, o.y + uy * side * at, -uy, ux, w, at, q, if (fire) 1.15f * open else 0.35f + 0.9f * near, o.color.r + 0.05f, o.color.g + 0.05f, o.color.b + 0.10f)
                }
                ribbons.end()
            }
        }
    }

    /** Comets with their path drawn ahead of them, and the plates of the last giant. */
    private fun dangers(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float) {
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (o.dead) continue
            if (o.kind == Kind.COMET) {
                val sp = hypot(o.vx, o.vy) + 1e-3f; val ux = o.vx / sp; val uy = o.vy / sp
                val dx = cx - o.x; val dy = cy - o.y
                if (kotlin.math.abs(-dx * uy + dy * ux) > hw + hh) continue
                val on = if (o.delay > 0f) 0.55f + 0.45f * sin(t * 22f) else 1f
                ribbons.start(5f)                 // where it will go
                for (j in 0..14) { val q = j / 14f; val at = o.r + q * 46f; ribbons.point(o.x + ux * at, o.y + uy * at, -uy, ux, 0.34f, at, q, 1.05f * on, 0.55f, 0.95f, 1.25f) }
                ribbons.end()
                if (o.delay > 0f) continue
                ribbons.start(0f, 2.2f)           // where it has been
                for (j in 0..18) { val q = j / 18f; val at = -q * 11f * (sp / 19f); ribbons.point(o.x + ux * at, o.y + uy * at, -uy, ux, o.r * (0.9f + 1.5f * q), -at + t * 6f, q, 1.35f, o.color.r, o.color.g, o.color.b) }
                ribbons.end()
            }
        }
    }

    /** The plates of the last giant, drawn on the finished picture so no fire can hide them. */
    private fun plates(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float) {
        if (s.stars.none { it.plates && !it.dead }) return
        Gl.premultiplied()
        ribbons.begin()
        for (o in s.stars) if (o.plates && !o.dead) for (side in 0..1) {
            val mid = o.plateAngle + side * 3.1415927f; val wide = Tuning.PLATE_HALF + 0.05f; val arc = wide * (o.r + 1f)
            ribbons.start(6f)
            for (j in 0..30) {
                val e = j / 15f - 1f; val a = mid + e * wide; val c = cos(a); val n = sin(a)
                val slope = min(1f, (1f - kotlin.math.abs(e)) * 8f); val high = Tuning.PLATE * (0.25f + 0.75f * slope); val at = o.r + 0.02f + high * 0.5f
                ribbons.point(o.x + c * at, o.y + n * at, c, n, high * 0.5f, e * arc, kotlin.math.abs(e), 1f, 1f, 0.72f, 0.30f)
            }
            ribbons.end()
        }
        ribbons.draw(noise, t, cx, cy, hw, hh)
    }

    private fun aim(s: Sim, fx: Fx, ex: Float, ey: Float) {
        val g = s.target
        if (g != null && s.tether == null) {
            // dashed white: hold on and it's yours. Solid orange, twice: this one you have to let go of
            if (g.heavy) {
                val b = 0.85f + 0.25f * sin(fx.time * 9f)
                particles.hoop(g.x, g.y, g.r + (if (g.plates) Tuning.PLATE + 0.9f + 0.30f * g.layersLeft else if (g.kind == Kind.GIANT) 1.2f + 0.42f * g.layersLeft else 0.75f), 0.10f, 1f, 0.42f, 0.08f, 0.95f * b)
                if (g.kind != Kind.GIANT) particles.hoop(g.x, g.y, g.r + 1.15f, 0.06f, 1f, 0.42f, 0.08f, 0.60f * b)
            } else particles.hoop(g.x, g.y, g.r + 0.80f, 0.13f, 0.75f, 0.9f, 1f, if (g.kind == Kind.CINDER) 0.30f else 0.85f, true)
        }
        rings(s, fx, ex, ey)
        // flying straight into something: it lights up red while there is still time to grab a star
        s.foe?.let { o -> if (s.tether == null && s.fear < Tuning.FORESIGHT && !o.dead) {
            val k = (1f - s.fear / Tuning.FORESIGHT).coerceIn(0f, 1f); val z = fx.viewW / 22f; val rr = (o.r + 0.12f) / 0.90f; val f = 0.8f + 0.2f * sin(fx.time * (14f + 22f * k))
            particles.once(o.x, o.y, rr, 2.2f, 0.16f, 0.06f, (0.45f + 0.85f * k) * f, Particles.HOOP, 0.17f * z / rr)
            particles.hoop(o.x, o.y, o.r + 0.6f + s.fear * 3.2f * z, 0.07f * z, 1.9f, 0.20f, 0.10f, 0.75f * f)
        } }
        if (s.tether != null) {      // where letting go would send you. Red: into something
            val sp = hypot(s.vx, s.vy) + 1e-3f; bad += ((if (s.badFling) 1f else 0f) - bad) * 0.30f
            for (i in 1..9) {
                val d = s.radius + 1.1f * i
                particles.once(ex + s.vx / sp * d, ey + s.vy / sp * d, 0.17f - 0.010f * i, 0.8f + 1.0f * bad, 0.92f - 0.74f * bad, 1f - 0.92f * bad, (1.1f + 0.5f * bad) * (1f - i / 10f), Particles.SPARK)
            }
        }
    }

    private var bad = 0f

    /** The clock you play by: an outer ring closes on the ring round you, and they meet when you would crash. */
    private fun rings(s: Sim, fx: Fx, ex: Float, ey: Float) {
        val home = max(0.75f, s.radius * 1.55f + 0.25f); val z = fx.viewW / 22f
        val d = fx.ringTime
        if (s.tether != null && d < 1.35f) {
            val on = min(1f, (1.35f - d) * 5f)
            val now = s.now
            val r: Float; val g: Float; val b: Float
            when {
                d <= now -> { val f = 0.75f + 0.25f * sin(fx.time * 60f); r = 1.9f * f; g = 0.16f * f; b = 0.10f * f }
                d <= Tuning.GOOD -> { r = 1.5f; g = 0.55f; b = 0.06f }
                else -> { r = 0.85f; g = 0.95f; b = 1.05f }
            }
            val thick = if (d <= now) 0.21f else 0.11f
            particles.hoop(ex, ey, home, 0.10f * z, r, g, b, 0.95f * on)
            particles.hoop(ex, ey, home + max(0f, d) * 4.6f * z, thick * z, r, g, b, (0.6f + 0.6f * (1f - d / 1.35f)) * on)
            // and what you would hit lights up red
            s.threat?.let { if (d <= Tuning.WARN) { val rr = (it.r + 0.10f) / 0.90f; particles.once(it.x, it.y, rr, 2.2f, 0.16f, 0.06f, 1.1f * (1f - d / Tuning.WARN) + (if (d <= now) 0.4f else 0f), Particles.HOOP, 0.20f * z / rr) } }
        }
        if (fx.gradeK > 0.02f) {
            val k = fx.gradeK
            val c = fx.gradeColor
            particles.hoop(ex, ey, home + (1f - k) * (2.2f + 2.4f * fx.gradeSize) * z, (0.10f + 0.10f * fx.gradeSize) * z, c.r, c.g, c.b, 1.4f * k * k)
        }
    }

    /** A tail on its own, waving, for the menus. */
    private fun swatch(l: com.uruj.starripper.meta.Look, x: Float, y: Float, long: Float, t: Float) {
        ribbons.start(0f, 1.1f)
        for (i in 0..60) {
            val q = i / 60f; val px = x + long * (0.40f - 0.86f * q); val w = sin(q * 5.2f - t * 1.6f)
            val slope = cos(q * 5.2f - t * 1.6f) * 5.2f * long * 0.055f / (-0.86f * long); val n = sqrt(1f + slope * slope)
            val c = Looks.color(l, q, -q * long * 1.6f + t * 14f, t, 1.0f, 0.62f, 0.35f)
            ribbons.point(px, y + w * long * 0.055f * (0.3f + q), slope / n, -1f / n, long * (0.055f + 0.07f * sqrt(q)), -q * long * 1.6f + t * 14f, q, 1.35f, c[0], c[1], c[2])
        }
        ribbons.end()
    }

    /** One picture for [Gallery]: the same passes as the game, without the sky. */
    fun small(light: FrameBuffer, bent: FrameBuffer, film: FrameBuffer, bloom: Bloom, s: Sim, t: Float, cx: Float, cy: Float, hw: Float, hh: Float, hole: Pair<Float, Float>?, hoops: List<FloatArray>, tails: List<Triple<com.uruj.starripper.meta.Look, Float, Float>>, cw: Float) {
        light.begin(); Gdx.gl.glClearColor(0.006f, 0.004f, 0.016f, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gl.additive(); ribbons.begin(); circles(s, cx, cy, hw, hh, t); for (k in tails) swatch(k.first, k.second, k.third, cw, t); ribbons.draw(noise, t, cx, cy, hw, hh)
        Gl.premultiplied(); drawSuns(s, cx, cy, hw, hh, t, cx, cy, 0f)
        Gl.additive(); ribbons.begin(); beams(s, cx, cy, hw, hh, t); dangers(s, cx, cy, hw, hh, t); lanes(s, 1f); ribbons.draw(noise, t, cx, cy, hw, hh); hunters(s, cx, cy, hw, hh, t, 1f); if (s.trail.it != null) serpent(s, cx, cy, hw, hh, t, 1f); Gl.additive(); fuses(s, cx, cy, hw, hh, t)
        light.end()
        var done = light
        if (hole != null || wells(s, cx, cy, hw, hh) > 0) {
            wells(s, cx, cy, hw, hh)
            Gl.opaque(); bent.begin(); Gl.fresh(); sLens.bind(); rays.ways.bind(2); rays.ends.bind(3); sLens.setUniformi("u_ways", 2); sLens.setUniformi("u_ends", 3); noise.bind(1); light.colorBufferTexture.bind(0)
            sLens.setUniformi("u_scene", 0); sLens.setUniformi("u_noise", 1); sLens.setUniformf("u_view", hw * 2f, hh * 2f)
            sLens.setUniformf("u_you", (hole?.first ?: 0f) - cx, (hole?.second ?: 0f) - cy); sLens.setUniformf("u_rs", if (hole != null) 0.78f else 0f)
            sLens.setUniformf("u_bend", 3.4f); sLens.setUniformf("u_disk", 1f); sLens.setUniformf("u_color", 1.0f, 0.55f, 0.25f)
            sLens.setUniformf("u_normal", 0.3f, 0.90f, 0.31f); sLens.setUniformf("u_time", t)
            for (i in 0 until 4) sLens.setUniformf(shockNames[i], 0f, 0f, 0f, 0f)
            for (i in 0 until 3) sLens.setUniformf(wellNames[i], well[i * 3], well[i * 3 + 1], well[i * 3 + 2], if (i < wellCount) 1f else 0f)
            full.draw(sLens); bent.end(); done = bent
        }
        bloom.run(done.colorBufferTexture)
        film.begin(); Gl.fresh()
        develop(done.colorBufferTexture, t, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0.09f, bloom = bloom)
        plates(s, cx, cy, hw, hh, t); if (s.trail.it != null) serpent(s, cx, cy, hw, hh, t, 1f, true); Gl.premultiplied()
        for (h in hoops) particles.hoop(h[0], h[1], h[2], h[3], h[4], h[5], h[6], 0.95f, h[7] > 0.5f)
        particles.drawFinal(noise, t, cx, cy, hw, hh)
        film.end()
    }

    private fun quad(v: FloatArray, at: Int, x: Float, y: Float, r: Float, q: Float, cr: Float, cg: Float, cb: Float, a: Float, b: Float, c: Float, d: Float, tx: Float, ty: Float, corners: Int) {
        var n = at; val far = q / cos(3.1415927f / corners)
        for (k in 0 until corners) {
            val g = (k + 0.5f) * 6.2831855f / corners; val sx = far * cos(g); val sy = far * sin(g)
            v[n] = x + sx * r; v[n + 1] = y + sy * r; v[n + 2] = sx; v[n + 3] = sy; v[n + 4] = cr; v[n + 5] = cg; v[n + 6] = cb
            v[n + 7] = a; v[n + 8] = b; v[n + 9] = c; v[n + 10] = d; v[n + 11] = tx; v[n + 12] = ty
            n += stride
        }
    }

    private fun drawSuns(s: Sim, cx: Float, cy: Float, hw: Float, hh: Float, t: Float, ex: Float, ey: Float, dark: Float) {
        var n = 0
        for (i in s.stars.indices) {
            val o = s.stars[i]
            if (o.dead || n >= maxSuns) continue
            val m = o.r * 2.6f
            if (o.x < cx - hw - m || o.x > cx + hw + m || o.y < cy - hh - m || o.y > cy + hh + m) continue
            val kind = when (o.kind) { Kind.SUN -> 0f; Kind.CINDER -> 1f; Kind.GIANT -> 2f; Kind.PULSAR -> 3f; Kind.WELL -> 5f; Kind.COMET -> 6f }.let { if (o.dense) 4f else if (o.ghost) 0.45f * (1f - o.glow) else it }
            val young = (1f - o.age / 0.9f).coerceIn(0f, 1f)
            var k = (1f + young * 2.5f) * o.haste(0f)
            if (o.burning) { val q = 1f - (o.fuse / Heat.FUSE_WARN).coerceIn(0f, 1f); k *= 1f + 2.2f * q * q + 0.5f * q * sin(t * (30f + 40f * q)) }
            if (dark > 0.01f && o.kind != Kind.COMET) k *= 1f - dark * (0.86f * ((hypot(o.x - ex, o.y - ey) - o.r - 8f) / 9f).coerceIn(0f, 1f))
            val comet = o.kind == Kind.COMET; val sp = if (comet) hypot(o.vx, o.vy) + 1e-3f else 1f
            if (comet && o.delay > 0f) continue
            quad(sunV, n * 8 * stride, o.x, o.y, o.r, 2.6f, o.color.r * k, o.color.g * k, o.color.b * k, o.seed, if (o.kind == Kind.GIANT) 0.55f * (1f - o.h) + 0.45f * (1f - o.shell) else 1f - o.h, o.tear, kind, if (comet) o.vx / sp else cos(o.tearAngle), if (comet) o.vy / sp else sin(o.tearAngle), 8)
            n++
        }
        if (s.rare.open > 0.01f && n < maxSuns) { quad(sunV, n * 8 * stride, s.rare.hx, s.rare.hy, 2.2f * s.rare.open, 2.6f, 0.18f, 0.55f, 1.3f, 0.4f, 0f, 0f, 5f, 1f, 0f, 8); n++ }
        if (n == 0) return
        suns.setVertices(sunV, 0, n * 8 * stride)
        sSun.bind(); noise.bind(0)
        sSun.setUniformi("u_noise", 0); sSun.setUniformf("u_time", t); sSun.setUniformf("u_cam", cx, cy); sSun.setUniformf("u_half", hw, hh)
        suns.render(sSun, GL20.GL_TRIANGLES, 0, n * 18)
    }

    private val headV = FloatArray(4 * 13)
    private fun drawHead(s: Sim, fx: Fx, ex: Float, ey: Float, cx: Float, cy: Float, hw: Float, hh: Float, k: Float) {
        val sp = hypot(s.vx, s.vy) + 1e-3f
        val blink = if (s.safe > 0f) 0.65f + 0.35f * sin(fx.time * 40f) else 1f
        quad(headV, 0, ex, ey, s.radius * 0.95f, 6f, s.cr, s.cg, s.cb, fx.dense, k * blink, min(1f, sp / 32f), 0f, s.vx / sp, s.vy / sp, 4)
        heads.setVertices(headV)
        sHead.bind(); noise.bind(0)
        sHead.setUniformi("u_noise", 0); sHead.setUniformf("u_time", fx.time); sHead.setUniformf("u_cam", cx, cy); sHead.setUniformf("u_half", hw, hh)
        heads.render(sHead, GL20.GL_TRIANGLES)
    }

    override fun dispose() {
        neb?.dispose(); scene?.dispose(); bent?.dispose()
        listOf(full, noise, white, particles, ribbons, bloom, sNeb, sSky, sFar, far, sSun, sHead, sHunt, sSnake, beasts, sLens, rays, sFinal, sGalaxy, suns, heads).forEach { (it as Disposable).dispose() }
    }
}
