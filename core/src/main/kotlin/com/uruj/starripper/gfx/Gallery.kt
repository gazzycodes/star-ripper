package com.uruj.starripper.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.utils.Disposable
import com.uruj.starripper.meta.Look
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Rgb
import com.uruj.starripper.sim.Setup
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Star
import com.uruj.starripper.sim.Tuning
import kotlin.math.cos
import kotlin.math.sin

/** Small living pictures for the menus: the guide's stars and the tails, drawn with the game's own light. One texture, cut into cells. */
class Gallery(private val r: Renderer, val cols: Int, val rows: Int, private val cw: Float, private val ch: Float, px: Int) : Disposable {
    private val W = cols * px; private val H = (rows * px * ch / cw).toInt()
    private val light = Gl.target(W, H); private val bent = Gl.target(W, H)
    private val film = FrameBuffer(Pixmap.Format.RGBA8888, W, H, false)
    private val bloom = Bloom(r.full).apply { resize(W, H, 5) }
    val texture: Texture get() = film.colorBufferTexture
    private val s = Sim(Setup(1, training = true, first = Galaxies.training))
    private var hole: Pair<Float, Float>? = null
    private var hoops = ArrayList<FloatArray>()
    private var tails = ArrayList<Triple<Look, Float, Float>>()
    private var t = 0f

