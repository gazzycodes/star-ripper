package com.uruj.starripper.sim

import java.util.Random

/**
 * What lies behind the map. Every run finds its own skies here: two dangers that never met before, a giant that fights in two ways,
 * a law of its own, and colours nobody has seen. The same run always finds the same ones, so a replay shows what you saw.
 */
object Beyond {
    private val first = listOf("ASH", "DAWN", "DUSK", "EMBER", "FROST", "GLASS", "HUSH", "IRON", "IVORY", "LONG", "MIRROR", "MOON", "NIGHT", "OPAL", "RIVEN", "ROSE", "SALT", "SILK", "STILL", "STORM", "THORN", "VIOLET", "WANDER", "WINTER")
    private val last = listOf("DEEP", "DRIFT", "FALL", "FIELD", "GATE", "HOLLOW", "MERE", "REACH", "REST", "SEA", "SHORE", "SONG", "SPIRE", "TIDE", "VALE", "WAKE", "WATCH")

    /** The five dangers, each with its own words, and the five ways a giant can fight. */
    private val dangers = listOf("Twin stars", "Pulsars", "Comets", "Rogue holes", "Ghost stars")
    private val fights = listOf("A moon circles it", "It fires beams", "It hurls comets", "It breathes", "Plates circle it")
    /** A moon and plates both circle, and two things to count at once is one too many. */
    private fun clash(a: Int, b: Int) = a == b || (a == 0 && b == 4) || (a == 4 && b == 0)
    /** The law of a sky. The first ones you meet out there are the ones that feel new. */
    private val laws = listOf(Twist.CURRENT, Twist.TITANS, Twist.SWARM, Twist.WONDERS, Twist.HUNTED)
    private val harder = listOf(Twist.QUICK, Twist.DARK, Twist.REGROW, Twist.ARMOR, Twist.THIN, Twist.DRIFT, Twist.HUNTED)

    /** [n] counts from 0, the first sky behind the map. */
    fun sky(n: Int, seed: Long): Galaxy {
        val dice = Random(seed * 6364136223846793005L + 1442695040888963407L)
        // drawn from a shuffled deck, so neighbours always differ
        fun <T> deck(l: List<T>) = l.shuffled(dice)
        val law = deck(laws); val hue0 = dice.nextFloat(); val shapes = deck(listOf(6f, 7f, 0f, 1f, 2f, 3f, 4f, 5f)).let { s -> s.sortedBy { if (it > 5.5f) 0 else 1 } }
        val names = deck(first); val ends = deck(last); val pairs = deck((0..4).flatMap { a -> (a + 1..4).map { a to it } }); val duels = deck((0..4).flatMap { a -> (0..4).filter { !clash(a, it) && a < it }.map { a to it } })
        val r = Random(seed * 31 + n * 7919L + 5); r.nextInt()

        val (a, b) = pairs[n % pairs.size]; val main = if (r.nextBoolean()) a else b
        fun share(i: Int, much: Float, some: Float) = if (i == main) much else if (i == a || i == b) some else 0f
        val (f, g) = duels[n % duels.size]
        val twists = (listOf(law[n % law.size]) + (0 until (1 + n / 3).coerceAtMost(4)).map { harder[(n * 3 + it * 2 + (hue0 * 7).toInt()) % harder.size] }).distinct()

        val h = hue0 + n * 0.381966f                                  // the golden angle: colours never come back soon
        val twin = h + 0.36f + 0.16f * r.nextFloat()
        val dim = if (shapes[n % shapes.size] > 3.5f && shapes[n % shapes.size] < 5.5f) 0.85f else 1f
        val name = names[n % names.size].let { p -> val q = ends[(n + n / names.size) % ends.size]; if (p.length + q.length <= 9) p + q else "$p $q" }
        val words = dangers[a] + " and " + dangers[b].lowercase() + " in one sky"
        return Galaxy(name, words, deep = colour(gas(h) + 0.05f, 0.70f, 0.016f), gasA = colour(gas(h), 0.88f, 0.32f * dim), gasB = colour(gas(twin), 0.86f, 0.32f * dim), hot = colour(gas(h) + 0.07f, 0.62f, 1.0f),
            shape = shapes[n % shapes.size], stars = listOf(colour(twin + 0.04f, 0.80f, 1f), colour(h + 0.06f, 0.78f, 1f), colour(h + 0.66f, 0.74f, 1f), colour(twin + 0.17f, 0.45f, 1f), colour(h - 0.08f, 0.85f, 1f)),
            giant = colour(h + 0.03f, 0.80f, 1f), quota = (15 + r.nextInt(4) + n / 3).coerceAtMost(24), layers = (7 + n / 3).coerceAtMost(10), cinders = 0.13f,
            twins = share(0, 0.36f, 0.20f), pulsars = share(1, 0.26f, 0.15f), giantMoon = f == 0 || g == 0, giantBeams = f == 1 || g == 1,
            comets = share(2, 1f, 0.6f), wells = share(3, 0.20f, 0.11f), ghosts = share(4, 0.45f, 0.25f), giantHurls = f == 2 || g == 2, giantBreathes = f == 3 || g == 3, giantPlates = f == 4 || g == 4,
            fight = fights[f] + ", and " + fights[g].replaceFirstChar { it.lowercase() }, key = r.nextInt(11) - 5, twists = twists)
    }

    /** Clouds stay away from yellow, which turns to mud in the dark. */
    private fun gas(h: Float) = 0.33f + ((h % 1f) + 1f) % 1f * 0.74f
    /** Hue, how pure, how bright. In linear light, where pure blues need a little help to be seen. */
    fun colour(hue: Float, pure: Float, v: Float): Rgb {
        val h = ((hue % 1f) + 1f) % 1f * 6f
        fun c(o: Float): Float { val k = (h + o) % 6f; val x = (kotlin.math.abs(k - 3f) - 1f).coerceIn(0f, 1f); val w = 1f - pure * (1f - x); return v * w * w }
        val r = c(0f); val g = c(4f); val b = c(2f)
        val lift = (0.30f - (0.5f * r + 0.7f * g + 0.25f * b) / v).coerceAtLeast(0f) * 0.35f * v
        return Rgb(r + lift, g + lift, b)
    }
}
