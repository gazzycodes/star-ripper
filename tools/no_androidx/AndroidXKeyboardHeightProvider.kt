package com.badlogic.gdx.backends.android.keyboardheight

import android.app.Activity

/**
 * Only for tools/local_apk.sh: stands in for libGDX's class of the same name, which needs AndroidX.
 * The game never opens a keyboard, so there is no height to report.
 */
class AndroidXKeyboardHeightProvider(activity: Activity) : KeyboardHeightProvider {
    override fun start() {}
    override fun close() {}
    override fun setKeyboardHeightObserver(observer: KeyboardHeightObserver?) {}
    override fun getKeyboardLandscapeHeight() = 0
    override fun getKeyboardPortraitHeight() = 0
}
