package com.uruj.starripper

import com.badlogic.gdx.utils.Align
import com.uruj.starripper.gfx.Renderer
import com.uruj.starripper.meta.Ledger
import com.uruj.starripper.sim.Beyond
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Galaxy
import com.uruj.starripper.sim.Heat
import com.uruj.starripper.sim.Setup
import com.uruj.starripper.ui.Ui
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The journey as a picture: six galaxies and what lies behind them. A whole page in the menu, a small strip between two galaxies. */
class Chart(private val save: Save, private val ledger: Ledger) {
    private val n = Galaxies.all.size
    /** The galaxy a finger picked on the page. */
    var pick = -1
    private var t = 0f

    private fun galaxy(ui: Ui, r: Renderer, i: Int, x: Float, y: Float, d: Float, lit: Float) { ui.flush(); r.galaxy(x - d / 2, y - d / 2, d, Galaxies.all[i], lit, 0.13f + 0.147f * i, t) }

    /** Dots along the way from one place to the next. [part] of them are bright. */
    private fun way(ui: Ui, x0: Float, y0: Float, x1: Float, y1: Float, bow: Float, part: Float, steps: Int, z: Float) {
        for (k in 0 until steps) {
            val q = (k + 0.5f) / steps; val b = sin(q * PI.toFloat()) * bow; val on = q <= part
            val x = x0 + (x1 - x0) * q + b; val y = y0 + (y1 - y0) * q; val s = if (on) z * 1.25f else z
            ui.panel(x - s / 2, y - s / 2, s, s, s, if (on) 1f else 0.42f, if (on) 0.70f else 0.38f, if (on) 0.36f else 0.62f, if (on) 1f else 0.8f, 1f, 0.6f, 0.3f, if (on) 0.8f else 0f, 0f, if (on) 7f * ui.u else 0f)
        }
    }

    /** The end of the map: a gate of light. */
    private fun gate(ui: Ui, x: Float, y: Float, d: Float, done: Boolean) {
        val beat = 0.5f + 0.5f * sin(t * 2.2f)
        for (k in 0..2) { val s = d * (0.52f + 0.24f * k); ui.panel(x - s / 2, y - s / 2, s, s, s, 0f, 0f, 0f, 0f, if (done) 1f else 0.55f, if (done) 0.85f else 0.52f, if (done) 0.50f else 0.80f, (if (done) 0.95f else 0.75f) - 0.24f * k, (4f - k) * ui.u, if (done) (12f + 10f * beat) * ui.u else 0f) }
        val s = d * 0.26f; ui.panel(x - s / 2, y - s / 2, s, s, s, if (done) 1f else 0.45f, if (done) 0.93f else 0.42f, if (done) 0.78f else 0.68f, 1f, 1f, 0.8f, 0.5f, if (done) 1f else 0f, 0f, if (done) 26f * ui.u else 0f)
    }

    // ---------------------------------------------------------------- between two galaxies

    /** [at] is the galaxy you are about to enter, [move] runs from 0 to 1 while you get there. */
    fun strip(ui: Ui, r: Renderer, real: Float, y: Float, at: Int, move: Float, a: Float) {
        t += real
        val u = ui.u; val w = ui.w; val here = at % n; val lap = at / n; val far = max(ledger.reached, at)
        val m = 74f * u; val step = (w - 2 * m) / n; val e = move.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        for (i in 0 until n) {
            val x0 = m + i * step; val x1 = x0 + step
            val part = if (i < here - 1 || (i == here - 1 && e >= 1f)) 1f else if (i == here - 1) e else 0f
            way(ui, x0 + step * 0.36f, y, x1 - step * 0.36f, y, 0f, part, 3, 8f * u)
        }
        for (i in 0 until n) { val on = i <= here; galaxy(ui, r, i, m + i * step, y, step * (if (i == here) 0.88f + 0.14f * e else 0.66f), if (on) (if (i == here) 0.25f + 0.75f * e else 0.85f) else 0.12f) }
        gate(ui, m + n * step, y, step * 0.42f, ledger.finishes > 0)
        // you
        val px = m + (if (here == 0) 0f else here - 1 + e) * step; val z = 17f * u
        ui.panel(px - z / 2, y - z / 2 - step * 0.52f, z, z, z, 1f, 0.97f, 0.9f, a, 1f, 0.6f, 0.3f, a, 0f, 16f * u)
        val words = if (lap > 0) "Behind the map.  Galaxy ${at + 1} of a journey without end" else if (at >= far) "Galaxy ${here + 1} of $n.  The furthest you have ever been" else "Galaxy ${here + 1} of $n.  Your furthest: ${Galaxies.label(far)}"
        ui.center(words, ui.small, y - step * 0.52f - 34f * u, 0.93f, 0.90f, 1f, a, min(0.95f, (w - 60f * u) / (ui.width(words, ui.small) + 1f)))
    }

