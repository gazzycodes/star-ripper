package com.uruj.starripper

import com.badlogic.gdx.files.FileHandle

/** A place to write sound. Blocks while the device is busy, which paces the mixer. */
interface PcmOut {
    val rate: Int
    fun write(stereo: ShortArray, samples: Int)
    fun pause()
    fun resume()
    fun close()
}

/** What the game needs from the device it runs on. Later features (sign-in, leaderboards, a store) belong behind this too. */
interface Platform {
    fun openAudio(): PcmOut?
    /** A tap of the vibration motor. [strength] 0 to 1. */
    fun buzz(millis: Int, strength: Float)
    fun share(png: FileHandle, text: String)
    /** Screen updates per second right now. */
    val refresh: Float
    /** 0 asks for the fastest the screen can do. */
    fun wantFps(fps: Int)
    val versionName: String
    /** Sign-in, cloud, tables, a shop: nobody there yet. */
    val services: com.uruj.starripper.meta.Services get() = com.uruj.starripper.meta.Services.None
    /** How far opening the game has got. An empty string means it is open and drawing. */
    fun step(s: String) {}
    /** Changes when Android throws the graphics context away while the app is in the background. */
    fun graphicsId(): Long = 0L
}
