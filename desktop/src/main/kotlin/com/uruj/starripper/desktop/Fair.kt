package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.IdentityHashMap
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * How many hits could nobody have avoided? For every hit it goes back a moment and tries everything a thumb could have done from there.
 * args: RUNS DEPTH THUMB[,THUMB] [hard]   Needs --add-opens java.base/java.util=ALL-UNNAMED
 */
object Fair {
    /** A human sees, decides and moves in about this long. */
    private const val REACT = 0.40f
    private const val PLAN = 0.80f
    private const val AFTER = 0.40f          // an escape has to hold for this long past the hit
    private const val VIEW = 2.22f           // a tall phone

    // ---------------------------------------------------------------- copies of a run in the middle of it
    private val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").also { it.isAccessible = true }.get(null) as sun.misc.Unsafe
    private val fields = java.util.concurrent.ConcurrentHashMap<Class<*>, List<Field>>()
    private fun of(c: Class<*>) = fields.getOrPut(c) { generateSequence(c as Class<*>?) { it.superclass }.flatMap { it.declaredFields.asSequence() }.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }.toList() }
    private val seedOf = Random::class.java.getDeclaredField("seed").also { it.isAccessible = true }
    private val deep = setOf("Sim", "Star", "Pack", "Hunter", "Rare", "Drill", "Trail", "Serpent")
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> copy(o: T, seen: IdentityHashMap<Any, Any> = IdentityHashMap()): T {
        seen[o]?.let { return it as T }
        return when {
            o is Random -> Random().also { n -> (seedOf.get(n) as java.util.concurrent.atomic.AtomicLong).set((seedOf.get(o) as java.util.concurrent.atomic.AtomicLong).get()); seen[o] = n } as T
            o is ArrayList<*> -> ArrayList<Any?>().also { n -> seen[o] = n; if (o.isEmpty() || (o[0] !is PathPoint && o[0] !is Splash)) for (e in o) n += e?.let { copy(it, seen) } } as T
            o is HashMap<*, *> -> HashMap(o) as T
            o is FloatArray -> o.clone().also { seen[o] = it } as T
            o.javaClass.isEnum || o.javaClass.superclass?.isEnum == true -> o
            o.javaClass.simpleName in deep -> { val n = unsafe.allocateInstance(o.javaClass); seen[o] = n; for (f in of(o.javaClass)) { if (f.type.isPrimitive) f.set(n, f.get(o)) else f.set(n, f.get(o)?.let { copy(it, seen) }) }; n as T }
            else -> o
        }
    }

    private val hurts = setOf(Ev.HIT, Ev.BITE, Ev.COMET, Ev.BEAM, Ev.DEATH)
    internal fun hurt(e: Event, s: Sim) = e.type in hurts && !(e.type == Ev.HIT && e.n >= 2) || (e.type == Ev.NOVA && s.cause == Cause.NOVA && s.safe > 0.99f)

    /** Share of the ways out that work, tried on a grid: press or lift after a while, and maybe change your mind later. */
    internal fun ways(from: Sim, was: Boolean, secs: Float, look: Float): Pair<Int, Int> {
        var ok = 0; var all = 0; var run = 0; var best = 0
        val firsts = generateSequence(0f) { it + 0.05f }.takeWhile { it < look - 0.01f }.toList()
        for (b in floatArrayOf(9f, 0.12f, 0.25f, 0.45f)) { run = 0
            for (a in firsts) {
                val s = copy(from); var t = 0f; var fine = true
                while (t < secs && fine) { val on = if (t < a) was else if (t < a + b) !was else was; s.step(on); for (e in s.events) if (hurt(e, s)) fine = false; s.events.clear(); if (s.dead) fine = false; if (s.waiting) break; t += Tuning.DT }
                all++; if (fine) { ok++; run++; best = maxOf(best, run) } else run = 0
            } }
        return ok to best
    }

    /** The serpent takes seconds, not a moment: from its first hiss, how many of 24 good thumbs get away from it? */
    private fun flee(from: Sim, secs: Float): Int = (0 until 24).count { i ->
        val s = copy(from); val b = Bot(i * 31L + 7, if (i % 2 == 0) Thumb.AVERAGE else Thumb.LATE); var t = 0f; var bitten = false
        while (t < secs && !s.dead && !s.waiting && !bitten) { s.step(b.press(s)); if (s.events.any { it.type == Ev.BITE && it.n == 1 }) bitten = true; s.events.clear(); t += Tuning.DT }
        !bitten && !s.dead }

    private class Tally { var n = 0; var none = 0; var trap = 0; var narrow = 0; var hidden = 0; var idle = 0; var crowd = 0; var unfair = 0 }

    @JvmStatic fun main(a: Array<String>) {
        val runs = a[0].toInt(); val from = a[1].toInt(); val hard = "hard" in a; val cap = 260f
        for (th in a[2].split(",").map { Thumb.valueOf(it) }) {
            val by = java.util.TreeMap<String, Tally>(); val end = java.util.TreeMap<String, Int>(); var secs = 0f
            val coil = ArrayList<Pair<Float, Int>>()
            (0 until runs).toList().parallelStream().forEach { i ->
                val s = Sim(Setup(i * 7919L + 13, from, hard = hard)); val b = Bot(i.toLong(), th)
                val snaps = java.util.ArrayDeque<Triple<Sim, Boolean, Float>>(); var step = 0
                var hiss: Sim? = null; var hissAt = 0f
                val seenAt = IdentityHashMap<Any, Float>()
                while (!s.dead && s.time < cap) {
                    val p = b.press(s)
                    if (step++ % 6 == 0) { snaps.addLast(Triple(copy(s), s.held, s.time)); while (snaps.size > 24) snaps.removeFirst()
                        val hw = Tuning.viewWidth(s.mass) / 2f; val g = s.tether; val cx = if (g != null) s.x + (g.x - s.x) * 0.55f else s.x + s.vx * 0.30f; val cy = if (g != null) s.y + (g.y - s.y) * 0.55f else s.y + s.vy * 0.30f          // where the camera looks
                        for (o in s.stars) if (abs(o.x - cx) < hw + o.r * 0.6f && abs(o.y - cy) < hw * VIEW + o.r * 0.6f) seenAt.putIfAbsent(o, s.time) else seenAt.remove(o)
                        for (h in s.pack.all) if (abs(h.x - cx) < hw && abs(h.y - cy) < hw * VIEW) seenAt.putIfAbsent(h, s.time) else seenAt.remove(h) }
                    val held = s.held
                    s.step(p)
                    if (s.events.any { it.type == Ev.SERPENT_NEAR }) { hiss = copy(s); hissAt = s.time }
                    if (s.events.any { it.type == Ev.BITE && it.n == 1 }) hiss?.let { h -> val k = flee(h, s.time - hissAt + 0.4f); synchronized(coil) { coil += (s.time - hissAt) to k } }
                    val e = s.events.firstOrNull { hurt(it, s) && !(it.type == Ev.DEATH && (s.cause == Cause.HUNGER || s.retired)) }
                    if (e != null) {
                        val at = s.time
                        val near = snaps.filter { it.third <= at - REACT }.lastOrNull(); val far = snaps.filter { it.third <= at - PLAN }.lastOrNull()
                        if (near != null && at > 2f) {
                            val (ok, wide) = ways(near.first, near.second, at - near.third + AFTER, at - near.third)
                            val ok2 = if (ok > 0) 1 else far?.let { ways(it.first, it.second, at - it.third + AFTER, at - it.third - REACT * 0.5f).first } ?: 0
                            val who = e.star; // what you hold, a hunter on its line and a comet on its dashes have been in plain sight; a moon is seen with the star it circles
                            val vis = if (s.cause in setOf(Cause.HUNTER, Cause.COMET, Cause.GIANT, Cause.HEAVY, Cause.PLATE)) -9f else listOfNotNull(who?.let { seenAt[it] }, who?.host?.let { seenAt[it] }).minOrNull() ?: if (who == null) -9f else at
                            if (System.getenv("WHY") == s.cause.name && (ok == 0 || wide <= 2)) { val n = near.first; val h = n.pack.all.minByOrNull { hypot(it.x - n.x, it.y - n.y) }
                                println("  why: before %.2f s, held %s %s dense=%s, own danger %.2f of %s fear %.2f of %s bad=%s, ok %d wide %d; hunter %s clock %.2f long %.2f dist %.1f; who %s beams=%s hostHeld=%s told %.2f; safe %.2f level %d".format(at - near.third, near.second, n.tether?.kind, n.tether?.dense, n.danger, n.threat?.let { "${it.kind}${if (it.host != null) "(moon)" else ""}${if (it === n.tether) "=held" else ""}" }, n.fear, n.foe?.kind, n.badFling, ok, wide, h?.mood, h?.clock ?: 0f, h?.long ?: 0f, h?.let { hypot(it.x - n.x, it.y - n.y) } ?: 0f, who?.kind, who?.beams, who?.host != null && who.host?.dense == true, who?.told ?: 0f, n.safe, n.level)) }
                            // two other things that could hurt within reach at that moment
                            val q = near.first; val others = q.stars.count { it !== who && !it.dead && it !== q.tether && it.r > q.swallowSize() && it.lit && hypot(it.x - q.x, it.y - q.y) - it.r < 5f } + q.pack.all.count { it.mood == Hunter.Mood.AIM || it.mood == Hunter.Mood.LUNGE }
                            synchronized(by) { for (k in listOf("all", "cause ${s.cause}", "danger %02d".format(near.first.level.coerceAtMost(12)), "galaxy ${near.first.depth + 1}")) by.getOrPut(k) { Tally() }.also { t ->
                                t.n++; if (ok == 0) { t.none++; if (q.tether == null) t.idle++; if (others > 1) t.crowd++ }; if (ok2 == 0) t.trap++; if (ok > 0 && wide <= 2) t.narrow++; if (at - vis < 0.6f) t.hidden++; if (ok == 0 || wide <= 2 || at - vis < 0.6f) t.unfair++ } }
                        }
                        if (s.dead) synchronized(by) { end.merge((if (near == null) "?" else if (ways(near.first, near.second, at - near.third + AFTER, at - near.third).first == 0) "no way out" else "avoidable"), 1, Int::plus) }
                        snaps.clear()
                    }
                    s.events.clear()
                }
                synchronized(by) { secs += s.time }
            }
            println("$th from ${from + 1}${if (hard) " hard" else ""}: a hit every ${"%.1f".format(secs / (by["all"]?.n ?: 1))} s; the last hit of a run: $end")
            if (coil.isNotEmpty()) { val w = coil.map { it.first }.sorted(); val k = coil.map { it.second }.sorted()
                println("all serpent bites ${coil.size}: seconds from its first hiss to the bite, shortest %.2f, tenth %.2f, middle %.2f; of 24 other thumbs from that hiss on, %d got away in the middle, nobody in %.1f%% of them, under 4 in %.1f%%".format(w[0], w[w.size / 10], w[w.size / 2], k[k.size / 2], k.count { it == 0 } * 100f / k.size, k.count { it < 4 } * 100f / k.size)) }
            println("%-16s %6s | %-24s %-22s | %-14s | %s".format("", "hits", "no way out ${REACT}s before", "nor ${PLAN}s before", "tiny window", "seen < 0.6 s | ANY OF THESE | of no way out: flying, crowded"))
            for ((k, t) in by) if (t.n >= 8) println("%-16s %6d | %5.1f%% %18s %5.1f%% %15s | %5.1f%%        | %5.1f%%  | %5.1f%% | %d, %d".format(k, t.n, t.none * 100f / t.n, "", t.trap * 100f / t.n, "", t.narrow * 100f / t.n, t.hidden * 100f / t.n, t.unfair * 100f / t.n, t.idle, t.crowd))
        }
    }
}
