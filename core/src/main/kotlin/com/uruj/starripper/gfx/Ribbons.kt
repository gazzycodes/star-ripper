package com.uruj.starripper.gfx

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.utils.Disposable

/** Smooth bands of light. Several are packed into one upload and drawn by range. */
class Ribbons : Disposable {
    companion object { private const val F = 9; private const val MAXV = 9000 }
    private val v = FloatArray(MAXV * F)
    private var n = 0
    private val mesh = Mesh(false, MAXV, 0, Gl.attr(2, "a_pos"), Gl.attr(4, "a_uv"), Gl.attr(3, "a_color"))
    private val shader = Gl.shader("ribbon", "ribbon")
    private class Range(var from: Int, var count: Int, var kind: Float, var flow: Float)
    private val ranges = ArrayList<Range>()
    private var open: Range? = null

    var pix = 0.03f; var over = 0f; var grey = 0f
    fun begin() { n = 0; ranges.clear() }
    fun start(kind: Float, flow: Float = 0f) { open = Range(n / F, 0, kind, flow) }

    fun point(x: Float, y: Float, nx: Float, ny: Float, half: Float, along: Float, age: Float, k: Float, r: Float, g: Float, b: Float) {
        if (n + 2 * F > v.size) return
        side(x + nx * half, y + ny * half, along, 1f, age, k, r, g, b)
        side(x - nx * half, y - ny * half, along, -1f, age, k, r, g, b)
    }

    private fun side(x: Float, y: Float, along: Float, across: Float, age: Float, k: Float, r: Float, g: Float, b: Float) {
        v[n] = x; v[n + 1] = y; v[n + 2] = along; v[n + 3] = across; v[n + 4] = age; v[n + 5] = k; v[n + 6] = r; v[n + 7] = g; v[n + 8] = b
        n += F
    }

    fun end() { open?.let { it.count = n / F - it.from; if (it.count >= 4) ranges += it }; open = null }

    fun draw(noise: com.badlogic.gdx.graphics.Texture, time: Float, cx: Float, cy: Float, hw: Float, hh: Float) {
        if (ranges.isEmpty()) return
        mesh.setVertices(v, 0, n)
        shader.bind(); noise.bind(0)
        shader.setUniformi("u_noise", 0); shader.setUniformf("u_time", time); shader.setUniformf("u_pix", pix); shader.setUniformf("u_over", over); shader.setUniformf("u_grey", grey)
        shader.setUniformf("u_cam", cx, cy); shader.setUniformf("u_half", hw, hh)
        for (r in ranges) {
            shader.setUniformf("u_kind", r.kind); shader.setUniformf("u_flow", r.flow)
            mesh.render(shader, GL20.GL_TRIANGLE_STRIP, r.from, r.count)
        }
    }

    override fun dispose() { mesh.dispose(); shader.dispose() }
}
