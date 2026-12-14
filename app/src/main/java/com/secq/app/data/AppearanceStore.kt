package com.secq.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Saves the [Appearance] settings. Kept in their own file, away from the credential and the
 * locked-app list, so a theme change never wakes the lock service's listener.
 */
class AppearanceStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(): Appearance {
        val d = Appearance.DEFAULT
        return Appearance(
            themeMode = Appearance.parse(string(KEY_THEME), d.themeMode),
            accent = Appearance.parse(string(KEY_ACCENT), d.accent),
            lockBackground = Appearance.parse(string(KEY_BACKGROUND), d.lockBackground),
            keyStyle = Appearance.parse(string(KEY_KEY_STYLE), d.keyStyle),
            showClock = bool(KEY_CLOCK, d.showClock),
            showPatternTrail = bool(KEY_TRAIL, d.showPatternTrail),
            hideKeyAnimation = bool(KEY_HIDE_ANIMATION, d.hideKeyAnimation),
            vibrateOnTouch = bool(KEY_VIBRATE, d.vibrateOnTouch),
        )
    }

    fun save(appearance: Appearance) = prefs.edit(commit = true) {
        putString(KEY_THEME, appearance.themeMode.name)
        putString(KEY_ACCENT, appearance.accent.name)
        putString(KEY_BACKGROUND, appearance.lockBackground.name)
        putString(KEY_KEY_STYLE, appearance.keyStyle.name)
        putBoolean(KEY_CLOCK, appearance.showClock)
        putBoolean(KEY_TRAIL, appearance.showPatternTrail)
        putBoolean(KEY_HIDE_ANIMATION, appearance.hideKeyAnimation)
        putBoolean(KEY_VIBRATE, appearance.vibrateOnTouch)
    }

    /** Applies [change] to the saved settings and returns the result. */
    fun update(change: (Appearance) -> Appearance): Appearance = synchronized(LOCK) {
        change(load()).also(::save)
    }

    // A damaged prefs file must not crash the lock screen.
    private fun string(key: String) = runCatching { prefs.getString(key, null) }.getOrNull()
    private fun bool(key: String, default: Boolean) =
        runCatching { prefs.getBoolean(key, default) }.getOrDefault(default)

    companion object {
        const val FILE = "secq_appearance"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ACCENT = "accent"
        private const val KEY_BACKGROUND = "lock_background"
        private const val KEY_KEY_STYLE = "key_style"
        private const val KEY_CLOCK = "show_clock"
        private const val KEY_TRAIL = "show_pattern_trail"
        private const val KEY_HIDE_ANIMATION = "hide_key_animation"
        private const val KEY_VIBRATE = "vibrate_on_touch"
        private val LOCK = Any()
    }
}
