package com.uruj.starripper.android

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The door. Normally it goes straight to the game. After a crash it stops here first, with plain Android views, so it works even when the graphics don't. */
class StartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Crash.install(this)
        if (!isTaskRoot && intent.action == Intent.ACTION_MAIN) { finish(); return }      // the game is already open behind this
        val text = Crash.pending(this)
        if (text == null) play() else show(text)
    }

    private fun play() { startActivity(Intent(this, MainActivity::class.java).apply { intent.extras?.let { putExtras(it) } }); finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }

    private fun show(text: String) {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        fun label(s: String, size: Float, c: Int, bold: Boolean = false) = TextView(this).apply { this.text = s; textSize = size; setTextColor(c); if (bold) setTypeface(typeface, Typeface.BOLD) }
        fun button(s: String, fill: Int, ink: Int, act: (Button) -> Unit) = Button(this).apply {
            this.text = s; isAllCaps = false; textSize = 18f; setTextColor(ink); setTypeface(typeface, Typeface.BOLD); stateListAnimator = null
            background = GradientDrawable().apply { cornerRadius = 100f * d; setColor(fill); setStroke(px(2), Color.rgb(255, 160, 80)) }
            setOnClickListener { act(this) }
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(8, 5, 20)); setPadding(px(24), px(56), px(24), px(40)); gravity = Gravity.CENTER_HORIZONTAL }
        box.addView(label("Star Ripper crashed last time", 24f, Color.rgb(255, 238, 220), true))
        box.addView(label("Copy this report and paste it to Claude. It stays on your phone until you do.", 16f, Color.rgb(205, 200, 235)).apply { setPadding(0, px(10), 0, px(16)) })
        // buttons sit above the report, which can be long
        val row = LinearLayout.LayoutParams(MATCH_PARENT, px(58)).apply { bottomMargin = px(12) }
        box.addView(button("Copy report", Color.rgb(255, 122, 40), Color.rgb(25, 8, 12)) {
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Star Ripper crash", text)); it.text = "Copied"
        }, row)
        box.addView(button("Open the game", Color.rgb(28, 20, 56), Color.WHITE) { Crash.clear(this); play() }, row)
        val scroll = ScrollView(this).apply { addView(label(text, 12f, Color.rgb(170, 165, 205)).apply { typeface = Typeface.MONOSPACE; setTextIsSelectable(true) }); setPadding(0, px(10), 0, 0) }
        box.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(box)
    }
}
