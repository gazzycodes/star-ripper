package com.uruj.starripper.meta

import com.uruj.starripper.sim.*

/**
 * Writes one flight down as it happens: what it started from, every press and every choice. The sky does the same thing twice when it gets
 * the same touches, so that little is enough to fly it again and see exactly what the player saw. Beside it runs a diary in plain words.
 * It stays on the phone until the player sends it.
 */
class Flight(val sim: Sim, /** run, daily, tutorial or practice. */ val kind: String, /** The day of a daily sky, or the guide entry of a practice. */ val extra: Long, private val began: String) {
    private val touches = StringBuilder(); private val diary = StringBuilder(); private val posts = StringBuilder()
    private var on = -1; private var run = 0; private var col = 0
    var step = 0; private set
    var marked = false
    /** Seconds since it began, by the clock on the wall. */
    var wall = 0f
    var id = 0
    /** Something was written since it was last put on the shelf. */
    var fresh = false
    private val setup = sim.setup

    init {
        val before = sim.tap
        sim.tap = { c -> before?.invoke(c); hear(c) }
    }

    private fun hear(c: Int) {
        if (c > 1) { choice(c); return }
        if (step % EVERY == 0) posts.append(step.toString(36)).append(' ').append(hex(sim.x)).append(' ').append(hex(sim.y)).append(' ').append(hex(sim.mass)).append('\n')
        if (c != on) { close(); on = c }
        run++; step++; fresh = true
    }
    private fun close() { if (run > 0) put((if (on == 1) "h" else "o") + run.toString(36)); run = 0; on = -1 }
    private fun choice(c: Int) { close(); put("c$c") }
    /** A lesson was skipped by a button. */
    fun skipped() { close(); put("k") }
    private fun put(s: String) { if (col + s.length > 150) { touches.append('\n'); col = 0 } else if (col > 0) { touches.append(' '); col++ }; touches.append(s); col += s.length }

    fun note(t: String) { fresh = true; if (diary.length < 160_000) diary.append(tenths(step * Tuning.DT)).append(' ').append(step).append(' ').append(tenths(wall)).append(' ').append(t.replace('\n', ' ')).append('\n') }
    fun on(e: Event) {
        if (e.type in QUIET) return
        val s = e.star
        note(e.type.name + (if (e.value != 0f) " " + tenths(e.value) else "") + (if (e.n != 0) " n${e.n}" else "") + (if (s != null) " " + s.kind + (if (s.dense) " armored" else "") else "") + (if (e.type in COSTLY) " by ${sim.cause}" else "") + " mass ${tenths(sim.mass)}")
    }
    fun mark(what: String) { marked = true; note("MARK $what") }

    fun text(): String {
        close()
        val s = StringBuilder()
        s.append("FLIGHT ").append(id).append('\n')
        s.append("began ").append(began).append('\n')
        s.append("kind ").append(kind).append(' ').append(extra).append('\n')
        s.append("seed ").append(setup.seed).append('\n')
        s.append("depth ").append(setup.depth).append('\n')
        s.append("pool ").append(setup.pool.joinToString(" ") { it.name }).append('\n')
        s.append("hard ").append(setup.hard).append('\n').append("gentle ").append(setup.gentle).append('\n')
        s.append("score ").append(sim.score.toLong()).append('\n').append("steps ").append(step).append('\n')
        s.append("over ").append(if (sim.dead) (if (sim.retired) "LANDED" else sim.cause.name) else "no").append('\n')
        s.append("marked ").append(marked).append('\n')
        s.append("TOUCHES\n").append(touches).append('\n')
        s.append("POSTS\n").append(posts)
        s.append("DIARY\n").append(diary)
        s.append("END\n")
        return s.toString()
    }

