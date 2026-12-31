package com.example.deskpad

import android.content.Context
import android.content.res.Configuration

/** Resolves the dark-first DeskPad palette, with light colors when the system is not in night mode. */
class Palette(context: Context) {
    private val res = context.resources
    private val theme = context.theme

    val bg = color(R.color.app_bg)
    val padBg = color(R.color.pad_bg)
    val padSurface = color(R.color.pad_surface)
    val padStroke = color(R.color.pad_stroke)
    val surface = color(R.color.app_surface)
    val surfaceAlt = color(R.color.app_surface_alt)
    val stroke = color(R.color.app_stroke)
    val text = color(R.color.text_primary)
    val muted = color(R.color.text_muted)
    val accent = color(R.color.accent)
    val accentDim = color(R.color.accent_dim)
    val onAccent = color(R.color.on_accent)
    val warn = color(R.color.warn)
    val good = color(R.color.good)
    val dangerSurface = color(R.color.danger_surface)
    val dangerText = color(R.color.danger_text)
    val overlayScrim = color(R.color.overlay_scrim)
    val lockScrim = color(R.color.lock_scrim)
    val keyFill = color(R.color.key_fill)
    val keySpecial = color(R.color.key_special)
    val keyPreview = color(R.color.key_preview)
    val shiftOn = color(R.color.shift_on)
    val keyboardBg = color(R.color.keyboard_bg)
    val bannerBg = color(R.color.banner_bg)
    val iconButtonBg = color(R.color.icon_button_bg)
    val switchThumbOff = color(R.color.switch_thumb_off)
    val switchTrackOff = color(R.color.switch_track_off)

    val isNight: Boolean =
        (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun color(id: Int) = res.getColor(id, theme)
}