    /** The row on the title: where you have been, in six dots. */
    fun row(ui: Ui, x: Float, y: Float, step: Float) {
        val far = min(ledger.reached, n)
        for (i in 0..n) {
            val on = i <= far; val end = i == n; val z = (if (end) 24f else 19f) * ui.u; val c = if (end) null else Galaxies.all[i].giant; val done = ledger.finishes > 0
            if (i < n) ui.panel(x + i * step + 13f * ui.u, y - 1.5f * ui.u, step - 26f * ui.u, 3f * ui.u, 2f, 0.75f, 0.70f, 0.95f, if (i < far) 0.9f else 0.30f)
            val lit = if (end) done else on
            ui.panel(x + i * step - z / 2, y - z / 2, z, z, z, if (lit) (c?.r ?: 1f) * 0.8f + 0.2f else 0.08f, if (lit) (c?.g ?: 0.85f) * 0.8f + 0.2f else 0.06f, if (lit) (c?.b ?: 0.55f) * 0.8f + 0.2f else 0.15f, 1f, 0.75f, 0.70f, 0.95f, if (lit) 0.9f else 0.55f, 2f * ui.u, if (lit) 9f * ui.u else 0f)
        }
    }

    // ---------------------------------------------------------------- the page

    /** What lies behind the gate, for its panel: new colours on every visit. */
    private val veiled = Beyond.sky(0, System.nanoTime()).let { g -> Galaxy("BEHIND THE MAP", "Two dangers in one sky, and never the same twice", g.deep, g.gasA, g.gasB, g.hot, 0f, g.stars, g.giant, 1, 1, 0f, 0f, 0f) }
    /** Returns the galaxy to start in, -2 to close, or -1 for nothing. */
    fun page(ui: Ui, r: Renderer, real: Float, click: () -> Unit): Int {
        t += real
        val behind = ledger.reached >= n
        val u = ui.u; val w = ui.w; val far = ledger.reached; val top = ui.top - 100f * u
        if (pick < 0) pick = min(far, n - 1)
        ui.center("THE JOURNEY", ui.huge, ui.top - 4f * u, 1f, 0.95f, 0.88f, 1f, 0.8f)
        // the panel at the bottom says everything about the place you picked
        val m = 36f * u; val pw = w - 2 * m; val foot = ui.bottom + 140f * u; val open = ledger.hardOpen; val ph = (if (open) 520f else 470f) * u
        val low = foot + ph + 104f * u; val high = top - 66f * u; val step = (high - low) / n; val size = min(step * 1.42f, 300f * u)
        fun px(i: Int): Float = w * (if (i % 2 == 0) 0.255f else 0.745f)
        fun py(i: Int): Float = low + i * step
        for (i in 0 until n) { val last = i == n - 1; val x1 = if (last) w / 2 else px(i + 1); val part = if (i < min(far, n)) 1f else 0f
            val dx = x1 - px(i); val dy = step; val l = kotlin.math.hypot(dx, dy); val cut = size * 0.36f / l; val cut2 = (if (last) 60f * u else size * 0.36f) / l
            way(ui, px(i) + dx * cut, py(i) + dy * cut, x1 - dx * cut2, py(i) + dy * (1f - cut2), (if (i % 2 == 0) -1 else 1) * 26f * u, part, max(3, (l * (1f - cut - cut2) / (30f * u)).toInt()), if (step < 200f * u) 4.5f * u else 8f * u) }
        for (i in 0 until n) {
            val yes = i <= far; val on = pick == i; val x = px(i); val y = py(i)
            if (on) { val z = size * (0.92f + 0.02f * sin(t * 3f)); ui.panel(x - z / 2, y - z / 2, z, z, z, 0.12f, 0.08f, 0.24f, 0.55f, 1f, 0.70f, 0.36f, 1f, 4f * u, 16f * u) }
            galaxy(ui, r, i, x, y, size * (if (on) 1.0f else 0.90f), if (yes) 1f else 0.10f)
            val left = i % 2 == 0; val tx = if (left) x + size * 0.50f else m; val tw = if (left) w - m - tx else x - size * 0.50f - m; val al = if (left) Align.left else Align.right
            val name = if (i <= far + 1) Galaxies.all[i].name else "UNKNOWN"
            ui.text("${i + 1}   $name", ui.mid, tx, y + 40f * u, tw, al, if (yes) 1f else 0.66f, if (yes) 0.93f else 0.62f, if (yes) 0.84f else 0.84f, 1f, min(0.96f, tw / (ui.width("${i + 1}   $name", ui.mid) + 1f)))
            val note = if (i < far) "Its giant is beaten" else if (i == far) "Your furthest so far" else if (i == far + 1) "Next" else "Not reached yet"
            ui.text(note, ui.small, tx, y - 10f * u, tw, al, if (i == far) 1f else if (yes) 0.62f else 0.60f, if (i == far) 0.75f else if (yes) 0.90f else 0.56f, if (i == far) 0.42f else if (yes) 0.75f else 0.78f, 1f, 0.88f)
            if (ui.hit("galaxy ${i + 1}", if (left) x - size / 2 else tx, y - step * 0.46f, tw + size, step * 0.92f)) { if (yes) { if (pick != i) { pick = i; click() } } }
        }
        gate(ui, w / 2, high, 118f * u, ledger.finishes > 0)
        ui.text("THE END OF THE MAP", ui.mid, w / 2 + 84f * u, high + 40f * u, w / 2 - 84f * u - m, Align.left, if (ledger.finishes > 0) 1f else 0.72f, if (ledger.finishes > 0) 0.88f else 0.68f, if (ledger.finishes > 0) 0.62f else 0.90f, 1f, 0.74f)
        ui.text(if (pick != n && behind) "Tap to start behind it" else if (ledger.finishes > 0) "Reached " + (if (ledger.finishes == 1) "once" else "${ledger.finishes} times") else "Opens hard mode", ui.small, w / 2 + 84f * u, high - 4f * u, w / 2 - 84f * u - m, Align.left, 0.62f, 0.90f, 0.78f, 1f, 0.88f)
        ui.para("Behind it no two journeys are alike", ui.small, m, high + 44f * u, w / 2 - 100f * u - m, 110f * u, 0.70f, 0.66f, 0.88f, 1f, 0.80f, Align.right)

        if (behind && ui.hit("behind the map", w / 2 - 70f * u, high - 66f * u, w / 2 + 34f * u, 140f * u) && pick != n) { pick = n; click() }
        if (pick == n) { val z = 178f * u; ui.panel(w / 2 - z / 2, high - z / 2, z, z, z, 0f, 0f, 0f, 0f, 1f, 0.70f, 0.36f, 1f, 4f * u, 16f * u) }

        val g = if (pick == n) veiled else Galaxies.all[pick]; val c = g.hot
        ui.panel(m, foot, pw, ph, 44f * u, 0.04f + g.gasA.r * 0.18f, 0.03f + g.gasA.g * 0.18f, 0.09f + g.gasA.b * 0.18f, 1f, c.r * 0.7f + 0.3f, c.g * 0.7f + 0.3f, c.b * 0.7f + 0.3f, 1f, 3f * u, 16f * u, 0.3f)
        var y = foot + ph - 30f * u; val ix = m + 40f * u; val iw = pw - 80f * u
        ui.text(g.name, ui.big, ix, y, iw, Align.left, 1f, 0.95f, 0.88f); y -= 74f * u
        val about = if (g.danger.isEmpty()) "Where every journey begins. Danger comes step by step." else g.danger
        ui.text(about, ui.small, ix, y, iw, Align.left, 0.95f, 0.93f, 1f, 1f, min(1f, iw / (ui.width(about, ui.small) + 1f))); y -= 48f * u
        val danger = Heat.start(pick, open && save.hard).toInt(); val gifts = Setup.gifts(pick)
        val what = if (pick == 0) "The whole journey. Danger starts at $danger" else "You skip " + (if (pick == 1) "1 giant" else "$pick giants") + ", so you pick " + (if (gifts == 1) "1 power" else "$gifts powers") + " first. Danger starts at $danger"
        ui.para(what, ui.small, ix, y, iw, 84f * u, 1f, 0.82f, 0.55f); y -= 96f * u
        if (open) { if (ui.toggle("Hard mode", "Danger starts higher, points count twice", save.hard, ix - 10f * u, y - 98f * u, iw + 20f * u, 104f * u)) { save.hard = !save.hard; click() }; y -= 112f * u }
        else { ui.text("Reach the end of the map to open hard mode", ui.small, ix, y, iw, Align.left, 0.70f, 0.66f, 0.88f, 1f, 0.86f); y -= 40f * u }
        if (ui.primary("START HERE", w / 2 - 300f * u, foot + 24f * u, 600f * u, 128f * u, 0.5f + 0.5f * sin(t * 3.2f))) return pick
        if (ui.secondary("Back", w / 2 - 230f * u, ui.bottom + 6f * u, 460f * u, 108f * u)) return -2
        return -1
    }
}
