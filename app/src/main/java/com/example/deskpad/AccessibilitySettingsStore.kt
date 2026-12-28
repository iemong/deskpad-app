package com.example.deskpad

import android.content.Context
import com.example.deskpad.core.AccessibilityAutoDisablePolicy

/** Persists the auto-disable Accessibility setting. Default is ON. */
class AccessibilitySettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var autoDisableEnabled: Boolean
        get() = prefs.getBoolean(
            KEY_AUTO_DISABLE,
            AccessibilityAutoDisablePolicy.DEFAULT_AUTO_DISABLE_ENABLED,
        )
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_DISABLE, value).apply()
        }

    private companion object {
        const val PREFS = "deskpad"
        const val KEY_AUTO_DISABLE = "auto_disable_accessibility"
    }
}