    companion object {
        /** A check of where you are, every two seconds. */
        const val EVERY = 240
        private val QUIET = setOf(Ev.AHEAD, Ev.LATCH, Ev.RELEASE, Ev.CHAIN_LOST)
        private val COSTLY = setOf(Ev.HIT, Ev.DEATH, Ev.BEAM, Ev.COMET, Ev.BITE, Ev.SCORCH)
        private fun hex(f: Float) = Integer.toHexString(f.toRawBits())
        fun tenths(f: Float): String { val n = Math.round(f * 10f); return "${if (n < 0) "-" else ""}${Math.abs(n) / 10}.${Math.abs(n) % 10}" }

        /** Reads every flight in a file, whatever stands around them. */
        fun read(text: String): List<Flown> {
            val out = ArrayList<Flown>(); var f: Flown? = null; var part = ""
            for (raw in text.lineSequence()) {
                val l = raw.trimEnd()
                if (l.startsWith("FLIGHT ")) { f = Flown(); f.fields["id"] = l.drop(7); part = ""; continue }
                val g = f ?: continue
                when {
                    l == "END" -> { out += g; f = null }
                    l == "TOUCHES" || l == "POSTS" || l == "DIARY" -> part = l
                    l.isEmpty() -> {}
                    part == "TOUCHES" -> g.touches += l.split(' ').filter { it.isNotEmpty() }
                    part == "POSTS" -> { val p = l.split(' '); if (p.size == 4) g.posts[p[0].toInt(36)] = Triple(bits(p[1]), bits(p[2]), bits(p[3])) }
                    part == "DIARY" -> g.diary += l
                    else -> { val i = l.indexOf(' '); if (i > 0) g.fields[l.take(i)] = l.drop(i + 1) }
                }
            }
            return out
        }
        private fun bits(s: String) = Float.fromBits(java.lang.Long.parseLong(s, 16).toInt())
    }
}

/** A flight read back from a file, ready to be flown again. */
class Flown {
    val fields = LinkedHashMap<String, String>(); val touches = ArrayList<String>(); val posts = HashMap<Int, Triple<Float, Float, Float>>(); val diary = ArrayList<String>()
    val kind get() = fields["kind"]!!.substringBefore(' '); val extra get() = fields["kind"]!!.substringAfter(' ').toLong()
    val seed get() = fields["seed"]!!.toLong(); val steps get() = fields["steps"]!!.toInt()
    fun setup() = if (kind == "daily") Setup(seed, fixed = true, first = Galaxies.daily(extra))
        else Setup(seed, fields["depth"]!!.toInt(), (fields["pool"] ?: "").split(' ').filter { it.isNotEmpty() }.map { Power.valueOf(it) }.toSet(), hard = fields["hard"] == "true", gentle = fields["gentle"] == "true")
    fun tutor(): Tutor? = when (kind) { "tutorial" -> Tutor(seed); "practice" -> Tutor(seed, listOf(Tutor.practice.getValue(extra.toInt())), extra.toInt()); else -> null }

    /** Every touch in order: 0 and 1 for a step, the game's own numbers for a choice, -1 for a skipped lesson. */
    fun codes(): Sequence<Int> = sequence { for (t in touches) when (t[0]) { 'h' -> repeat(t.drop(1).toInt(36)) { yield(1) }; 'o' -> repeat(t.drop(1).toInt(36)) { yield(0) }; 'c' -> yield(t.drop(1).toInt()); 'k' -> yield(-1) } }

    /** Flies it again without a screen. [see] runs after every step. Returns the step at which it left the old path, or -1. */
    fun fly(see: (Sim, Int) -> Unit = { _, _ -> }): Int {
        val l = tutor(); val s = l?.sim ?: Sim(setup()); var n = 0; var off = -1
        for (c in codes()) {
            if (c == 0 || c == 1) { posts[n]?.let { if (off < 0 && (it.first != s.x || it.second != s.y || it.third != s.mass)) off = n }; if (l != null) l.step(c == 1) else s.step(c == 1); n++; see(s, n); s.events.clear() }
            else play(c, s, l)
        }
        return off
    }
    companion object {
        fun play(c: Int, s: Sim, l: Tutor?) { when (c) { -1 -> l?.next(); in 16..31 -> s.choose(c - 16); in 32..47 -> s.take(c - 32); 48, 49 -> s.flyOn(c == 49); 50 -> s.shelter() } }
    }
}

