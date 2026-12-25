package com.uruj.starripper.android

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import com.uruj.starripper.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Remembers why the game last died, on the phone only. Nothing is ever sent.
 * Two traces are kept: the error itself, and how far opening got, which still tells something when a graphics driver takes the whole app down.
 */
object Crash {
    private fun report(c: Context) = File(c.filesDir, "last-crash.txt")
    private fun step(c: Context) = File(c.filesDir, "opening.txt")

    fun install(c: Context) {
        val app = c.applicationContext
        val before = Thread.getDefaultUncaughtExceptionHandler()
        if (before is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, before))
    }

    private class Handler(val app: Context, val before: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            try {
                val w = StringWriter(); e.printStackTrace(PrintWriter(w))
                report(app).writeText("Thread: ${t.name}\nStep: ${lastStep(app)}\n\n$w".take(12000))
            } catch (_: Throwable) {}
            before?.uncaughtException(t, e)
        }
    }

    /** Marks progress while the game opens. Cleared by [opened] once the first pictures are on screen. */
    fun step(c: Context, s: String) { try { step(c).writeText(s) } catch (_: Throwable) {}; Log.i("StarRipper", "SR step $s") }
    fun opened(c: Context) { step(c).delete() }
    private fun lastStep(c: Context) = try { step(c).takeIf { it.exists() }?.readText() ?: "playing" } catch (_: Throwable) { "?" }

    /** The text to show, or null when the last run ended well. */
    fun pending(c: Context): String? {
        val r = report(c); val s = step(c)
        if (!r.exists() && !s.exists()) return null
        // an update that arrives while the game is opening shuts it down, and so does a clean new install over it: nobody crashed
        if (!r.exists() && updatedSince(c, s.lastModified())) { s.delete(); return null }
        val body = if (r.exists()) r.readText() else {
            val why = exitReason(c)
            // leaving the app while it is still opening isn't a crash
            if (why == null) { s.delete(); return null }
            "The game closed while opening, at step: ${s.readText()}\n$why"
        }
        return "Star Ripper ${BuildConfig.VERSION_NAME}\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.firstOrNull()}\n$body"
    }
    private fun updatedSince(c: Context, at: Long) = try { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime >= at } catch (_: Throwable) { false }
    fun clear(c: Context) { report(c).delete(); step(c).delete() }

    private fun exitReason(c: Context): String? {
        if (Build.VERSION.SDK_INT < 30) return "Android gave no reason."
        val i = try { (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getHistoricalProcessExitReasons(c.packageName, 0, 1).firstOrNull() } catch (_: Throwable) { null } ?: return null
        val name = when (i.reason) {
            ApplicationExitInfo.REASON_CRASH -> "crash"; ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"; ApplicationExitInfo.REASON_ANR -> "not responding"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"; ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"; ApplicationExitInfo.REASON_SIGNALED -> "killed by signal ${i.status}"
            else -> return null
        }
        return "Android says: $name. ${i.description ?: ""}"
    }
}
