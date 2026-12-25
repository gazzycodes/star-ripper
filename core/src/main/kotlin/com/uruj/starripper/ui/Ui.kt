package com.uruj.starripper.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Disposable
import com.uruj.starripper.gfx.Gl
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Text, panels and buttons. Every button is filled or outlined and has a word or a clear icon, so it always looks like one. */
class Ui : Disposable {
    var w = 1f; var h = 1f; var u = 1f; var top = 0f; var bottom = 0f
    lateinit var title: BitmapFont; lateinit var huge: BitmapFont; lateinit var big: BitmapFont; lateinit var mid: BitmapFont; lateinit var small: BitmapFont
    /** For dark words on bright buttons: no edge, or it looks smudged. */
    lateinit var ink: BitmapFont
    private val shader = Gl.shader("sprite", "sprite")
    val batch = SpriteBatch(600, shader)
    private val panels = Gl.shader("panel", "panel")
    private val F = 18; private val MAX = 420
    private val v = FloatArray(MAX * 4 * F); private var n = 0
    private val mesh = Mesh(false, MAX * 4, MAX * 6, Gl.attr(2, "a_pos"), Gl.attr(4, "a_box"), Gl.attr(4, "a_fill"), Gl.attr(4, "a_line"), Gl.attr(4, "a_style")).apply {
        val ix = ShortArray(MAX * 6); for (i in 0 until MAX) { val q = i * 4; intArrayOf(q, q + 1, q + 2, q + 2, q + 3, q).forEachIndexed { k, j -> ix[i * 6 + k] = j.toShort() } }; setIndices(ix)
    }
    private class Label(var text: String, var font: BitmapFont, var x: Float, var y: Float, var width: Float, var align: Int, val c: Color, var scale: Float) { var wrap = false }
    private val labels = ArrayList<Label>(); private var used = 0
    private val layout = GlyphLayout()

    // touches this frame
    var downX = -1f; var downY = -1f; var tapX = -1f; var tapY = -1f; private var pressX = -1f; private var pressY = -1f
    private class Hit(val x: Float, val y: Float, val w: Float, val h: Float, val name: String)
    private val hits = ArrayList<Hit>(); private var lastHits = ArrayList<Hit>()

    fun resize(width: Int, height: Int, insetTop: Int, insetBottom: Int) {
        w = width.toFloat(); h = height.toFloat(); u = min(w / 1080f, h / 1900f)
        top = h - insetTop - 34f * u; bottom = insetBottom + 34f * u
        if (this::title.isInitialized) listOf(title, huge, big, mid, small, ink).forEach { it.dispose() }
        val b = FreeTypeFontGenerator(Gdx.files.internal("fonts/bold.ttf")); val t = FreeTypeFontGenerator(Gdx.files.internal("fonts/text.ttf"))
        fun f(g: FreeTypeFontGenerator, size: Float, edge: Float) = g.generateFont(FreeTypeFontGenerator.FreeTypeFontParameter().apply {
            this.size = (size * u).toInt().coerceAtLeast(8); characters = " !\"#%&'()*+,-./0123456789:;<=>?ABCDEFGHIJKLMNOPQRSTUVWXYZ[]abcdefghijklmnopqrstuvwxyz·×"
            minFilter = Texture.TextureFilter.Linear; magFilter = Texture.TextureFilter.Linear
            borderWidth = edge * u; borderColor = Color(0.01f, 0.0f, 0.04f, 0.45f); borderGamma = 1.2f
        }).apply { setUseIntegerPositions(false) }
        title = f(b, 148f, 3f); huge = f(b, 92f, 4f); big = f(b, 54f, 3.5f); mid = f(b, 37f, 2.5f); small = f(t, 30f, 2.5f); ink = f(b, 54f, 0f)
        b.dispose(); t.dispose()
    }

    fun begin() { n = 0; used = 0; lastHits = ArrayList(hits); hits.clear() }

