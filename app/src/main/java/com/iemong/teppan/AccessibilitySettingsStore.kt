package com.iemong.teppan

import android.content.Context
import com.iemong.teppan.core.AccessibilityAutoDisablePolicy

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
        const val PREFS = "teppan"
        const val KEY_AUTO_DISABLE = "auto_disable_accessibility"
    }
}