    init { film.colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); s.drill = com.uruj.starripper.sim.Drill(empty = true) }

    private fun cx(i: Int) = ((i % cols) + 0.5f) * cw
    private fun cy(i: Int) = (rows - 1 - (i / cols) + 0.5f) * ch

    fun clear() { s.stars.clear(); s.pack.all.clear(); s.trail.clear(); coil = null; s.giant = null; hole = null; hoops.clear(); tails.clear() }

    /** Puts the picture of one guide entry into cell [i]. */
    fun entry(i: Int, id: Int) {
        val x = cx(i); val y = cy(i); val g = Galaxies.all
        fun sun(r0: Float, c: Rgb, k: Kind = Kind.SUN, dx: Float = 0f, dy: Float = 0f) = Star(x + dx, y + dy, r0, k, c, 0.13f + 0.17f * i).also { it.age = 5f; s.stars += it }
        when (id) {
            0 -> { sun(2.6f, g[0].stars[0]); hoops += floatArrayOf(x, y, 3.6f, 0.17f, 0.75f, 0.9f, 1f, 1f) }
            1 -> { sun(2.6f, g[0].stars[2]).dense = true; hoops += floatArrayOf(x, y, 3.5f, 0.14f, 1f, 0.42f, 0.08f, 0f); hoops += floatArrayOf(x, y, 4.0f, 0.08f, 1f, 0.42f, 0.08f, 0f) }
            2 -> { val a = sun(1.7f, g[1].stars[0]); val b = sun(1.5f, g[1].stars[1]); a.twin = b; b.twin = a; for ((k, q) in listOf(a, b).withIndex()) { q.cx = x; q.cy = y; q.orbit = 2.9f; q.turn = 0.8f; q.phase = 0.4f + k * 3.1416f } }
            3 -> sun(1.7f, Rgb(0.55f, 0.85f, 1.25f), Kind.PULSAR)
            4 -> sun(2.6f, g[5].stars[0]).also { it.ghost = true }
            5 -> hole = x to y
            6 -> tails += Triple(Look.FED, x, y)
            7 -> sun(2.5f, g[0].stars[0], Kind.CINDER).h = 0.45f
            8 -> { val h = sun(2.1f, g[1].stars[1]); h.dense = true; sun(0.95f, g[0].stars[0], Kind.CINDER).also { it.host = h; it.cx = x; it.cy = y; it.orbit = 4.4f; it.turn = 1.0f } }
            9 -> sun(1.5f, Rgb(0.55f, 0.85f, 1.25f), Kind.PULSAR).also { it.beams = true; it.beamPeriod = 2.6f; it.beamAngle = 0.6f; it.turn = 0.4f }
            10 -> sun(1.3f, Rgb(0.6f, 0.95f, 1.2f), Kind.COMET).also { it.vx = -12f; it.vy = 0.001f }
            11 -> sun(1.9f, Rgb(0.9f, 0.35f, 0.12f), Kind.WELL)
            12 -> sun(3.0f, g[5].giant, Kind.GIANT).also { it.layers = 1; it.plates = true }
            13 -> s.pack.all += com.uruj.starripper.sim.Hunter(x + 0.9f, y, 1.8f, 2, 0.3f).also { it.look = 0.35f; it.ready = 0.35f }
            14 -> sun(1.7f, g[0].stars[0]).also { it.fuse = 1.4f }
            15 -> for (k in 0..6) sun(0.42f, Rgb(1.3f, 1.1f, 1.0f), Kind.SUN, -4f + 1.35f * k, ((k * 7) % 5 - 2) * 1.5f)
            16 -> sun(2.1f, Rgb(1.9f, 1.15f, 0.22f)).golden = true
            17 -> { sun(2.7f, Rgb(1f, 0.7f, 0.4f), Kind.WELL) }
            18 -> { sun(2.0f, Rgb(0.18f, 0.55f, 1.3f), Kind.WELL) }
            19 -> coil = x to y
            in 20..25 -> { val q = g[id - 20]; val o = sun(2.9f, q.giant, Kind.GIANT); o.layers = 4; o.h = 1f
                if (id == 21) sun(0.85f, q.giant, Kind.CINDER).also { it.host = o; it.cx = x; it.cy = y; it.orbit = 5.1f; it.turn = 0.8f }
                if (id == 22) { o.beams = true; o.beamPeriod = 3.2f; o.beamAngle = 0.7f; o.turn = 0.3f }
                if (id == 24) o.breathes = true
                if (id == 25) { o.plates = true; o.layers = 2 } }
        }
    }
    private var coil: Pair<Float, Float>? = null
    private val beast = com.uruj.starripper.sim.Serpent(3, 0.4f, 0.12f)
    fun tail(i: Int, l: Look) { tails += Triple(l, cx(i), cy(i)) }

    fun draw(dt: Float) {
        t += dt
        for (h in s.pack.all) { h.look = 2.9f + 0.35f * sin(t * 0.7f); h.ready = 0.5f + 0.5f * sin(t * 1.3f) }
        coil?.let { (x, y) -> beast.ready = 0.45f + 0.45f * sin(t * 1.3f); beast.lag = 0.1f          // it swims a lying eight
            s.trail.stage(beast) { ago -> val q = t * 1.5f - ago * 4.6f; x + 3.9f * sin(q) to y + 2.1f * sin(2f * q) } }
        for (o in s.stars) {
            o.age += dt
            if (o.ghost) { o.ghostClock = (o.ghostClock + dt) % Tuning.GHOST_ROUND }
            if (o.orbit > 0f) { o.phase += o.turn * dt; o.x = o.cx + cos(o.phase) * o.orbit; o.y = o.cy + sin(o.phase) * o.orbit }
            if (o.beams) { o.beamClock = (o.beamClock + dt) % o.beamPeriod; o.beamAngle += o.turn * dt * 0.5f }
            if (o.breathes) o.breath += dt
            if (o.fuse < 90f && !o.golden) { o.fuse -= dt * 0.55f; if (o.fuse < 0.05f) o.fuse = 1.7f }
            if (o.plates) o.plateAngle = Sim.wrap(o.plateAngle + o.plateTurn * dt)
            if (o.kind == Kind.COMET) o.tearAngle = 0f
        }
        r.small(light, bent, film, bloom, s, t, cols * cw * 0.5f, rows * ch * 0.5f, cols * cw * 0.5f, rows * ch * 0.5f, hole, hoops, tails, cw)
    }

    override fun dispose() { light.dispose(); bent.dispose(); film.dispose(); bloom.dispose() }
}