    /** True if a finger landing here belongs to a button and not to the game. */
    /** The button under a finger, if there is one. */
    fun nameAt(x: Float, y: Float): String? = hits.lastOrNull { x in it.x..(it.x + it.w) && y in it.y..(it.y + it.h) }?.name
    /** Hears the name of every button that was pressed. */
    var heard: ((String) -> Unit)? = null
    fun covers(x: Float, y: Float) = hits.any { x in it.x..(it.x + it.w) && y in it.y..(it.y + it.h) }
    /** Middle of the button whose name starts with [word], if it is on screen. For tests. */
    fun find(word: String): Pair<Float, Float>? = hits.lastOrNull { it.name.startsWith(word) }?.let { it.x + it.w / 2 to it.y + it.h / 2 }
    private var mapped = 0
    /** Where every button is, once after each change. Lets a test on a phone press them by name. */
    fun map(): String? {
        var k = hits.size; for (i in hits.indices) k = k * 31 + hits[i].name.hashCode() + hits[i].y.toInt()
        if (k == mapped) return null
        mapped = k; return hits.joinToString(";") { "${it.name.replace(' ', '_')}=${(it.x + it.w / 2).toInt()},${(h - it.y - it.h / 2).toInt()}" }
    }
    fun touchDown(x: Float, y: Float) { pressX = x; pressY = y; downX = x; downY = y }
    fun touchUp(x: Float, y: Float) { tapX = x; tapY = y; downX = -1f }
    fun endTouches() { tapX = -1f; tapY = -1f }

    fun panel(x: Float, y: Float, pw: Float, ph: Float, corner: Float, fr: Float, fg: Float, fb: Float, fa: Float,
              lr: Float = 0f, lg: Float = 0f, lb: Float = 0f, la: Float = 0f, line: Float = 0f, glow: Float = 0f, shine: Float = 0f, rot: Float = 0f) {
        if (n + 4 * F > v.size) return
        val hw = pw / 2; val hh = ph / 2; val cx = x + hw; val cy = y + hh; val m = 2f + glow
        val c = cos(rot); val s = sin(rot)
        for (k in 0 until 4) {
            val lx = (hw + m) * (if (k == 0 || k == 3) -1 else 1); val ly = (hh + m) * (if (k < 2) -1 else 1)
            v[n] = cx + lx * c - ly * s; v[n + 1] = cy + lx * s + ly * c; v[n + 2] = lx; v[n + 3] = ly; v[n + 4] = hw; v[n + 5] = hh
            v[n + 6] = fr; v[n + 7] = fg; v[n + 8] = fb; v[n + 9] = fa; v[n + 10] = lr; v[n + 11] = lg; v[n + 12] = lb; v[n + 13] = la
            v[n + 14] = min(corner, min(hw, hh)); v[n + 15] = line; v[n + 16] = glow; v[n + 17] = shine; n += F
        }
    }

    fun text(t: String, f: BitmapFont, x: Float, y: Float, width: Float, align: Int, r: Float, g: Float, b: Float, a: Float = 1f, scale: Float = 1f, wrap: Boolean = false) {
        if (a <= 0.01f) return
        val l = if (used < labels.size) labels[used] else Label("", f, 0f, 0f, 0f, 0, Color(), 1f).also { labels += it }
        used++
        l.text = t; l.font = f; l.x = x; l.y = y; l.width = width; l.align = align; l.c.set(r, g, b, a.coerceAtMost(1f)); l.scale = scale; l.wrap = wrap
    }
    fun center(t: String, f: BitmapFont, y: Float, r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f, scale: Float = 1f) = text(t, f, 0f, y, w, Align.center, r, g, b, a, scale)
    fun width(t: String, f: BitmapFont): Float { layout.setText(f, t); return layout.width }
    /** How tall a text gets when it is folded into [bw]. */
    fun tall(t: String, f: BitmapFont, bw: Float, scale: Float): Float { f.data.setScale(scale); layout.setText(f, t, Color.WHITE, bw, Align.left, true); f.data.setScale(1f); return layout.height }
    /** Folded text, a little smaller when it would not fit into [bh]. */
    fun para(t: String, f: BitmapFont, x: Float, y: Float, bw: Float, bh: Float, r: Float, g: Float, b: Float, a: Float = 1f, scale: Float = 1f, align: Int = Align.left) {
        var k = scale; while (k > scale * 0.68f && tall(t, f, bw, k) > bh) k *= 0.95f
        text(t, f, x, y, bw, align, r, g, b, a, k, true)
    }
    /** A piece of a texture, drawn at once, over what was queued before. */
    fun picture(t: Texture, x: Float, y: Float, pw: Float, ph: Float, u0: Float, v0: Float, u1: Float, v1: Float, k: Float = 1f) {
        flush(); Gl.premultiplied()
        batch.projectionMatrix.setToOrtho2D(0f, 0f, w, h); batch.begin(); batch.setColor(k, k, k, 1f); batch.draw(t, x, y, pw, ph, u0, v0, u1, v1); batch.setColor(1f, 1f, 1f, 1f); batch.end()
    }
    fun bar(x: Float, y: Float, bw: Float, bh: Float, part: Float, r: Float, g: Float, b: Float, a: Float = 1f) {
        panel(x, y, bw, bh, bh, 0.04f, 0.02f, 0.09f, 0.9f * a, 1f, 1f, 1f, 0.30f * a, 2f * u)
        if (part > 0.01f) panel(x, y, maxOf(bh, bw * part.coerceIn(0f, 1f)), bh, bh, r, g, b, a, r, g, b, a, 0f, 10f * u, 0.8f)
    }
    /** One of a row of choices, the chosen one filled. */
    fun tab(t: String, on: Boolean, x: Float, y: Float, bw: Float, bh: Float): Boolean {
        val p = pressed(x, y, bw, bh)
        if (on) panel(x, y, bw, bh, bh, 1f, 0.45f, 0.12f, 1f, 1f, 0.62f, 0.30f, 1f, 2f * u, 10f * u, 0.6f) else panel(x, y, bw, bh, bh, if (p) 0.30f else 0.10f, if (p) 0.24f else 0.07f, if (p) 0.50f else 0.20f, 0.95f, 0.72f, 0.66f, 1f, 0.8f, 3f * u, 0f, 0.5f)
        val k = min(1f, (bw - 24f * u) / (width(t, small) + 1f))
        text(t, small, x, y + bh / 2 + small.capHeight * k / 2, bw, Align.center, if (on) 1f else 0.95f, if (on) 0.98f else 0.93f, if (on) 0.92f else 1f, 1f, k)
        return hit(t, x, y, bw, bh, 6f * u)
    }
    /** A little light that says: something new in here. */
    fun dot(x: Float, y: Float, beat: Float) = panel(x - 13f * u, y - 13f * u, 26f * u, 26f * u, 26f * u, 1f, 0.30f, 0.20f, 1f, 1f, 0.8f, 0.7f, 1f, 2f * u, (8f + 10f * beat) * u)

