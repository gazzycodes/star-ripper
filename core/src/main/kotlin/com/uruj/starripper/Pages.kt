package com.uruj.starripper

import com.badlogic.gdx.utils.Align
import com.uruj.starripper.gfx.Gallery
import com.uruj.starripper.gfx.Renderer
import com.uruj.starripper.meta.Entry
import com.uruj.starripper.meta.Guide
import com.uruj.starripper.meta.Board
import com.uruj.starripper.meta.Ledger
import com.uruj.starripper.meta.Look
import com.uruj.starripper.meta.Records
import com.uruj.starripper.meta.Shelf
import com.uruj.starripper.meta.Week
import com.uruj.starripper.meta.Progress
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Tutor
import com.uruj.starripper.ui.Ui
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The sheets over the game: guide, missions, tails, the daily sky. They only show and pick, the game does the rest. */
class Pages(private val save: Save, private val progress: Progress, val chart: Chart, private val records: Records, private val ledger: Ledger, private val shelf: com.uruj.starripper.meta.Shelf) {
    enum class Page { NONE, GUIDE, MISSIONS, TAILS, DAILY, MAP, RECORDS, FLIGHTS }

    var page = Page.NONE; private set
    private var tab = 0; private var at = 0
    private var gallery: Gallery? = null; private var shown = ""
    /** Pictures move while someone is looking, then rest to save the battery. */
    private var alive = 0f
    val moving get() = page != Page.NONE && page != Page.DAILY && page != Page.MISSIONS && page != Page.RECORDS && page != Page.FLIGHTS && alive < 20f

    /** Where a tap on the map wants to go. */
    var start = 0; private set

    fun open(p: Page) { page = p; chart.pick = -1; tab = 0; at = 0; alive = 0f; shown = ""; if (p != Page.NONE) save.opened = save.opened or (1 shl p.ordinal) }
    /** Opens the guide at one entry. */
    fun show(entry: Int) { open(Page.GUIDE); for (t in 0..3) { val i = Guide.list(t).indexOfFirst { it.id == entry }; if (i >= 0) { tab = t; at = i / lastPer; return } } }
    private var lastPer = 5
    fun close() { page = Page.NONE; gallery?.dispose(); gallery = null; shown = "" }
    fun touch() { alive = 0f }
    fun fresh(p: Page) = save.opened and (1 shl p.ordinal) == 0

    /** The words on one card, or a mystery. */
    fun known(e: Entry): Boolean = when {
        e.power != null -> e.power.rank <= progress.rank
        e.id >= 20 -> save.reached >= e.galaxy + 1 || save.seen shr e.id and 1L == 1L
        else -> e.galaxy == 0 || save.reached >= e.galaxy || save.seen shr e.id and 1L == 1L
    }

