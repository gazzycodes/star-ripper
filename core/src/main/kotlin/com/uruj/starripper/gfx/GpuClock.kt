package com.uruj.starripper.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.GL30
import com.badlogic.gdx.graphics.glutils.GLVersion
import com.badlogic.gdx.utils.BufferUtils

/**
 * Asks the graphics chip itself how long each part of a frame takes, one part per frame, so it costs next to nothing.
 * Only for the flight log, and only where the chip offers it. Without it nobody can tell from a slow frame what was slow.
 */
class GpuClock private constructor() {
    companion object {
        val PARTS = arrayOf("clouds", "scene", "bend", "glow", "film")
        private const val ELAPSED = 0x88BF          // GL_TIME_ELAPSED, the same number on phones and computers
        fun open(): GpuClock? = try {
            val es = Gdx.graphics.glVersion.type == GLVersion.Type.GLES
            if (Gdx.gl30 == null || es && !Gdx.graphics.supportsExtension("GL_EXT_disjoint_timer_query")) null
            else { while (Gdx.gl.glGetError() != GL20.GL_NO_ERROR) { /* not ours */ }; GpuClock().takeIf { Gdx.gl.glGetError() == GL20.GL_NO_ERROR } }
        } catch (_: Throwable) { null }
    }

    private val many = 8
    private val ids = IntArray(many).also { Gdx.gl30.glGenQueries(many, it, 0) }
    private val asked = IntArray(many) { -1 }          // which part each open question is about
    private val answer = BufferUtils.newIntBuffer(1)
    private val sum = DoubleArray(PARTS.size); private val n = IntArray(PARTS.size)
    private var turn = 0; private var next = 0; private var running = -1; private var broken = false

    /** A part begins. */
    fun from(part: Int) {
        if (broken || part != turn || running >= 0 || asked[next] >= 0) return
        Gdx.gl30.glBeginQuery(ELAPSED, ids[next]); running = next; asked[next] = part
    }

    /** It ends. */
    fun to(part: Int) {
        if (running < 0 || asked[running] != part) return
        Gdx.gl30.glEndQuery(ELAPSED); running = -1; next = (next + 1) % many
    }

    /** Once per frame, when everything is drawn: collects the answers that have come in. */
    fun collect() {
        if (broken) return
        if (running >= 0) { Gdx.gl30.glEndQuery(ELAPSED); asked[running] = -1; running = -1 }
        turn = (turn + 1) % PARTS.size
        for (i in ids.indices) {
            if (asked[i] < 0) continue
            answer.clear(); Gdx.gl30.glGetQueryObjectuiv(ids[i], GL30.GL_QUERY_RESULT_AVAILABLE, answer); if (answer.get(0) == 0) continue
            answer.clear(); Gdx.gl30.glGetQueryObjectuiv(ids[i], GL30.GL_QUERY_RESULT, answer)
            val ms = (answer.get(0).toLong() and 0xFFFFFFFFL) / 1e6; val p = asked[i]; asked[i] = -1
            if (ms < 200.0) { sum[p] += ms; n[p]++ }
        }
        if (Gdx.gl.glGetError() != GL20.GL_NO_ERROR) broken = true
    }

    /** What came out since the last time it was asked, in milliseconds. A part that did not run counts nothing. */
    fun report(): String {
        if (broken || n.sum() == 0) return ""
        val frames = n.max()
        val each = PARTS.indices.map { if (n[it] == 0) 0.0 else sum[it] / frames }
        val s = "gpu %.1f ms (".format(java.util.Locale.ROOT, each.sum()) + PARTS.indices.joinToString(", ") { "${PARTS[it]} %.1f".format(java.util.Locale.ROOT, each[it]) } + ")"
        sum.fill(0.0); n.fill(0)
        return s
    }
}