    /** A sign for each power, drawn from bars and rings. */
    fun sign(p: com.uruj.starripper.sim.Power, cx: Float, cy: Float, s: Float, r: Float, g: Float, b: Float, a: Float = 1f) {
        fun ring(x: Float, y: Float, d: Float, t: Float, k: Float = 1f) = panel(cx + (x - d / 2) * s, cy + (y - d / 2) * s, d * s, d * s, d * s, 0f, 0f, 0f, 0f, r, g, b, a * k, t * s)
        fun dot(x: Float, y: Float, d: Float, k: Float = 1f) = panel(cx + (x - d / 2) * s, cy + (y - d / 2) * s, d * s, d * s, d * s, r, g, b, a * k)
        fun rod(x: Float, y: Float, l: Float, t: Float, rot: Float, k: Float = 1f) = panel(cx + (x - l / 2) * s, cy + (y - t / 2) * s, l * s, t * s, t * s, r, g, b, a * k, rot = rot)
        when (p) {
            com.uruj.starripper.sim.Power.MAW -> { rod(0.02f, 0.17f, 0.62f, 0.12f, 0.55f); rod(0.02f, -0.17f, 0.62f, 0.12f, -0.55f); dot(0.34f, 0f, 0.20f) }
            com.uruj.starripper.sim.Power.REACH -> { dot(-0.32f, 0f, 0.20f); rod(0f, 0f, 0.46f, 0.07f, 0f, 0.8f); ring(0.30f, 0f, 0.32f, 0.07f) }
            com.uruj.starripper.sim.Power.CORE -> { panel(cx - 0.28f * s, cy - 0.28f * s, 0.56f * s, 0.56f * s, 0.10f * s, 0f, 0f, 0f, 0f, r, g, b, a, 0.09f * s, rot = 0.785f); dot(0f, 0f, 0.26f) }
            com.uruj.starripper.sim.Power.FANG -> { rod(-0.10f, 0.20f, 0.62f, 0.10f, 0.5f); rod(0.02f, 0f, 0.72f, 0.12f, 0.5f); rod(0.12f, -0.20f, 0.50f, 0.10f, 0.5f) }
            com.uruj.starripper.sim.Power.CALM -> { ring(0f, 0f, 0.74f, 0.08f); rod(0f, 0.10f, 0.08f, 0.26f, 0f); rod(0.09f, 0f, 0.22f, 0.08f, 0f) }
            com.uruj.starripper.sim.Power.BLAST -> { dot(0f, 0f, 0.24f); for (i in 0..5) { val q = i * 1.0472f; rod(cos(q) * 0.31f, sin(q) * 0.31f, 0.20f, 0.08f, q) } }
            com.uruj.starripper.sim.Power.SENSE -> { ring(0f, 0f, 0.80f, 0.06f, 0.7f); ring(0f, 0f, 0.48f, 0.08f); dot(0f, 0f, 0.16f) }
            com.uruj.starripper.sim.Power.SPARE -> { ring(0f, 0f, 0.80f, 0.07f); rod(0f, 0f, 0.40f, 0.12f, 0f); rod(0f, 0f, 0.12f, 0.40f, 0f) }
            com.uruj.starripper.sim.Power.FOCUS -> { ring(0f, 0f, 0.52f, 0.07f); dot(0f, 0f, 0.12f); for (i in 0..3) { val q = i * 1.5708f; rod(cos(q) * 0.37f, sin(q) * 0.37f, 0.18f, 0.07f, q) } }
            com.uruj.starripper.sim.Power.LINKS -> { ring(-0.20f, 0f, 0.44f, 0.09f); ring(0.20f, 0f, 0.44f, 0.09f) }
            com.uruj.starripper.sim.Power.ECHO -> { dot(-0.26f, 0f, 0.20f); ring(-0.12f, 0f, 0.48f, 0.06f, 0.9f); ring(0.02f, 0f, 0.76f, 0.05f, 0.6f) }
            com.uruj.starripper.sim.Power.COLD -> for (i in 0..2) { val q = i * 1.0472f + 0.5236f; rod(0f, 0f, 0.78f, 0.08f, q); dot(cos(q) * 0.30f, sin(q) * 0.30f, 0.15f); dot(-cos(q) * 0.30f, -sin(q) * 0.30f, 0.15f) }
            com.uruj.starripper.sim.Power.BANE -> { ring(-0.06f, -0.06f, 0.62f, 0.10f, 0.75f); rod(0.08f, 0.08f, 0.84f, 0.11f, 0.785f) }
            com.uruj.starripper.sim.Power.SHELL -> { panel(cx - 0.36f * s, cy - 0.36f * s, 0.72f * s, 0.72f * s, 0.20f * s, 0f, 0f, 0f, 0f, r, g, b, a, 0.07f * s); ring(0f, 0f, 0.40f, 0.09f) }
        }
    }

