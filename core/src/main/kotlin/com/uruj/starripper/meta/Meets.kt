package com.uruj.starripper.meta

import com.uruj.starripper.sim.Hunter
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Star
import com.uruj.starripper.sim.Step
import com.uruj.starripper.sim.Trail
import com.uruj.starripper.sim.Tuning
import com.uruj.starripper.sim.Wonder
import com.uruj.starripper.sim.Galaxies
import kotlin.math.hypot

/** What a first meeting points at. It is followed while the sky waits. */
class Focus(val star: Star? = null, val hunter: Hunter? = null, /** A second one of the same kind. */ val other: Hunter? = null, private val px: Float = 0f, private val py: Float = 0f, private val pr: Float = 0f, /** The one in your trail. */ val serpent: Trail? = null, /** Nothing in the sky: the words stand alone. */ val sky: Boolean = false, /** It is about your mass bar. */ val bar: Boolean = false) {
    private val head get() = serpent?.it?.let { serpent.x(it.lag) to serpent.y(it.lag) }
    val x get() = star?.x ?: hunter?.x ?: head?.first ?: px
    val y get() = star?.y ?: hunter?.y ?: head?.second ?: py
    val r get() = star?.r ?: hunter?.r ?: pr
    val gone get() = star?.dead == true || hunter?.life == 0 || serpent != null && serpent.it == null
}

/** One thing you meet for the first time: a word, a line, and how to find it in the sky. [id] is its bit in the save, and never changes. */
class Meet(val id: Int, val title: String, val line: String, /** Something that hurts, against something that helps. */ val bad: Boolean = true, val find: (Sim, (Float, Float, Float) -> Boolean) -> Focus?)

/**
 * First meetings. The first time a player ever sees something, the sky slows, the thing is ringed, and one line says what to do.
 * Each comes once in a lifetime, one at a time.
 */
object Meets {
    private fun star(s: Sim, on: (Float, Float, Float) -> Boolean, that: (Star) -> Boolean): Focus? {
        var best: Star? = null; var near = 1e9f
        for (i in s.stars.indices) { val o = s.stars[i]; if (o.dead || o.shown < 0.25f || !that(o) || !on(o.x, o.y, o.r)) continue; val d = hypot(o.x - s.x, o.y - s.y); if (d < near) { near = d; best = o } }
        return best?.let { Focus(star = it) }
    }
    private fun hunter(s: Sim, on: (Float, Float, Float) -> Boolean) = s.pack.all.firstOrNull { (it.mood == Hunter.Mood.STALK || it.mood == Hunter.Mood.AIM) && !it.locked && on(it.x, it.y, it.r) }?.let { Focus(hunter = it) }
    private fun step(s: Sim, p: Step) = s.level >= p.level && !s.training

