package com.uruj.starripper

import com.badlogic.gdx.Gdx

/** Settings and records. Everything stays on the phone. */
class Save {
    private val p = Gdx.app.getPreferences("starripper")
    var best: Long by L("best"); var bestTime: Int by I("bestTime"); var bestChain: Int by I("bestChain")
    var runs: Int by I("runs"); var stars: Int by I("stars"); var reached: Int by I("reached")
    /** How many times you ever let go in time. The slow-motion lesson stops after a few. */
    var timed: Int by I("timed"); var perfect: Int by I("perfect"); var giants: Int by I("giants")
    var music: Boolean by B("music", true); var sound: Boolean by B("sound", true); var buzz: Boolean by B("buzz", true)
    var shake: Boolean by B("shake", true); var fps: Boolean by B("fps", false); var saver: Boolean by B("saver", false)
    /** Sharpness the frame-rate guard settled on for this phone, in percent. 0 means not learned yet. */
    var sharp: Int by I("sharp4")

    fun flush() = p.flush()

    private inner class L(val k: String) { operator fun getValue(t: Any?, q: Any?) = p.getLong(k, 0L); operator fun setValue(t: Any?, q: Any?, v: Long) { p.putLong(k, v) } }
    private inner class I(val k: String) { operator fun getValue(t: Any?, q: Any?) = p.getInteger(k, 0); operator fun setValue(t: Any?, q: Any?, v: Int) { p.putInteger(k, v) } }
    private inner class B(val k: String, val d: Boolean) { operator fun getValue(t: Any?, q: Any?) = p.getBoolean(k, d); operator fun setValue(t: Any?, q: Any?, v: Boolean) { p.putBoolean(k, v) } }
}