    fun hit(name: String, x: Float, y: Float, bw: Float, bh: Float, pad: Float = 14f * u): Boolean {
        val a = x - pad; val b = y - pad; val c = bw + pad * 2; val d = bh + pad * 2
        hits += Hit(a, b, c, d, name)
        fun inside(px: Float, py: Float) = px in a..(a + c) && py in b..(b + d)
        val yes = tapX >= 0 && inside(tapX, tapY) && inside(pressX, pressY)
        if (yes) heard?.invoke(name)
        return yes
    }
    fun pressed(x: Float, y: Float, bw: Float, bh: Float) = downX >= 0 && downX in x..(x + bw) && downY in y..(y + bh)

    /** The one big action on a screen. */
    fun primary(t: String, x: Float, y: Float, bw: Float, bh: Float, beat: Float = 0f): Boolean {
        val p = pressed(x, y, bw, bh); val k = (if (p) -6f else 5f * beat) * u
        panel(x - k, y - k * 0.6f, bw + 2 * k, bh + 1.2f * k, bh, 1f, 0.45f, 0.12f, 1f, 1f, 0.62f, 0.30f, 1f, 3f * u, (34f + 22f * beat) * u, if (p) -0.3f else 1f)
        text(t, ink, x, y + bh / 2 + ink.capHeight / 2, bw, Align.center, 0.13f, 0.03f, 0.05f)
        return hit(t, x, y, bw, bh)
    }
    /** Everything else you can press: a solid dark pill with a bright outline. */
    fun secondary(t: String, x: Float, y: Float, bw: Float, bh: Float, f: BitmapFont = mid): Boolean {
        val p = pressed(x, y, bw, bh)
        panel(x, y, bw, bh, bh, if (p) 0.30f else 0.10f, if (p) 0.24f else 0.07f, if (p) 0.50f else 0.20f, 0.90f, 0.72f, 0.66f, 1f, 0.95f, 3f * u, 0f, 0.5f)
        text(t, f, x, y + bh / 2 + f.capHeight / 2, bw, Align.center, 0.95f, 0.93f, 1f)
        return hit(t, x, y, bw, bh)
    }
    /** A small bright pill inside a card. */
    fun small(t: String, name: String, x: Float, y: Float, bw: Float, bh: Float, done: Boolean): Boolean {
        val p = pressed(x, y, bw, bh)
        if (done) panel(x, y, bw, bh, bh, if (p) 0.20f else 0.05f, if (p) 0.40f else 0.16f, if (p) 0.30f else 0.12f, 1f, 0.55f, 1f, 0.75f, 1f, 3f * u) else panel(x, y, bw, bh, bh, 1f, 0.45f, 0.12f, 1f, 1f, 0.66f, 0.36f, 1f, 2f * u, 10f * u, if (p) -0.3f else 0.8f)
        val f = if (done) small else ink; val k = min(if (done) 0.86f else 0.66f, (bw - 26f * u) / (width(t, f) + 1f))
        text(t, f, x, y + bh / 2 + f.capHeight * k / 2, bw, Align.center, if (done) 0.65f else 0.13f, if (done) 1f else 0.03f, if (done) 0.80f else 0.05f, 1f, k)
        return hit(name, x, y, bw, bh, 8f * u)
    }
    /** A big card with a name, a line and its own button. The whole card takes the press. */
    fun card(t: String, line: String, tag: String, x: Float, y: Float, bw: Float, bh: Float, r: Float, g: Float, b: Float, a: Float, beat: Float, power: com.uruj.starripper.sim.Power? = null): Boolean {
        val p = pressed(x, y, bw, bh)
        panel(x, y, bw, bh, 44f * u, if (p) 0.24f else 0.085f, if (p) 0.18f else 0.055f, if (p) 0.40f else 0.17f, 0.96f * a, r, g, b, a, 4f * u, (16f + 14f * beat) * u, 0.4f)
        text(t, big, x + 44f * u, y + bh - 46f * u, bw, Align.left, r * 0.6f + 0.4f, g * 0.6f + 0.4f, b * 0.6f + 0.4f, a)
        if (tag.isNotEmpty()) text(tag, small, x, y + bh - 52f * u, bw - 44f * u, Align.right, 0.80f, 0.77f, 0.95f, a, 0.85f)
        val fit = min(1f, (bw - 88f * u) / (width(line, small) + 1f))
        text(line, small, x + 44f * u, y + bh - 122f * u, bw, Align.left, 0.93f, 0.92f, 1f, a, fit)
        if (power != null) sign(power, x + 100f * u, y + 72f * u, 96f * u, r * 0.6f + 0.4f, g * 0.6f + 0.4f, b * 0.6f + 0.4f, a)
        val tw = 250f * u; val th = 80f * u; val tx = x + bw - tw - 36f * u; val ty = y + 30f * u
        panel(tx, ty, tw, th, th, r, g, b, a, 1f, 1f, 1f, 0.55f * a, 2f * u, 0f, 1f)
        text("TAKE", ink, tx, ty + th / 2 + ink.capHeight * 0.75f / 2, tw, Align.center, 0.06f, 0.02f, 0.08f, a, 0.75f)
        return hit(t, x, y, bw, bh, 4f * u)
    }
    fun forgetTouch() { pressX = -1f; pressY = -1f; downX = -1f; tapX = -1f }
    fun round(x: Float, y: Float, d: Float, icon: Int): Boolean {
        val p = pressed(x, y, d, d)
        panel(x, y, d, d, d, if (p) 0.30f else 0.10f, if (p) 0.24f else 0.07f, if (p) 0.50f else 0.20f, 0.82f, 0.72f, 0.66f, 1f, 0.95f, 3f * u, 0f, 0.5f)
        val cx = x + d / 2; val cy = y + d / 2
        fun bar(bx: Float, by: Float, bw: Float, bh: Float) = panel(cx + bx * d - bw * d / 2, cy + by * d - bh * d / 2, bw * d, bh * d, d, 0.97f, 0.95f, 1f, 1f)
        when (icon) {
            0 -> { bar(-0.11f, 0f, 0.10f, 0.36f); bar(0.11f, 0f, 0.10f, 0.36f) }                       // pause
            2 -> { panel(cx - 0.17f * d, cy + 0.02f * d, 0.34f * d, 0.085f * d, d, 0.97f, 0.95f, 1f, 1f, rot = 0.785f); panel(cx - 0.17f * d, cy - 0.105f * d, 0.34f * d, 0.085f * d, d, 0.97f, 0.95f, 1f, 1f, rot = -0.785f) }      // back
            3 -> { panel(cx - 0.17f * d, cy + 0.02f * d, 0.34f * d, 0.085f * d, d, 0.97f, 0.95f, 1f, 1f, rot = -0.785f); panel(cx - 0.17f * d, cy - 0.105f * d, 0.34f * d, 0.085f * d, d, 0.97f, 0.95f, 1f, 1f, rot = 0.785f) }      // on
            1 -> for (i in -1..1) { bar(0f, i * 0.155f, 0.46f, 0.045f); bar(if (i == 0) 0.10f else -0.09f, i * 0.155f, 0.125f, 0.125f) }   // sliders
        }
        return hit(when (icon) { 0 -> "pause"; 1 -> "settings"; 2 -> "previous"; else -> "next" }, x, y, d, d)
    }
    /** A small button on top of a picture. */
    fun pill(t: String, x: Float, y: Float, bw: Float, bh: Float, on: Boolean): Boolean {
        panel(x, y, bw, bh, bh, 0.05f, 0.03f, 0.10f, 0.86f, if (on) 0.45f else 1f, if (on) 1f else 0.72f, if (on) 0.70f else 0.45f, 0.95f, 2.5f * u)
        text(t, small, x, y + bh / 2 + small.capHeight * 0.86f / 2, bw, Align.center, if (on) 0.70f else 1f, if (on) 1f else 0.90f, if (on) 0.84f else 0.78f, 1f, 0.86f)
        return hit(t, x, y, bw, bh, 8f * u)
    }
    fun toggle(t: String, note: String, on: Boolean, x: Float, y: Float, bw: Float, bh: Float): Boolean {
        val p = pressed(x, y, bw, bh)
        panel(x, y, bw, bh, 30f * u, if (p) 0.20f else 0.11f, if (p) 0.16f else 0.08f, if (p) 0.36f else 0.21f, 1f, 0.45f, 0.40f, 0.70f, 0.8f, 2f * u)
        text(t, mid, x + 34f * u, y + bh / 2 + (if (note.isEmpty()) mid.capHeight / 2 else mid.capHeight + 7f * u), bw, Align.left, 0.96f, 0.94f, 1f)
        if (note.isNotEmpty()) text(note, small, x + 34f * u, y + bh / 2 - 9f * u, bw, Align.left, 0.70f, 0.67f, 0.86f, 1f, 0.82f)
        val sw = 116f * u; val sh = 62f * u; val sx = x + bw - sw - 30f * u; val sy = y + (bh - sh) / 2
        if (on) panel(sx, sy, sw, sh, sh, 1f, 0.45f, 0.12f, 1f, 1f, 0.7f, 0.4f, 1f, 2f * u) else panel(sx, sy, sw, sh, sh, 0.05f, 0.04f, 0.11f, 1f, 0.55f, 0.50f, 0.78f, 1f, 3f * u)
        val k = sh - 14f * u
        panel(if (on) sx + sw - k - 7f * u else sx + 7f * u, sy + 7f * u, k, k, k, if (on) 1f else 0.70f, if (on) 0.97f else 0.66f, if (on) 0.92f else 0.88f, 1f)
        return hit(t, x, y, bw, bh, 2f * u)
    }

    /** Draws what is queued so far. Call again to put a new layer on top. */
    fun flush(toW: Float = w, toH: Float = h) {
        Gl.premultiplied()
        if (n > 0) {
            mesh.setVertices(v, 0, n)
            panels.bind(); panels.setUniformf("u_screen", toW, toH)
            mesh.render(panels, GL20.GL_TRIANGLES, 0, n / F / 4 * 6)
            n = 0
        }
        if (used > 0) {
            batch.projectionMatrix.setToOrtho2D(0f, 0f, toW, toH)
            batch.begin()
            for (i in 0 until used) {
                val l = labels[i]
                l.font.data.setScale(l.scale)
                l.font.color = l.c
                val lift = l.font.capHeight * 0f
                l.font.draw(batch, l.text, l.x, l.y + lift, l.width, l.align, l.wrap)
                l.font.data.setScale(1f)
            }
            batch.end()
            used = 0
        }
        Gdx.gl.glDisable(GL20.GL_BLEND)
    }

    override fun dispose() { listOf(title, huge, big, mid, small, ink).forEach { it.dispose() }; batch.dispose(); shader.dispose(); panels.dispose(); mesh.dispose() }
}