    /** In the order in which they matter when two could come at once. */
    val all: List<Meet> = listOf(
        Meet(36, "NOW IT IS OPEN", "Fly right into it while the blue ring closes! The red lights over its head are the hits it can still take", false) { s, on -> s.pack.all.firstOrNull { it.mood == Hunter.Mood.TIRED && it.openLeft > 0.45f && it.life > 0 && on(it.x, it.y, it.r) }?.let { Focus(hunter = it) } },
        Meet(13, "THE HUNTER", "It aims a line at you, then it lunges. When the line turns solid, change what you do, and it misses. Then it is your turn") { s, on -> hunter(s, on) },
        Meet(19, "THE SERPENT", "It swims along the path you flew and gains on you. Breaking stars throws it back. Swing a full circle and you cut it") { s, on -> s.trail.it?.takeIf { !it.leaving && it.age > 0.5f && s.trail.let { q -> on(q.x(it.lag), q.y(it.lag), q.wide()) } }?.let { Focus(serpent = s.trail, pr = s.trail.wide() * 1.6f) } },
        Meet(37, "ITS HIDE HOLDS", "Bumping into it does nothing yet. Wait until it has lunged, or burst a star right beside it", false) { s, on -> s.pack.all.firstOrNull { it.bumped > 0f && it.mood == Hunter.Mood.STALK && on(it.x, it.y, it.r) }?.let { Focus(hunter = it) } },
        Meet(38, "THREE SIGNS", "Red, arrow down: it cost you mass. Gold, arrow up: you hurt it. Pale blue, a ring: nothing happened", false) { s, _ -> if (s.brushed) Focus(px = s.x, py = s.y, pr = s.radius * 1.4f) else null },
        Meet(9, "PULSAR", "Dashed line first, then a beam. Be out of that line when it fires") { s, on -> star(s, on) { it.kind == Kind.PULSAR } },
        Meet(10, "COMET", "It flies straight along its dashes, and never turns") { s, on -> star(s, on) { it.kind == Kind.COMET && it.delay <= 0f } },
        Meet(11, "ROGUE HOLE", "It pulls you in, and touching it is a crash. Swing wide around it, or hold a star to stay safe") { s, on -> star(s, on) { it.kind == Kind.WELL } },
        Meet(14, "THIS STAR WILL BLOW UP", "Red heat grows until it fills the circle, then it blows. Hold the star to stop the clock and rip it, or get out of the circle") { s, on -> star(s, on) { it.burning && it.fuse > 1.6f } },
        Meet(12, "PLATES", "They stand higher than its skin. The ring counts them in, so trust it") { s, on -> star(s, on) { it.plates } },
        Meet(8, "A DEAD MOON", "It follows the red line. Let go before it comes round to you") { s, on -> star(s, on) { it.host != null && it.host?.kind != Kind.GIANT } },
        Meet(7, "DEAD STAR", "Dark, with red cracks. Never food. Don't fly into it") { s, on -> star(s, on) { it.kind == Kind.CINDER && it.host == null } },
        Meet(1, "ARMORED STAR", "Don't hold to the end. Let go when the closing ring meets yours") { s, on -> star(s, on) { it.dense } },
        Meet(20, "THE GIANT", "Dive in, let go on the ring, turn back and dive again. Brushing past it costs nothing, only holding on too long does") { s, on -> giant(s, on, 0) },
        Meet(21, "THIS GIANT HAS A MOON", "Dive just after the moon has passed") { s, on -> giant(s, on, 1) },
        Meet(22, "THIS GIANT FIRES", "The dashed line comes first. Don't be in it") { s, on -> giant(s, on, 2) },
        Meet(23, "THIS GIANT HURLS COMETS", "Watch the dashes that start at its skin") { s, on -> giant(s, on, 3) },
        Meet(24, "THIS GIANT BREATHES", "While it glows it pulls you in faster. Trust the ring") { s, on -> giant(s, on, 4) },
        Meet(2, "TWIN STARS", "Rip one, then the other within 3 seconds, for a bonus", false) { s, on -> star(s, on) { it.twin != null } },
        Meet(4, "GHOST STAR", "You can only grab it while it glows", false) { s, on -> star(s, on) { it.ghost && it.lit } },
        Meet(30, "STARS DRIFT NOW", "Aim where a star is going, not where it is") { s, on -> if (step(s, Step.DRIFT)) star(s, on) { it.drifts && it.kind == Kind.SUN && !it.shard && !it.golden } else null },
        Meet(31, "HEAVY PAIR", "Two armored stars side by side. Let go of one, mind the other") { s, on -> if (step(s, Step.PAIRS)) star(s, on) { a -> a.dense && s.stars.any { it !== a && it.dense && !it.dead && hypot(it.x - a.x, it.y - a.y) < a.r + it.r + 6f } } else null },
        Meet(34, "TWO HUNTERS", "While you watch one, the other aims. Look for the second line") { s, on -> val two = s.pack.all.filter { (it.mood == Hunter.Mood.STALK || it.mood == Hunter.Mood.AIM) && on(it.x, it.y, it.r) }; if (two.size >= 2) Focus(hunter = two[0], other = two[1]) else null },
        Meet(33, "THE HUNTER HAS GROWN", "It takes three hits now, and waits less between lunges") { s, on -> if (step(s, Step.BOLD)) hunter(s, on) else null },
        Meet(5, "YOU ARE A BLACK HOLE", "Small stars are food now: just fly past them. Crashes cost you less", false) { s, _ -> if (s.blackHole) Focus(px = s.x, py = s.y, pr = s.radius * 1.4f) else null },
        Meet(16, "A GOLDEN STAR", "Rip it before it gets away: it holds a power", false) { s, on -> s.rare.golden?.takeIf { !it.dead && on(it.x, it.y, it.r) }?.let { Focus(star = it) } },
        Meet(18, "A WORMHOLE", "Fly through the blue ring to jump ahead", false) { s, on -> if (s.rare.open > 0.5f && on(s.rare.hx, s.rare.hy, 2f)) Focus(px = s.rare.hx, py = s.rare.hy, pr = 2.2f) else null },
        Meet(15, "STARFALL", "Fly into the sparks. Every one feeds you", false) { s, on -> star(s, on) { it.shard } },
        Meet(17, "ECLIPSE", "Every point counts three times until the light returns", false) { s, _ -> if (s.rare.now == Wonder.ECLIPSE) Focus(sky = true) else null },
        Meet(32, "THIN STARS", "Every star feeds you less from here on. Rip faster") { s, _ -> if (step(s, Step.THIN)) Focus(bar = true) else null },
        Meet(35, "THE STORM", "Every dive is quicker from here on. Trust the ring, not your habit") { s, _ -> if (step(s, Step.STORM)) Focus(sky = true) else null },
    )
    private fun giant(s: Sim, on: (Float, Float, Float) -> Boolean, i: Int): Focus? { val g = s.giant ?: return null; val here = if (s.setup.first != null) 0 else s.depth; return if (here == i && g.shown > 0.4f && hypot(g.x - s.x, g.y - s.y) - g.r < 26f && on(g.x, g.y, g.r * 0.4f)) Focus(star = g) else null }

    /** What the tutorial already taught. */
    val taught = listOf(1, 7, 13, 20, 36).fold(0L) { a, i -> a or (1L shl i) }
    /** The meeting that announces what a danger level or a wonder brings, so nothing is said twice. */
    fun of(p: Step) = when (p) { Step.HUNTER -> 13; Step.DRIFT -> 30; Step.PAIRS -> 31; Step.BURN -> 14; Step.THIN -> 32; Step.SERPENT -> 19; Step.BOLD -> 33; Step.RAIN -> 10; Step.PACK -> 34; Step.STORM -> 35 }
    fun of(w: Wonder) = 15 + w.ordinal

    /** Whoever played before these lessons existed has met what older builds had. Only what is newer, or was never seen, is still to come. */
    fun known(seen: Long, reached: Int): Long {
        var v = 1L shl 1 or (1L shl 7) or (1L shl 5) or (1L shl 20)
        for (i in listOf(2, 4, 8, 9, 10, 11, 12)) if (seen shr i and 1L == 1L) v = v or (1L shl i)
        for (g in 0..5) if (reached > g) v = v or (1L shl (20 + g))
        return v
    }
}
