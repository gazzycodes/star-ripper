package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.files.FileHandle
import com.uruj.starripper.PcmOut
import com.uruj.starripper.Platform
import com.uruj.starripper.StarRipper

class DesktopPlatform(private val sound: Boolean) : Platform {
    override fun openAudio(): PcmOut? {
        if (!sound) return null
        val d = Gdx.audio.newAudioDevice(48000, false)
        return object : PcmOut {
            override val rate = 48000
            override fun write(stereo: ShortArray, samples: Int) = d.writeSamples(stereo, 0, samples)
            override fun pause() {}
            override fun resume() {}
            override fun close() = d.dispose()
        }
    }
    override fun buzz(millis: Int, strength: Float) {}
    override fun share(png: FileHandle, text: String) { Gdx.app.log("share", "${png.file().absolutePath} $text") }
    override val refresh get() = 60f
    override fun wantFps(fps: Int) {}
    override val versionName = "desktop"
}

/** Play on a computer: mouse button or space bar. */
fun main() { Lwjgl3Application(StarRipper(DesktopPlatform(true)), Shots.config(486, 1080).apply { disableAudio(false); useVsync(true); setForegroundFPS(120) }) }
