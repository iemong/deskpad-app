package com.example.deskpad

import android.content.Context
import com.example.deskpad.core.InputConfig

/**
 * Thin SharedPreferences adapter. Clamping and defaults live in [InputConfig]; this class
 * only reads and writes the already-sanitized values.
 */
class InputSettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): InputConfig = InputConfig(
        invertScroll = prefs.getBoolean(KEY_INVERT_SCROLL, InputConfig.DEFAULT_INVERT_SCROLL),
        pointerSpeed = prefs.getFloat(KEY_POINTER_SPEED, InputConfig.DEFAULT_POINTER_SPEED),
        scrollSpeed = prefs.getFloat(KEY_SCROLL_SPEED, InputConfig.DEFAULT_SCROLL_SPEED),
    ).sanitized()

    fun save(config: InputConfig) {
        val sanitized = config.sanitized()
        prefs.edit()
            .putBoolean(KEY_INVERT_SCROLL, sanitized.invertScroll)
            .putFloat(KEY_POINTER_SPEED, sanitized.pointerSpeed)
            .putFloat(KEY_SCROLL_SPEED, sanitized.scrollSpeed)
            .apply()
    }

    private companion object {
        const val PREFS = "deskpad_input"
        const val KEY_INVERT_SCROLL = "invert_scroll"
        const val KEY_POINTER_SPEED = "pointer_speed"
        const val KEY_SCROLL_SPEED = "scroll_speed"
    }
}
