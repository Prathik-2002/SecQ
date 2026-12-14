package com.secq.app.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.WindowManager
import androidx.annotation.ColorInt
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.isVisible
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.secq.app.R
import com.secq.app.data.Accent
import com.secq.app.data.Appearance
import com.secq.app.data.AppearanceStore
import com.secq.app.data.LockBackground
import com.secq.app.data.ThemeMode
import com.secq.app.databinding.ActivityLockBinding

/** Turns the saved [Appearance] into themes, colors and window settings. */
object Theming {

    private val sdk get() = Build.VERSION.SDK_INT

    fun nightMode(mode: ThemeMode): Int = when (mode) {
        ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
    }

    /** Sets light / dark for the whole app. AppCompat recreates open screens if it changed. */
    fun applyNightMode(context: Context, appearance: Appearance = AppearanceStore(context).load()) {
        val mode = nightMode(appearance.themeMode)
        if (AppCompatDelegate.getDefaultNightMode() != mode) AppCompatDelegate.setDefaultNightMode(mode)
    }

    /** Whether dynamic (wallpaper) colors can be shown on this phone. */
    fun dynamicColorsAvailable() = sdk >= Accent.DYNAMIC_MIN_SDK && DynamicColors.isDynamicColorAvailable()

    @StyleRes
    fun accentOverlay(accent: Accent, dark: Boolean): Int = when (accent) {
        Accent.TEAL -> if (dark) R.style.ThemeOverlay_SecQ_Accent_Teal_Dark else R.style.ThemeOverlay_SecQ_Accent_Teal
        Accent.GREEN -> if (dark) R.style.ThemeOverlay_SecQ_Accent_Green_Dark else R.style.ThemeOverlay_SecQ_Accent_Green
        Accent.PURPLE -> if (dark) R.style.ThemeOverlay_SecQ_Accent_Purple_Dark else R.style.ThemeOverlay_SecQ_Accent_Purple
        Accent.PINK -> if (dark) R.style.ThemeOverlay_SecQ_Accent_Pink_Dark else R.style.ThemeOverlay_SecQ_Accent_Pink
        Accent.ORANGE -> if (dark) R.style.ThemeOverlay_SecQ_Accent_Orange_Dark else R.style.ThemeOverlay_SecQ_Accent_Orange
        Accent.BLUE, Accent.DYNAMIC ->
            if (dark) R.style.ThemeOverlay_SecQ_Accent_Blue_Dark else R.style.ThemeOverlay_SecQ_Accent_Blue
    }

    /** A swatch color for the accent picker. */
    @ColorInt
    fun swatchColor(context: Context, accent: Accent): Int {
        if (accent == Accent.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return context.getColor(android.R.color.system_accent1_500)
        }
        return Color.parseColor(
            when (accent) {
                Accent.TEAL -> "#006A6A"
                Accent.GREEN -> "#3B6939"
                Accent.PURPLE -> "#6750A4"
                Accent.PINK -> "#984061"
                Accent.ORANGE -> "#8B5000"
                Accent.BLUE, Accent.DYNAMIC -> "#2B5FB8"
            }
        )
    }

    /**
     * Applies the accent to one of SecQ's own screens. Call before `super.onCreate`, so every
     * view is inflated with it. Returns the appearance it used.
     */
    fun applyAppTheme(activity: Activity): Appearance = applyAccent(activity, dark = false)

    /** Same for the lock screen, which always uses the dark colors. */
    fun applyLockTheme(activity: Activity): Appearance = applyAccent(activity, dark = true)

    private fun applyAccent(activity: Activity, dark: Boolean): Appearance {
        val appearance = AppearanceStore(activity).load()
        val accent = appearance.effectiveAccent(sdk)
        activity.theme.applyStyle(accentOverlay(accent, dark), true)
        if (accent == Accent.DYNAMIC && dynamicColorsAvailable()) DynamicColors.applyToActivityIfAvailable(activity)
        return appearance
    }

    /** What decides the colors of an already open SecQ screen; if it changes, recreate it. */
    fun appThemeKey(appearance: Appearance) = appearance.effectiveAccent(sdk)

    /**
     * Applies the lock screen settings: background, clock and keypad style. Used by the real lock
     * screen and by its preview, so both look the same.
     */
    fun styleLockScreen(activity: Activity, binding: ActivityLockBinding, input: CredentialInput, appearance: Appearance) {
        val window = activity.window
        val root = binding.root
        val surface = MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface)
        when (appearance.lockBackground) {
            LockBackground.DARK -> {
                root.background = ColorDrawable(surface)
                setBars(activity, surface, surface)
            }
            LockBackground.BLACK -> {
                root.background = ColorDrawable(Color.BLACK)
                window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
                setBars(activity, Color.BLACK, Color.BLACK)
            }
            LockBackground.GRADIENT -> {
                val top = MaterialColors.getColor(root, com.google.android.material.R.attr.colorPrimaryContainer)
                root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, surface, surface))
                setBars(activity, top, surface)
            }
            LockBackground.WALLPAPER -> {
                // The system draws the wallpaper behind this (still opaque, still secure) window;
                // a dark scrim on top keeps the keypad readable. No storage permission needed.
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                root.background = ColorDrawable(WALLPAPER_SCRIM)
                setBars(activity, Color.TRANSPARENT, Color.TRANSPARENT)
            }
        }
        if (appearance.lockBackground != LockBackground.WALLPAPER) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        }
        binding.clockGroup.isVisible = appearance.showClock
        // The clock heads the screen instead of the small lock icon, which also saves room.
        binding.lockIcon.isVisible = !appearance.showClock
        input.applyAppearance(appearance, onLockScreen = true)
    }

    @Suppress("DEPRECATION")
    private fun setBars(activity: Activity, @ColorInt status: Int, @ColorInt navigation: Int) {
        activity.window.statusBarColor = status
        activity.window.navigationBarColor = navigation
    }

    /** ~65% black over the wallpaper. */
    private const val WALLPAPER_SCRIM = 0xA6000000.toInt()
}
