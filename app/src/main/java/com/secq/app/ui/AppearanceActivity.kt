package com.secq.app.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.secq.app.R
import com.secq.app.data.Accent
import com.secq.app.data.Appearance
import com.secq.app.data.AppearanceStore
import com.secq.app.data.KeyStyle
import com.secq.app.data.LockBackground
import com.secq.app.data.ThemeMode
import com.secq.app.databinding.ActivityAppearanceBinding
import com.secq.app.security.AppAuth

/** Theme, accent color and lock screen look. Only reachable while SecQ is unlocked. */
class AppearanceActivity : AppCompatActivity(), AppAuth.SecQScreen {

    private lateinit var binding: ActivityAppearanceBinding
    private lateinit var store: AppearanceStore

    override fun onCreate(savedInstanceState: Bundle?) {
        val current = Theming.applyAppTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityAppearanceBinding.inflate(layoutInflater)
        secureWindow()
        setContentView(binding.root)
        store = AppearanceStore(this)

        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        bindTheme(current)
        bindAccent(current)
        bindChoices(
            binding.backgroundGroup,
            LockBackground.entries.map { it to backgroundLabel(it) },
            current.lockBackground,
        ) { bg -> store.update { it.copy(lockBackground = bg) } }
        bindChoices(
            binding.keyStyleGroup,
            KeyStyle.entries.map { it to keyStyleLabel(it) },
            current.keyStyle,
        ) { style -> store.update { it.copy(keyStyle = style) } }

        binding.showClock.isChecked = current.showClock
        binding.showClock.setOnCheckedChangeListener { _, on -> store.update { it.copy(showClock = on) } }
        binding.showPatternTrail.isChecked = current.showPatternTrail
        binding.showPatternTrail.setOnCheckedChangeListener { _, on -> store.update { it.copy(showPatternTrail = on) } }
        binding.hideKeyAnimation.isChecked = current.hideKeyAnimation
        binding.hideKeyAnimation.setOnCheckedChangeListener { _, on -> store.update { it.copy(hideKeyAnimation = on) } }
        binding.vibrateOnTouch.isChecked = current.vibrateOnTouch
        binding.vibrateOnTouch.setOnCheckedChangeListener { _, on -> store.update { it.copy(vibrateOnTouch = on) } }

        binding.previewButton.setOnClickListener {
            if (AppAuth.isUnlocked) startActivity(Intent(this, LockPreviewActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        // Left open on this screen and SecQ has locked since: unlock from the home screen first.
        if (!AppAuth.isUnlocked) finish()
    }

    private fun bindTheme(current: Appearance) {
        val ids = mapOf(
            ThemeMode.SYSTEM to R.id.themeSystem,
            ThemeMode.LIGHT to R.id.themeLight,
            ThemeMode.DARK to R.id.themeDark,
        )
        binding.themeGroup.check(ids.getValue(current.themeMode))
        binding.themeGroup.addOnButtonCheckedListener { _, id, checked ->
            if (!checked || !AppAuth.isUnlocked) return@addOnButtonCheckedListener
            val mode = ids.entries.first { it.value == id }.key
            val saved = store.update { it.copy(themeMode = mode) }
            // Recreates every open SecQ screen in the new mode.
            Theming.applyNightMode(this, saved)
        }
    }

    private fun bindAccent(current: Appearance) {
        val accents = Accent.available(Build.VERSION.SDK_INT)
            .filter { it != Accent.DYNAMIC || Theming.dynamicColorsAvailable() }
        binding.accentNote.isVisible = Accent.DYNAMIC in accents
        val selected = current.effectiveAccent(Build.VERSION.SDK_INT)
        bindChoices(binding.accentGroup, accents.map { it to accentLabel(it) }, selected, decorate = { chip, accent ->
            chip.chipIcon = ContextCompat.getDrawable(this, R.drawable.swatch)
            chip.chipIconTint = ColorStateList.valueOf(Theming.swatchColor(this, accent))
            chip.isChipIconVisible = true
            // Keep the swatch visible when selected; the chip's own highlight shows the choice.
            chip.isCheckedIconVisible = false
        }) { accent ->
            store.update { it.copy(accent = accent) }
            // Colors are applied when a screen is created, so redraw this one.
            recreate()
        }
    }

    private fun <T> bindChoices(
        group: ChipGroup,
        options: List<Pair<T, String>>,
        selected: T,
        decorate: (Chip, T) -> Unit = { _, _ -> },
        onChoose: (T) -> Unit,
    ) {
        // Chip ids are generated, so don't let a recreate restore stale ones.
        group.isSaveEnabled = false
        val chips = options.map { (value, label) ->
            (layoutInflater.inflate(R.layout.item_choice_chip, group, false) as Chip).apply {
                id = android.view.View.generateViewId()
                text = label
                isCheckable = true
                isSaveEnabled = false
                decorate(this, value)
                group.addView(this)
            } to value
        }
        chips.firstOrNull { it.second == selected }?.let { group.check(it.first.id) }
        group.setOnCheckedStateChangeListener { _, ids ->
            if (!AppAuth.isUnlocked) return@setOnCheckedStateChangeListener
            val value = chips.firstOrNull { it.first.id == ids.firstOrNull() }?.second ?: return@setOnCheckedStateChangeListener
            onChoose(value)
        }
    }

    private fun accentLabel(accent: Accent) = getString(
        when (accent) {
            Accent.BLUE -> R.string.accent_blue
            Accent.TEAL -> R.string.accent_teal
            Accent.GREEN -> R.string.accent_green
            Accent.PURPLE -> R.string.accent_purple
            Accent.PINK -> R.string.accent_pink
            Accent.ORANGE -> R.string.accent_orange
            Accent.DYNAMIC -> R.string.accent_dynamic
        }
    )

    private fun backgroundLabel(bg: LockBackground) = getString(
        when (bg) {
            LockBackground.DARK -> R.string.bg_dark
            LockBackground.BLACK -> R.string.bg_black
            LockBackground.GRADIENT -> R.string.bg_gradient
            LockBackground.WALLPAPER -> R.string.bg_wallpaper
        }
    )

    private fun keyStyleLabel(style: KeyStyle) = getString(
        when (style) {
            KeyStyle.PLAIN -> R.string.keys_plain
            KeyStyle.OUTLINED -> R.string.keys_outlined
            KeyStyle.FILLED -> R.string.keys_filled
        }
    )
}
