package com.secq.app.data

/** Light or dark for SecQ's own screens. The lock screen always uses the dark look. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Accent color for buttons, switches and the pattern trail. */
enum class Accent {
    BLUE, TEAL, GREEN, PURPLE, PINK, ORANGE,

    /** Material You: colors taken from the wallpaper. Android 12 and newer only. */
    DYNAMIC;

    companion object {
        const val DYNAMIC_MIN_SDK = 31

        /** The accents this phone can show, in the order they appear in settings. */
        fun available(sdkInt: Int): List<Accent> =
            entries.filter { it != DYNAMIC || sdkInt >= DYNAMIC_MIN_SDK }
    }
}

/** What is behind the lock screen. */
enum class LockBackground {
    /** Dark grey, the default. */
    DARK,

    /** Pure black, which saves battery on OLED screens. */
    BLACK,

    /** The accent color fading into dark grey. */
    GRADIENT,

    /** The phone's own wallpaper, dimmed so the keypad stays readable. */
    WALLPAPER,
}

/** How the PIN keypad digits are drawn. */
enum class KeyStyle {
    /** Digits only, like most phone lock screens. */
    PLAIN,

    /** A thin circle around each digit. */
    OUTLINED,

    /** A filled, tinted circle behind each digit. */
    FILLED,
}

/** All look-and-feel settings. None of them are secret, so they live outside the credential store. */
data class Appearance(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.BLUE,
    val lockBackground: LockBackground = LockBackground.DARK,
    val keyStyle: KeyStyle = KeyStyle.PLAIN,
    val showClock: Boolean = false,
    /** Draws the lines and lit dots while the pattern is drawn on the lock screen. */
    val showPatternTrail: Boolean = true,
    /** Turns off the press highlight on PIN keys, so someone watching can't follow the taps. */
    val hideKeyAnimation: Boolean = false,
    val vibrateOnTouch: Boolean = true,
) {
    /** The accent actually shown: Material You falls back to blue on phones that lack it. */
    fun effectiveAccent(sdkInt: Int): Accent =
        if (accent == Accent.DYNAMIC && sdkInt < Accent.DYNAMIC_MIN_SDK) Accent.BLUE else accent

    companion object {
        val DEFAULT = Appearance()

        /** Reads a stored enum name, falling back to [default] for a missing or unknown value. */
        inline fun <reified T : Enum<T>> parse(name: String?, default: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: default
    }
}
