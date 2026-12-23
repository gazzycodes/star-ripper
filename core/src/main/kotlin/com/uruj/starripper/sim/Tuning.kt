package com.uruj.starripper.sim

/** Every number that decides how the game feels, in one place. Distances are world units; the view is about 22 wide at the start. */
object Tuning {
    const val DT = 1f / 120f

    // --- you
    const val START_MASS = 12f
    const val STARVE_MASS = 3f
    const val HIT_KEEP = 0.5f
    const val HIT_KILL_MASS = 11f         // one touch ends you while you are small
    const val BLACK_HOLE_MASS = 46f
    const val BLACK_HOLE_LOST = 30f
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
    const val LATCH_RANGE = 9.8f         // gap to the star's surface
    const val SWING_BASE = 16f
    const val SWING_CLOSE = 13f           // extra speed when you skim the surface
    const val MAX_SPIN = 6.6f             // radians per second, keeps the release timeable
    const val SPIRAL = 2.3f              // how eagerly the swing falls inward
    const val SPIRAL_MAX = 15f

    // --- ripping
    const val RIP_RANGE = 2.6f
    const val RIP_RATE = 1.9f
    const val SKIM_GAP = 0.34f

    // --- hunger
    const val HUNGER_BASE = 0.62f
    const val HUNGER_SHARE = 0.026f
    const val HUNGER_GROWS = 0.018f       // per second of the run

    // --- chain
    const val CHAIN_TIME = 4.2f
    const val CHAIN_TIME_MIN = 2.4f

    fun playerRadius(mass: Float) = 0.42f * Math.pow((mass / 10f).toDouble(), 0.45).toFloat()
    fun viewWidth(mass: Float): Float {
        val l = (Math.log((mass / 10f).coerceAtLeast(1f).toDouble()) / Math.log(2.0)).toFloat()
        return 22f * (1f + 0.105f * l)
    }
}