    /** Draws the open sheet. Returns a word when a button wants the game to do something. */
    fun draw(ui: Ui, r: Renderer, real: Float, wall: Float, click: () -> Unit): String {
        alive += real
        ui.flush()
        val u = ui.u; val w = ui.w
        ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.020f, 0.012f, 0.045f, 1f)
        val out = when (page) { Page.GUIDE -> guide(ui, r, real, click); Page.MISSIONS -> missions(ui, click); Page.TAILS -> tails(ui, r, real, click); Page.DAILY -> daily(ui, wall); Page.RECORDS -> marks(ui); Page.FLIGHTS -> flights(ui, click); Page.MAP -> when (val k = chart.page(ui, r, real, click)) { -2 -> { click(); "close" }; -1 -> ""; else -> { start = k; "start" } }; else -> "" }
        if (page != Page.DAILY && page != Page.MAP && ui.primary("DONE", w / 2 - 230f * u, ui.bottom + 6f * u, 460f * u, 118f * u)) { click(); return "close" }
        return out
    }

    private fun head(ui: Ui, t: String): Float { ui.center(t, ui.huge, ui.top - 4f * ui.u, 1f, 0.95f, 0.88f, 1f, 0.8f); return ui.top - 100f * ui.u }

    // ---------------------------------------------------------------- guide

    private fun guide(ui: Ui, r: Renderer, real: Float, click: () -> Unit): String {
        val u = ui.u; val w = ui.w; var y = head(ui, "GUIDE")
        if (tab < 3) { val n = Tutor.practice.keys.count { save.mastered shr it and 1L == 1L }; ui.text("$n / ${Tutor.practice.size} mastered", ui.small, 0f, ui.top - 26f * u, w - 40f * u, Align.right, 0.62f, 1f, 0.80f, 1f, 0.78f) }
        val m = 36f * u; val gap = 10f * u; val tw = (w - 2 * m - 4 * gap) / 5
        for (i in Guide.tabs.indices) if (ui.tab(Guide.tabs[i], tab == i, m + i * (tw + gap), y - 92f * u, tw, 88f * u) && tab != i) { tab = i; at = 0; click() }
        y -= 116f * u
        val all = Guide.list(tab); val foot = ui.bottom + 150f * u; val per = ((y - foot) / (244f * u)).toInt().coerceIn(5, 7); lastPer = per; val pages = (all.size + per - 1) / per
        val nav = if (pages > 1) 116f * u else 0f
        val each = min(290f * u, (y - foot - nav) / per); val h = each - 16f * u
        val here = all.drop(at * per).take(per)
        // the pictures of this page
        val key = "$tab/$at"
        if (tab < 4) {
            val g = gallery?.takeIf { it.cols == 1 && it.rows == per } ?: Gallery(r, 1, per, 12f, 12f, min(300, (h * 1.05f).toInt().coerceAtLeast(64))).also { gallery?.dispose(); gallery = it; shown = "" }
            if (shown != key) { g.clear(); here.forEachIndexed { i, e -> if (known(e)) g.entry(i, e.id) }; shown = key; alive = 0f; repeat(20) { g.draw(0.05f) } }
            else if (alive < 20f) g.draw(real)
        }
        here.forEachIndexed { i, e ->
            val cy = y - (i + 1) * each + 16f * u; val yes = known(e)
            ui.panel(m, cy, w - 2 * m, h, 34f * u, 0.075f, 0.050f, 0.150f, 1f, 0.45f, 0.40f, 0.70f, 0.55f, 2f * u)
            val pic = h - 24f * u; val px = m + 12f * u; val py = cy + 12f * u
            if (tab < 4 && yes) { ui.picture(gallery!!.texture, px, py, pic, pic, 0f, 1f - (i + 1f) / per, 1f, 1f - i / per.toFloat()); ui.panel(px, py, pic, pic, 26f * u, 0f, 0f, 0f, 0f, 0.55f, 0.50f, 0.85f, 0.6f, 3f * u) }
            else {
                ui.panel(px, py, pic, pic, 26f * u, 0.03f, 0.02f, 0.07f, 1f, 0.45f, 0.40f, 0.70f, 0.6f, 3f * u)
                if (e.power != null) { val c = if (yes) 1f else 0.30f; ui.sign(e.power, px + pic / 2, py + pic / 2, pic * 0.72f, 0.45f * c + 0.1f, 0.90f * c, 1f * c) }
                else ui.text("?", ui.huge, px, py + pic / 2 + ui.huge.capHeight / 2, pic, Align.center, 0.55f, 0.50f, 0.80f)
            }
            val tx = px + pic + 26f * u; val wide = w - m - tx - 24f * u
            val name = if (yes || e.power != null) e.title else "NOT MET YET"
            val drill = yes && tab < 3 && e.id in Tutor.practice; val got = save.mastered shr e.id and 1L == 1L; val dw = 178f * u; val dh = 68f * u; val dx = w - m - dw - 18f * u; val dy = cy + h - dh - 14f * u
            if (drill && ui.small(if (got) "Mastered" else "Try it", "try " + e.title, dx, dy, dw, dh, got)) { start = e.id; return "practice" }
            ui.text(name, ui.mid, tx, cy + h - 26f * u, wide, Align.left, if (yes) 1f else 0.75f, if (yes) 0.80f else 0.70f, if (yes) 0.45f else 0.90f, 1f, min(0.95f, (wide - (if (drill) dw + 6f * u else 0f)) / (ui.width(name, ui.mid) + 1f)))
            val words = if (yes) e.line else if (e.power != null) "Rank ${e.power.rank} adds it to the gifts of beaten giants." else if (e.id >= 20) "Waits at the end of galaxy ${e.galaxy + 1}." else "Something waits in galaxy ${e.galaxy + 1}."
            ui.para(words, ui.small, tx, cy + h - 90f * u, wide, h - 104f * u, 0.90f, 0.88f, 1f, if (yes) 1f else 0.75f, 0.92f)
        }
        if (pages > 1) {
            val d = 96f * u; val ny = foot + 6f * u
            if (at > 0 && ui.round(w / 2 - 220f * u, ny, d, 2)) { at--; click() }
            ui.text("${at + 1} of $pages", ui.mid, 0f, ny + d / 2 + ui.mid.capHeight / 2, w, Align.center, 0.9f, 0.88f, 1f)
            if (at < pages - 1 && ui.round(w / 2 + 220f * u - d, ny, d, 3)) { at++; click() }
        }
        return ""
    }

    // ---------------------------------------------------------------- missions and rank

    fun rankBar(ui: Ui, x: Float, y: Float, bw: Float, points: Long = progress.points, a: Float = 1f) {
        val u = ui.u; val r = Progress.rankOf(points)
        ui.text("RANK $r   ·   ${Progress.name(r)}", ui.mid, x, y + 58f * u, bw, Align.left, 1f, 0.88f, 0.62f, a, 0.92f)
        ui.text("${Progress.at(r + 1) - points} to rank ${r + 1}", ui.small, x, y + 54f * u, bw, Align.right, 0.85f, 0.82f, 0.98f, a, 0.85f)
        ui.bar(x, y, bw, 20f * u, progress.part(points), 0.55f, 0.80f, 1f, a)
    }

    /** A run is waiting behind this sheet, so its missions stay as they are. */
    var busy = false
    private fun missions(ui: Ui, click: () -> Unit): String {
        val u = ui.u; val w = ui.w; var y = head(ui, "MISSIONS"); val m = 48f * u; val bw = w - 2 * m
        y -= 84f * u; rankBar(ui, m, y, bw); y -= 34f * u
        y = weekly(ui, m, y, bw) - 20f * u
        val h = 172f * u
        for (q in progress.active) {
            y -= h
            ui.panel(m, y, bw, h, 34f * u, 0.085f, 0.055f, 0.165f, 1f, 1f, 0.62f, 0.30f, 0.55f, 2f * u)
            ui.para(q.text, ui.mid, m + 30f * u, y + h - 28f * u, bw - 240f * u, 92f * u, 0.97f, 0.95f, 1f, 1f, 0.92f)
            ui.text("+${q.points}", ui.mid, m, y + h - 28f * u, bw - 30f * u, Align.right, 0.55f, 0.85f, 1f)
            val have = progress.closest(q)
            ui.bar(m + 30f * u, y + 28f * u, bw - 60f * u, 16f * u, have.toFloat() / q.need, 1f, 0.62f, 0.28f)
            ui.text(if (q.oneRun) (if (have > 0) "Closest so far: ${num(have)} of ${num(q.need)}" else "In one run") else "${num(have)} of ${num(q.need)}", ui.small, m + 30f * u, y + 84f * u, bw, Align.left, 0.80f, 0.77f, 0.95f, 1f, 0.82f)
            if (progress.canSwap && !busy && ui.secondary("Swap", m + bw - 170f * u, y + 52f * u, 142f * u, 62f * u, ui.small)) { progress.swap(q); click() }
            y -= 16f * u
        }
        ui.text("${progress.missionsDone} missions done", ui.small, m, y - 6f * u, bw, Align.right, 0.75f, 0.72f, 0.92f, 1f, 0.85f)
        ui.text("COMING UP", ui.mid, m, y - 6f * u, bw, Align.left, 1f, 0.88f, 0.62f, 1f, 0.85f); y -= 66f * u
        val foot = ui.bottom + 160f * u; val row = 86f * u
        var r = progress.rank + 1
        while (y - row > foot && r < 60) {
            val g = progress.gift(r)
            if (g != null) {
                y -= row
                ui.panel(m, y + 6f * u, bw, row - 12f * u, 26f * u, 0.06f, 0.04f, 0.12f, 1f, 0.45f, 0.40f, 0.70f, 0.45f, 2f * u)
                ui.text("Rank $r", ui.small, m + 28f * u, y + row / 2 + ui.small.capHeight / 2, bw, Align.left, 0.55f, 0.85f, 1f)
                ui.text(g.replaceFirstChar { it.uppercase() }, ui.small, m, y + row / 2 + ui.small.capHeight / 2, bw - 28f * u, Align.right, 0.95f, 0.93f, 1f)
            }
            r++
        }
        return ""
    }

    /** The goal of the week and the star picture it fills. Returns where it ends. */
    private fun weekly(ui: Ui, m: Float, top: Float, bw: Float): Float {
        val u = ui.u; val k = progress.week; val h = 262f * u; val y = top - h; val rest = k.resting(today); k.look(today)
        ui.panel(m, y, bw, h, 34f * u, 0.060f, 0.050f, 0.170f, 1f, 0.50f, 0.80f, 1f, 0.75f, 3f * u, 14f * u, 0.35f)
        // the picture: every goal you finish lights one of its stars, and none ever goes out
        val (fi, lit) = k.figure(); val f = Week.figures[fi % Week.figures.size]; val pic = h - 74f * u; val px = m + 34f * u; val py = y + 54f * u
        fun fx(i: Int) = px + f.x[i] * pic
        fun fy(i: Int) = py + f.y[i] * (pic - 10f * u)
        for (q in f.lines.indices step 2) { val a = f.lines[q]; val b = f.lines[q + 1]; val on = a < lit && b < lit; val dx = fx(b) - fx(a); val dy = fy(b) - fy(a); val l = kotlin.math.hypot(dx, dy); val t = (if (on) 4f else 2.5f) * u
            ui.panel((fx(a) + fx(b)) / 2 - l / 2, (fy(a) + fy(b)) / 2 - t / 2, l, t, t, if (on) 1f else 0.40f, if (on) 0.82f else 0.42f, if (on) 0.50f else 0.75f, if (on) 0.9f else 0.55f, 0f, 0f, 0f, 0f, 0f, if (on) 10f * u else 0f, 0.4f, kotlin.math.atan2(dy, dx)) }
        for (i in 0 until f.size) { val on = i < lit; val next = i == lit && !rest; val d = (if (on) 24f else if (next) 24f else 15f) * u
            ui.panel(fx(i) - d / 2, fy(i) - d / 2, d, d, d, if (on) 1f else 0.10f, if (on) 0.90f else 0.09f, if (on) 0.66f else 0.24f, 1f, if (on) 1f else 0.62f, if (on) 0.75f else 0.72f, if (on) 0.35f else 1f, if (on || next) 1f else 0.7f, 2.5f * u, if (on) 22f * u else if (next) 12f * u else 0f, 0.7f) }
        ui.text(f.name + "   $lit / ${f.size}", ui.small, m + 24f * u, y + 40f * u, pic + 20f * u, Align.center, 0.80f, 0.85f, 1f, 1f, min(0.74f, (pic + 20f * u) / (ui.width(f.name + "   $lit / ${f.size}", ui.small) + 1f)))
        val tx = px + pic + 34f * u; val wide = m + bw - 30f * u - tx
        ui.text("THIS WEEK", ui.mid, tx, y + h - 26f * u, wide, Align.left, 0.60f, 0.90f, 1f, 1f, 0.82f)
        if (rest) {
            val d = Week.daysLeft(today)
            ui.text("Done", ui.mid, tx, y + h - 26f * u, wide, Align.right, 1f, 0.85f, 0.50f, 1f, 0.82f)
            ui.para("You lit a star. The next goal comes " + (if (d == 1) "tomorrow." else "in $d days, on Monday."), ui.small, tx, y + h - 88f * u, wide, 120f * u, 0.95f, 0.93f, 1f, 1f, 1f)
        } else {
            val have = k.have(); val n = k.need; val part = have.toFloat() / n
            ui.text("+${Week.pays.sum()}", ui.mid, tx, y + h - 26f * u, wide, Align.right, 0.55f, 0.85f, 1f)
            ui.para(k.text, ui.mid, tx, y + h - 78f * u, wide, 90f * u, 0.97f, 0.95f, 1f, 1f, 0.90f)
            ui.text("${num(have)} of ${num(n)}", ui.small, tx, y + 100f * u, wide, Align.left, 0.85f, 0.88f, 1f, 1f, 0.84f)
            ui.text("Stays until it's done", ui.small, tx, y + 100f * u, wide, Align.right, 0.66f, 0.95f, 0.82f, 1f, 0.76f)
            val by = y + 38f * u; ui.bar(tx, by, wide, 18f * u, part, 0.45f, 0.85f, 1f)
            for (i in 1..2) { val x = tx + wide * i / 3; ui.panel(x - 2f * u, by - 5f * u, 4f * u, 28f * u, 2f, 1f, 1f, 1f, if (part >= i / 3f) 0.95f else 0.45f) }
        }
        return y
    }

    // ---------------------------------------------------------------- records

    private fun clock(s: Long) = "${s / 60}:${"%02d".format(s % 60)}"
    fun show(m: Records.Mark): String = records.best(m).let { v -> if (m == Records.Mark.TIME) clock(v) else if (m == Records.Mark.CHAIN) "x" + num(v) else num(v) }

    private fun marks(ui: Ui): String {
        val u = ui.u; val w = ui.w; var y = head(ui, "RECORDS"); val m = 40f * u; val bw = w - 2 * m; val gap = 16f * u; val half = (bw - gap) / 2
        val foot = ui.bottom + 148f * u; val left = y - foot; val k = ((left - 240f * u) / (1240f * u)).coerceIn(0.72f, 1.40f)
        fun title(t: String, note: String = "") { ui.text(t, ui.mid, m + 6f * u, y - 8f * u, bw, Align.left, 1f, 0.88f, 0.62f, 1f, 0.85f); if (note.isNotEmpty()) ui.text(note, ui.small, m, y - 10f * u, bw - 6f * u, Align.right, 0.75f, 0.72f, 0.92f, 1f, 0.82f); y -= 58f * u }
        fun cell(i: Int, h: Float, t: String, v: String, on: Boolean, note: String = "") {
            val x = m + (i % 2) * (half + gap)
            ui.panel(x, y - h, half, h, 26f * u, 0.075f, 0.050f, 0.150f, 1f, 0.45f, 0.40f, 0.70f, 0.55f, 2f * u)
            val vk = min(1f, (half * 0.44f) / (ui.width(v, ui.mid) + 1f)); val vw = ui.width(v, ui.mid) * vk; val room = half - vw - 62f * u
            val c = if (note.isEmpty()) y - h / 2 + ui.small.capHeight / 2 else y - h / 2 + ui.small.capHeight + 5f * u
            ui.text(t, ui.small, x + 24f * u, c, room, Align.left, 0.90f, 0.88f, 1f, if (on) 1f else 0.72f, min(0.94f, room / (ui.width(t, ui.small) + 1f)))
            if (note.isNotEmpty()) ui.text(note, ui.small, x + 24f * u, y - h / 2 - 7f * u, room, Align.left, 0.62f, 0.90f, 0.78f, if (on) 1f else 0.6f, min(0.76f, room / (ui.width(note, ui.small) + 1f)))
            ui.text(v, ui.mid, x, y - h / 2 + ui.mid.capHeight * vk / 2, half - 24f * u, Align.right, 1f, 0.85f, 0.55f, if (on) 1f else 0.5f, vk)
        }
        // the last flights as bars, the best of them bright
        val all = records.flights; val bh = 300f * u * k; val best = ledger.best(Board.JOURNEY)
        ui.panel(m, y - bh, bw, bh, 34f * u, 0.075f, 0.050f, 0.150f, 1f, 1f, 0.62f, 0.30f, 0.65f, 2f * u)
        ui.text("Best " + num(best), ui.big, m + 30f * u, y - 26f * u, bw, Align.left, 1f, 0.93f, 0.80f, 1f, 0.86f)
        val hard = ledger.best(Board.HARD); if (hard > 0) ui.text("Hard " + num(hard), ui.mid, m, y - 34f * u, bw - 30f * u, Align.right, 1f, 0.60f, 0.42f, 1f, 0.9f)
        val base = y - bh + 26f * u; val high = bh - 160f * u; val top = max(1L, all.maxOrNull() ?: 1L); val n = Records.FLIGHTS; val step = (bw - 60f * u) / n; val bar = step * 0.66f
        for (i in 0 until n) {
            val x = m + 30f * u + i * step + (step - bar) / 2; val v = all.getOrNull(i)
            if (v == null) ui.panel(x, base, bar, 6f * u, 3f * u, 0.45f, 0.40f, 0.70f, 0.45f)
            else { val h = max(8f * u, high * (v.toFloat() / top)); val on = v == top; ui.panel(x, base, bar, h, 9f * u, if (on) 1f else 0.42f, if (on) 0.55f else 0.52f, if (on) 0.20f else 0.95f, if (on) 1f else 0.88f, 1f, 0.7f, 0.4f, if (on) 0.9f else 0f, 0f, if (on) 12f * u else 0f) }
        }
        val word = if (all.isEmpty()) "Flights you finish show up here" else if (all.size == 1) "Your last flight: " + num(all[0]) else "Your last ${all.size} flights, up to " + num(top)
        ui.text(word, ui.small, m + 30f * u, y - 90f * u, bw - 60f * u, Align.left, 0.80f, 0.77f, 0.95f, 1f, 0.86f)
        y -= bh + 26f * u
        title("IN ONE FLIGHT")
        val ch = 84f * u * k; val list = Records.Mark.values()
        for ((i, q) in list.withIndex()) { cell(i, ch, q.title, if (records.best(q) > 0) show(q) else "0", records.best(q) > 0); if (i % 2 == 1) y -= ch + 10f * u }
        cell(list.size, ch, "Best of today", num(if (save.num("jday") == today) save.num("jbest") else 0L), true); y -= ch + 26f * u
        title("FASTEST WINS OVER GIANTS", "Beat your own time")
        val gh = 92f * u * k
        for (i in 0 until records.giants) {
            val t = records.quick(i); val known = i <= ledger.reached || t > 0; val c = records.beaten(i)
            cell(i, gh, if (i == records.giants - 1) "BEHIND THE MAP" else if (known) Galaxies.all[i].name else "GALAXY ${i + 1}", if (t > 0) "${t / 10}.${t % 10} s" else "not yet", t > 0, if (c > 0) "beaten " + (if (c == 1L) "once" else num(c) + " times") else "")
            if (i % 2 == 1) y -= gh + 10f * u
        }
        if (records.giants % 2 == 1) { cell(1, gh, "Journeys finished", num(ledger.finishes.toLong()), ledger.finishes > 0); y -= gh + 10f * u }
        val h = records.seconds; val all1 = (if (save.runs == 1) "1 flight" else num(save.runs.toLong()) + " flights") + "   ·   " + num(save.stars.toLong()) + " stars   ·   " + (if (save.giants == 1) "1 giant" else num(save.giants.toLong()) + " giants") + "   ·   " + (if (h >= 3600) "${h / 3600} h ${h % 3600 / 60} min" else "${h / 60} min")
        ui.center(all1, ui.small, y - 12f * u, 0.80f, 0.77f, 0.95f, 1f, min(0.92f, bw / (ui.width(all1, ui.small) + 1f)))
        return ""
    }

    // ---------------------------------------------------------------- flight log

    /** The last flights, a mark for the odd ones, and the two ways to take them off this phone. */
    private fun flights(ui: Ui, click: () -> Unit): String {
        val u = ui.u; val w = ui.w; var y = head(ui, "FLIGHT LOG"); val m = 40f * u; val bw = w - 2 * m
        val t = "Something felt odd or unfair? The game remembers your last flights, touch by touch, so the maker can fly them again and see it. Mark the odd ones, then send them."
        ui.para(t, ui.small, m + 10f * u, y - 6f * u, bw - 20f * u, 170f * u, 0.92f, 0.90f, 1f, 1f, 1f, Align.center); y -= 190f * u
        val foot = ui.bottom + 148f * u + 330f * u; val rh = min(150f * u, (y - foot) / Shelf.SHOWN); val rows = shelf.rows
        if (rows.isEmpty()) ui.center("Your next flight will be the first one here", ui.mid, y - 120f * u, 0.80f, 0.77f, 0.95f)
        for (r in rows) {
            val h = rh - 14f * u; y -= rh
            ui.panel(m, y, bw, h, 30f * u, 0.075f, 0.050f, 0.150f, 1f, if (r.marked) 0.45f else 0.45f, if (r.marked) 1f else 0.40f, 0.70f, if (r.marked) 0.9f else 0.55f, 2f * u)
            val name = when (r.kind) { "daily" -> "Daily sky"; "tutorial" -> "Tutorial"; "practice" -> "Practice"; else -> num(r.score) + " points" }
            ui.text(name, ui.mid, m + 30f * u, y + h / 2 + ui.mid.capHeight + 4f * u, bw, Align.left, 1f, 0.90f, 0.74f, 1f, 0.92f)
            ui.text("${r.seconds / 60}:${"%02d".format(r.seconds % 60)}   ·   ${r.began.dropLast(3)}", ui.small, m + 30f * u, y + h / 2 - 12f * u, bw, Align.left, 0.75f, 0.72f, 0.92f, 1f, 0.82f)
            val pw = 250f * u; val ph = min(86f * u, h - 16f * u)
            ui.panel(m + bw - pw - 22f * u, y + (h - ph) / 2, pw, ph, ph, if (r.marked) 0.12f else 0.16f, if (r.marked) 0.30f else 0.12f, if (r.marked) 0.22f else 0.30f, 1f, if (r.marked) 0.45f else 0.62f, if (r.marked) 1f else 0.58f, if (r.marked) 0.70f else 0.92f, 0.95f, 3f * u)
            ui.text(if (r.marked) "Marked" else "Mark it", ui.small, m + bw - pw - 22f * u, y + h / 2 + ui.small.capHeight / 2, pw, Align.center, if (r.marked) 0.70f else 0.95f, if (r.marked) 1f else 0.93f, if (r.marked) 0.84f else 1f)
            if (ui.hit("mark flight ${r.id}", m, y, bw, h, 0f)) { shelf.mark(r.id, !r.marked); click() }
        }
        val by = ui.bottom + 148f * u; val half = (bw - 20f * u) / 2; var out = ""
        ui.center("Nothing leaves this phone by itself. The file holds touches, scores,", ui.small, by + 262f * u, 0.70f, 1f, 0.82f, 1f, min(0.9f, bw / (ui.width("Nothing leaves this phone by itself. The file holds touches, scores,", ui.small) + 1f)))
        ui.center("speed and your phone's model. Nothing else about you.", ui.small, by + 218f * u, 0.70f, 1f, 0.82f, 1f, min(0.9f, bw / (ui.width("Nothing leaves this phone by itself. The file holds touches, scores,", ui.small) + 1f)))
        if (rows.isNotEmpty()) {
            if (ui.secondary("Send flights", m, by + 20f * u, half, 130f * u)) { click(); out = "send" }
            if (ui.secondary("Save to phone", m + half + 20f * u, by + 20f * u, half, 130f * u)) { click(); out = "keep" }
        }
        return out
    }

    // ---------------------------------------------------------------- tails

    private fun tails(ui: Ui, r: Renderer, real: Float, click: () -> Unit): String {
        val u = ui.u; val w = ui.w; var y = head(ui, "TAILS")
        ui.center("Looks only. Every tail flies the same", ui.small, y + 6f * u, 0.85f, 0.82f, 0.98f); y -= 44f * u
        val each = 10; val rows = each / 2; val pages = (Look.values().size + each - 1) / each; val all = Look.values().drop(at * each).take(each)
        val g = gallery?.takeIf { it.cols == 2 } ?: Gallery(r, 2, rows, 24f, 9f, min(520, (w * 0.46f).toInt())).also { gallery?.dispose(); gallery = it; shown = "" }
        if (shown != "tails$at") { g.clear(); all.forEachIndexed { i, l -> g.tail(i, l) }; g.draw(0.2f); shown = "tails$at"; alive = 0f }
        if (alive < 20f) g.draw(real)
        val m = 36f * u; val gap = 18f * u; val tw = (w - 2 * m - gap) / 2; val foot = ui.bottom + 262f * u; val th = min(290f * u, (y - foot) / rows - gap)
        for ((i, l) in all.withIndex()) {
            val x = m + (i % 2) * (tw + gap); val ty = y - (i / 2 + 1) * (th + gap) + gap; val yes = progress.open(l); val on = save.look == l.ordinal
            val p = ui.pressed(x, ty, tw, th)
            ui.panel(x, ty, tw, th, 30f * u, if (p) 0.16f else 0.075f, if (p) 0.12f else 0.05f, if (p) 0.28f else 0.15f, 1f, if (on) 1f else 0.60f, if (on) 0.62f else 0.55f, if (on) 0.30f else 0.88f, if (yes) 1f else 0.4f, (if (on) 5f else 3f) * u, if (on) 18f * u else 0f)
            val ph = min(th - 88f * u, (tw - 20f * u) * 9f / 24f); val pw = ph * 24f / 9f; val c = i % 2; val q = i / 2
            ui.picture(g.texture, x + (tw - pw) / 2, ty + 78f * u, pw, ph, c / 2f, 1f - (q + 1f) / rows, (c + 1) / 2f, 1f - q / rows.toFloat(), if (yes) 1f else 0.28f)
            ui.text(l.title, ui.mid, x + 24f * u, ty + 58f * u, tw - 48f * u, Align.left, if (yes) 1f else 0.72f, if (yes) 0.93f else 0.68f, if (yes) 0.86f else 0.88f, 1f, 0.72f)
            val note = if (on) "Flying now" else if (yes) "Use" else progress.need(l)
            ui.text(note, ui.small, x, ty + 56f * u, tw - 24f * u, Align.right, if (on) 1f else 0.62f, if (on) 0.70f else 0.85f, if (on) 0.40f else 1f, 1f, min(0.85f, (tw - 66f * u - ui.width(l.title, ui.mid) * 0.72f) / (ui.width(note, ui.small) + 1f)))
            if (ui.hit(l.title, x, ty, tw, th, 2f * u) && yes && !on) { save.look = l.ordinal; click() }
        }
        val d = 96f * u; val ny = ui.bottom + 146f * u
        if (at > 0 && ui.round(w / 2 - 220f * u, ny, d, 2)) { at--; click() }
        ui.text("${at + 1} of $pages", ui.mid, 0f, ny + d / 2 + ui.mid.capHeight / 2, w, Align.center, 0.9f, 0.88f, 1f)
        if (at < pages - 1 && ui.round(w / 2 + 220f * u - d, ny, d, 3)) { at++; click() }
        return ""
    }

    // ---------------------------------------------------------------- the daily sky

    var today = 0L
    /** Hours and minutes until the next sky, by the phone's own clock. */
    var left = ""
    val sealed get() = save.num("sealDay") == today

    private fun daily(ui: Ui, wall: Float): String {
        val u = ui.u; val w = ui.w; val t = Galaxies.dailyTwist(today); val c = Galaxies.daily(today)
        val y = head(ui, "DAILY SKY"); val m = 60f * u; val bw = w - 2 * m
        ui.center("The same sky for everyone, today only", ui.small, y + 4f * u, 0.88f, 0.86f, 1f)
        val ph = 330f * u; val py = min(y - 80f * u - ph, ui.h * 0.62f)
        ui.panel(m, py, bw, ph, 44f * u, 0.05f + c.gasA.r * 0.25f, 0.03f + c.gasA.g * 0.25f, 0.08f + c.gasA.b * 0.25f, 1f, c.hot.r * 0.7f + 0.3f, c.hot.g * 0.7f + 0.3f, c.hot.b * 0.7f + 0.3f, 1f, 4f * u, 24f * u, 0.4f)
        ui.center("Today's twist", ui.small, py + ph - 36f * u, 0.85f, 0.82f, 0.98f, 1f, 0.9f)
        ui.center(t.title, ui.huge, py + ph - 88f * u, 1f, 0.95f, 0.88f, 1f, min(0.9f, (bw - 60f * u) / (ui.width(t.title, ui.huge) + 1f)))
        ui.center(t.line, ui.small, py + ph - 200f * u, 0.95f, 0.93f, 1f, 1f, min(1f, (bw - 50f * u) / (ui.width(t.line, ui.small) + 1f)))
        ui.center(if (save.day == today && save.dayBest > 0) "Your best today: " + num(save.dayBest) else "Not flown yet today", ui.mid, py + 74f * u, 1f, 0.85f, 0.6f, 1f, 0.9f)
        var ty = py - 50f * u
        ui.center(if (sealed) "Today's seal is yours" else "Beat its giant to earn today's seal", ui.mid, ty, if (sealed) 0.65f else 1f, if (sealed) 1f else 0.93f, if (sealed) 0.80f else 0.86f); ty -= 58f * u
        val next = Look.values().filter { it.how == com.uruj.starripper.meta.Unlock.SEALS && !progress.open(it) }.minByOrNull { it.amount }
        val s = progress.seals
        ui.center((if (s == 1) "1 seal so far" else "$s seals so far") + (if (next != null) ".  ${next.amount} for the tail ${next.title}" else ""), ui.small, ty, 0.85f, 0.82f, 0.98f); ty -= 50f * u
        ui.center("Seals stay yours, whichever days you play", ui.small, ty, 0.72f, 0.69f, 0.90f, 1f, 0.9f); ty -= 50f * u
        ui.center("Next sky in $left", ui.small, ty, 0.72f, 0.69f, 0.90f, 1f, 0.9f)
        val pw = 560f * u; val by = ui.bottom + 170f * u
        if (ui.primary("FLY TODAY'S SKY", (w - 760f * u) / 2, by, 760f * u, 156f * u, 0.5f + 0.5f * sin(wall * 3.2f))) return "daily"
        if (ui.secondary("Back", (w - pw) / 2, ui.bottom + 6f * u, pw, 118f * u)) return "close"
        return ""
    }

    private fun num(n: Long) = "%,d".format(java.util.Locale.US, n)
}
