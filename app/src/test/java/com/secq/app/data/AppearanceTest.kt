package com.secq.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {

    @Test
    fun defaultsKeepTheOriginalLook() {
        val d = Appearance.DEFAULT
        assertEquals(ThemeMode.SYSTEM, d.themeMode)
        assertEquals(Accent.BLUE, d.accent)
        assertEquals(LockBackground.DARK, d.lockBackground)
        assertEquals(KeyStyle.PLAIN, d.keyStyle)
        assertFalse(d.showClock)
        assertTrue(d.showPatternTrail)
        assertFalse(d.hideKeyAnimation)
        assertTrue(d.vibrateOnTouch)
    }

    @Test
    fun parseReadsKnownNames() {
        assertEquals(ThemeMode.DARK, Appearance.parse("DARK", ThemeMode.SYSTEM))
        assertEquals(Accent.TEAL, Appearance.parse("TEAL", Accent.BLUE))
        assertEquals(LockBackground.WALLPAPER, Appearance.parse("WALLPAPER", LockBackground.DARK))
        assertEquals(KeyStyle.FILLED, Appearance.parse("FILLED", KeyStyle.PLAIN))
    }

    @Test
    fun parseFallsBackForMissingOrUnknownValues() {
        assertEquals(ThemeMode.SYSTEM, Appearance.parse(null, ThemeMode.SYSTEM))
        assertEquals(Accent.BLUE, Appearance.parse("RAINBOW", Accent.BLUE))
        assertEquals(KeyStyle.PLAIN, Appearance.parse("filled", KeyStyle.PLAIN))
        assertEquals(LockBackground.DARK, Appearance.parse("", LockBackground.DARK))
    }

    @Test
    fun wallpaperColorsOnlyOfferedOnAndroid12AndUp() {
        assertFalse(Accent.DYNAMIC in Accent.available(30))
        assertTrue(Accent.DYNAMIC in Accent.available(31))
        assertTrue(Accent.DYNAMIC in Accent.available(35))
        assertEquals(Accent.entries.size - 1, Accent.available(26).size)
        assertEquals(Accent.BLUE, Accent.available(26).first())
    }

    @Test
    fun wallpaperColorsFallBackToBlueOnOlderPhones() {
        val a = Appearance(accent = Accent.DYNAMIC)
        assertEquals(Accent.BLUE, a.effectiveAccent(30))
        assertEquals(Accent.DYNAMIC, a.effectiveAccent(31))
        assertEquals(Accent.PINK, Appearance(accent = Accent.PINK).effectiveAccent(26))
    }
}
