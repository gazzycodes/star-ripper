package com.uruj.starripper.sim

/** Every number that decides how the game feels, in one place. Distances are world units; the view is about 22 wide at the start. */
object Tuning {
    const val DT = 1f / 120f

    // --- you
    const val START_MASS = 14f
    const val STARVE_MASS = 3f
    const val HIT_KEEP = 0.5f
    const val HIT_CAP = 26f               // however big you were, a crash leaves you no more than this
    const val HIT_KILL_MASS = 7f          // a hit that would leave less than this ends the run
    const val BLACK_HOLE_MASS = 46f
    const val BLACK_HOLE_LOST = 28f
    const val NEUTRON_MASS = 24f

    // --- free flight
    const val CRUISE = 15.5f
    const val FLING_KEEP = 0.85f          // how fast a fling settles back to cruise, per second
    const val FLING_BOOST = 1.14f
    const val BURST_BOOST = 1.22f
    const val MAX_SPEED = 46f
    const val PULL = 7.5f                 // how much stars bend your path when you aren't holding
    const val AIM_ASSIST = 0.21f          // radians a release may be nudged toward a star

    // --- the swing
    const val LATCH_RANGE = 9.8f          // gap to the star's surface
    const val SWING_BASE = 16f
    const val SWING_CLOSE = 13f           // extra speed when you skim the surface
    const val MAX_SPIN = 6.6f             // radians per second, keeps the release timeable
    const val SPIRAL = 2.3f               // how eagerly the swing falls inward
    const val SPIRAL_MAX = 15f
    const val SETTLE = 0.45f              // no grab can hit the surface sooner than this

    // --- the dive: a star too big to finish in one hold
    const val DIVE_ZONE = 3.9f            // from here down the fall is slow and even, so it can be read
    const val DIVE_SPEED = 3.1f           // about 1.25 s from the edge of the zone to the surface
    const val GRACE = 0.07f               // you may be this late: fingers and screens lag

    // seconds before the surface at which letting go counts as...
    const val PERFECT = 0.17f
    const val GREAT = 0.38f
    const val GOOD = 0.70f
    const val PERFECT_FEEDS = 2.5f        // seconds without hunger after a perfect one
    const val WARN = 1.0f                 // the ring appears
    /** The "let go" cue: a reaction from here lands in GREAT. A little less generous in every galaxy, never less than a person needs. */
    fun now(depth: Int) = (0.50f - 0.035f * depth).coerceAtLeast(0.36f)

    // --- ripping
    const val RIP_RANGE = 2.6f
    const val RIP_RATE = 1.9f

    // --- hunger
    const val HUNGER_BASE = 0.62f
    const val HUNGER_SHARE = 0.032f
    const val HUNGER_DEPTH = 0.50f        // more per galaxy
    const val HUNGER_TIME = 0.024f        // per second of the run
    const val HUNGER_GROWS = 0.014f       // per second spent in one galaxy: no dawdling

    // --- chain
    const val CHAIN_TIME = 4.2f
    const val CHAIN_TIME_MIN = 2.4f

    // --- beams (pulsars and the last giant)
    const val BEAM_LENGTH = 12f
    const val BEAM_HALF = 0.55f
    const val BEAM_KEEP = 0.80f           // mass left after a beam touches you

    fun playerRadius(mass: Float) = 0.42f * Math.pow((mass / 10f).toDouble(), 0.45).toFloat()
    fun viewWidth(mass: Float): Float {
        val l = (Math.log((mass / 10f).coerceAtLeast(1f).toDouble()) / Math.log(2.0)).toFloat()
        return 22f * (1f + 0.105f * l)
    }
    /** How many hits you live through from here. */
    fun afterHit(mass: Float, keep: Float = HIT_KEEP) = Math.min(mass * keep, HIT_CAP * keep / HIT_KEEP)
    fun hitsLeft(mass: Float, keep: Float = HIT_KEEP): Int { var m = mass; var n = 0; while (n < 6) { m = afterHit(m, keep); if (m < HIT_KILL_MASS) break; n++ }; return n }
    /** The mass under which the next hit ends the run. */
    fun fatalBelow(keep: Float = HIT_KEEP) = HIT_KILL_MASS / keep
}
