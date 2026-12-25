package com.uruj.starripper.sim

/**
 * What each danger level adds to the sky. The level climbs while you fly and you always see it: nothing about a run gets harder in secret.
 * After the last step every level makes all of it a little faster.
 */
enum class Step(val level: Int, val title: String, val line: String) {
    HUNTER(2, "A HUNTER COMES", "Burst a star beside it, or trick it into one"),
    DRIFT(3, "STARS DRIFT", "Nothing stands still from here on"),
    PAIRS(4, "HEAVY PAIRS", "Armored stars come in twos"),
    BURN(5, "STARS BURN OUT", "When a red ring closes on one, rip it or get away"),
    SERPENT(6, "THE SERPENT", "It swims in your trail. Swing a full circle and cut it"),
    THIN(7, "THIN STARS", "Every star feeds you less from here on"),
    RAIN(8, "COMET RAIN", "Comets cross the sky. Watch their dashes"),
    PACK(9, "TWO HUNTERS", "While you watch one, the other aims"),
    STORM(10, "THE STORM", "Every dive is quicker, and it only gets worse"),
    BOLD(11, "THE HUNTER GROWS", "It takes three hits now, and it waits less");

    companion object { fun at(level: Int) = values().firstOrNull { it.level == level } }
}

/** The numbers behind the levels. */
object Heat {
    const val SECONDS = 9.0f              // of flight for one level
    const val IN_FIGHT = 0.4f             // the climb is slower while a giant is awake
    const val RELIEF = 1.8f               // a beaten giant calms the sky by this much
    const val PER_GALAXY = 1.6f           // where a later start begins: about where you would be if you had flown there
    const val PAYS = 0.10                 // more points with every level

    fun start(depth: Int, hard: Boolean) = 1f + PER_GALAXY * depth + (if (hard) 2.0f else 0f)
    /** What a crash leaves you. The words under your score always say how many you can take. */
    fun keep(level: Int) = (Tuning.HIT_KEEP - 0.032f * (level - 1) - 0.018f * maxOf(0, level - 6)).coerceAtLeast(0.18f)
    fun drift(level: Int) = 1.4f + 0.50f * (level - 3)
    fun armor(level: Int) = 0.025f * (level - 1)
    fun pace(level: Int) = 1f + 0.06f * maxOf(0, level - Step.STORM.level + 1)
    /** What a star is worth to you. */
    fun food(level: Int) = if (level < Step.THIN.level) 1f else (0.625f - 0.075f * (level - Step.THIN.level)).coerceAtLeast(0.18f)
    fun comets(level: Int) = if (level < Step.RAIN.level) 0f else 0.70f + 0.12f * (level - 8)

    /** Seconds a star burns once you are near, and the share of stars that do. */
    fun fuse(level: Int) = (5.2f - 0.30f * (level - 5)).coerceAtLeast(2.8f)
    fun burning(level: Int) = if (level < Step.BURN.level) 0f else (0.40f + 0.05f * (level - 5)).coerceAtMost(0.75f)
    const val FUSE_WARN = 3.2f
    const val NOVA_REACH = 7.0f           // beyond the star's own size
    const val NOVA_KEEP = 0.68f

    fun hunters(level: Int) = if (level < Step.HUNTER.level) 0 else if (level < Step.PACK.level) 1 else if (level < 13) 2 else 3
    fun hunterLife(level: Int) = if (level < Step.BOLD.level) 2 else if (level < 14) 3 else 4
    const val BITE_KEEP = 0.60f
}
