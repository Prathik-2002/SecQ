package com.secq.app.ui

import android.app.Activity
import android.view.WindowManager

/**
 * Blocks screenshots and screen recording of this screen and blanks its preview in recent apps,
 * so a PIN, pattern or the list of locked apps can't be captured.
 */
fun Activity.secureWindow() {
    window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
}
