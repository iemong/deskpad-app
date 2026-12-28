package com.example.deskpad.core

/** Why DeskPad is considering turning its AccessibilityService off. */
enum class AccessibilityDisableTrigger {
    /** [android.app.Activity.onStop] — Home, app switch, or leaving the task. */
    LEFT_FOREGROUND,
    /** The activity is finishing or the task was removed from recents. */
    TASK_REMOVED,
    /** The external desktop display went from connected to disconnected. */
    EXTERNAL_DISPLAY_DISCONNECTED,
    /** The user tapped the in-app "Turn off Accessibility" action. */
    MANUAL,
}

data class AccessibilityDisableRequest(
    val trigger: AccessibilityDisableTrigger,
    val autoDisableEnabled: Boolean,
    val serviceEnabled: Boolean,
    val changingConfigurations: Boolean = false,
    val launchingAccessibilitySettings: Boolean = false,
)

/**
 * Decides when DeskPad may call `disableSelf()`. Automatic paths honour the persisted
 * auto-disable setting (default ON). Manual turn-off always proceeds while the service is on.
 *
 * Configuration changes and the in-app jump to Accessibility Settings must not disable the
 * service: rotation would otherwise drop it mid-session, and opening Settings to turn DeskPad
 * on would race with a disable.
 */
object AccessibilityAutoDisablePolicy {
    const val DEFAULT_AUTO_DISABLE_ENABLED = true

    fun shouldDisable(request: AccessibilityDisableRequest): Boolean {
        if (!request.serviceEnabled) return false
        if (request.trigger == AccessibilityDisableTrigger.MANUAL) return true
        if (!request.autoDisableEnabled) return false
        if (request.changingConfigurations) return false
        if (request.trigger == AccessibilityDisableTrigger.LEFT_FOREGROUND &&
            request.launchingAccessibilitySettings
        ) {
            return false
        }
        return true
    }

    fun shouldPromptReenable(serviceEnabled: Boolean): Boolean = !serviceEnabled
}

/**
 * Reports a disconnect only on the transition from a connected external display to none.
 * The first observation (including "no display at startup") and size/id refreshes are ignored.
 */
class ExternalDisplayDisconnectDetector {
    private var hadExternal = false

    fun onExternalPresent(present: Boolean): Boolean {
        val disconnected = hadExternal && !present
        hadExternal = present
        return disconnected
    }
}
