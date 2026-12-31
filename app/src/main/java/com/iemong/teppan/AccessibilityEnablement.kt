package com.iemong.teppan

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.iemong.teppan.core.AccessibilityAutoDisablePolicy
import com.iemong.teppan.core.AccessibilityDisableRequest
import com.iemong.teppan.core.AccessibilityDisableTrigger

/** Thin Android adapter around the enabled-state check and [android.accessibilityservice.AccessibilityService.disableSelf]. */
object AccessibilityEnablement {

    fun isServiceEnabled(context: Context): Boolean {
        if (TeppanA11yService.instance != null) return true
        val expected = ComponentName(context, TeppanA11yService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return enabled.split(':').any { raw ->
            val listed = ComponentName.unflattenFromString(raw)
            listed == expected ||
                raw.equals(expected.flattenToString(), ignoreCase = true) ||
                raw.equals(expected.flattenToShortString(), ignoreCase = true)
        }
    }

    fun maybeDisable(
        context: Context,
        trigger: AccessibilityDisableTrigger,
        changingConfigurations: Boolean = false,
        launchingAccessibilitySettings: Boolean = false,
    ): Boolean {
        val store = AccessibilitySettingsStore(context)
        val should = AccessibilityAutoDisablePolicy.shouldDisable(
            AccessibilityDisableRequest(
                trigger = trigger,
                autoDisableEnabled = store.autoDisableEnabled,
                serviceEnabled = isServiceEnabled(context),
                changingConfigurations = changingConfigurations,
                launchingAccessibilitySettings = launchingAccessibilitySettings,
            ),
        )
        if (!should) return false
        return disableRunningService()
    }

    fun disableRunningService(): Boolean {
        val service = TeppanA11yService.instance ?: return false
        service.disableSelf()
        return true
    }
}