/** The shelf the last flights stand on. Old ones make room for new ones, marked ones stay longer. */
class Shelf(private val dir: com.badlogic.gdx.files.FileHandle, /** Off in a build for the store: then it only throws away what a test build left behind. */ private val on: Boolean = true) {
    class Row(val id: Int, val score: Long, val seconds: Int, val kind: String, val marked: Boolean, val began: String)
    private val clerk = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "flights").apply { isDaemon = true } }
    private var last = 0
    @Volatile var rows: List<Row> = emptyList(); private set

    init { clerk.execute { quietly { if (on) { dir.mkdirs(); last = max0(); look() } else if (dir.exists()) dir.deleteDirectory() } } }
    private fun quietly(f: () -> Unit) { try { f() } catch (e: Throwable) { com.badlogic.gdx.Gdx.app?.error("StarRipper", "flights: $e") } }
    private fun files() = dir.list(".txt").filter { it.name().startsWith("f") }.mapNotNull { f -> f.nameWithoutExtension().drop(1).trimEnd('m').toIntOrNull()?.let { it to f } }.sortedByDescending { it.first }
    private fun max0() = maxOf(last, files().firstOrNull()?.first ?: 0)

    /** Writes a flight down, on its own thread: it never costs a frame. */
    fun put(f: Flight) { if (!on || f.step < 60 || !f.fresh) return; f.fresh = false; if (f.id == 0) { sync(); f.id = ++last }; val t = f.text(); val id = f.id; val m = f.marked; clerk.execute { quietly { write(id, t, m) } } }
    private fun write(id: Int, t: String, m: Boolean) {
        dir.child("f$id.new").writeString(t, false, "UTF-8"); dir.child(if (m) "f$id.txt" else "f${id}m.txt").delete(); dir.child("f$id.new").moveTo(dir.child(if (m) "f${id}m.txt" else "f$id.txt"))
        val (kept, plain) = files().partition { it.second.name().endsWith("m.txt") }; (kept.drop(MARKED) + plain.drop(PLAIN)).forEach { it.second.delete() }
        look()
    }
    private fun look() { rows = files().take(SHOWN).map { row(it.first, it.second.readString("UTF-8").substringBefore("TOUCHES").lines()) } }
    private fun row(id: Int, head: List<String>): Row {
        fun v(k: String) = head.firstOrNull { it.startsWith("$k ") }?.drop(k.length + 1) ?: ""
        return Row(id, v("score").toLongOrNull() ?: 0L, (v("steps").toIntOrNull() ?: 0) / 120, v("kind").substringBefore(' '), v("marked") == "true", v("began"))
    }
    /** Marks a flight that is already on the shelf, or takes the mark off. */
    fun mark(id: Int, on: Boolean) = clerk.execute { quietly { val f = files().firstOrNull { it.first == id }?.second ?: return@quietly; val t = f.readString("UTF-8"); write(id, t.replaceFirst("marked ${!on}\n", "marked $on\n"), on) } }
    /** Waits until everything is written. */
    fun sync() { try { clerk.submit {}.get(3, java.util.concurrent.TimeUnit.SECONDS) } catch (_: Exception) {} }
    /** One file with everything on the shelf, newest first. */
    fun bundle(head: String): String { sync(); val s = StringBuilder(head); for ((_, f) in files()) { if (s.length > 900_000) break; s.append('\n').append(f.readString("UTF-8")) }; return s.toString() }

    companion object { const val PLAIN = 16; const val MARKED = 8; const val SHOWN = 6 }
}
