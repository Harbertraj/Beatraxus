package com.beatraxus.app.ui.utils

import android.os.SystemClock

/** Lets one tap through, then ignores the rest for [windowMs]. */
class TapGuard(private val windowMs: Long) {
    private var lastAllowed: Long? = null

    fun allow(nowMs: Long): Boolean {
        val last = lastAllowed
        if (last != null && nowMs - last < windowMs) return false
        lastAllowed = nowMs
        return true
    }
}

/** Longer than the system double-tap time and the screen transitions that leave an old back button on screen. */
private val backTaps = TapGuard(windowMs = 600L)

/**
 * Wraps the click of a back or close button so a double tap goes back only once. All back buttons share one guard:
 * after a screen changes, the second tap often lands on the back button of the screen underneath.
 */
fun guardedBack(action: () -> Unit): () -> Unit = {
    if (backTaps.allow(SystemClock.uptimeMillis())) action()
}
