package com.example.deskpad.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityAutoDisablePolicyTest {

    @Test fun defaultAutoDisableIsOn() {
        assertTrue(AccessibilityAutoDisablePolicy.DEFAULT_AUTO_DISABLE_ENABLED)
    }

    @Test fun leavingForegroundDisablesWhenSettingOn() {
        assertTrue(disable(AccessibilityDisableTrigger.LEFT_FOREGROUND))
    }

    @Test fun leavingForegroundIgnoredWhenSettingOff() {
        assertFalse(
            disable(
                AccessibilityDisableTrigger.LEFT_FOREGROUND,
                autoDisableEnabled = false,
            ),
        )
    }

    @Test fun configurationChangeDoesNotDisable() {
        assertFalse(
            disable(
                AccessibilityDisableTrigger.LEFT_FOREGROUND,
                changingConfigurations = true,
            ),
        )
        assertFalse(
            disable(
                AccessibilityDisableTrigger.TASK_REMOVED,
                changingConfigurations = true,
            ),
        )
    }

    @Test fun openingAccessibilitySettingsDoesNotDisable() {
        assertFalse(
            disable(
                AccessibilityDisableTrigger.LEFT_FOREGROUND,
                launchingAccessibilitySettings = true,
            ),
        )
    }

    @Test fun openingSettingsDoesNotBlockTaskRemovedOrDisconnect() {
        assertTrue(
            disable(
                AccessibilityDisableTrigger.TASK_REMOVED,
                launchingAccessibilitySettings = true,
            ),
        )
        assertTrue(
            disable(
                AccessibilityDisableTrigger.EXTERNAL_DISPLAY_DISCONNECTED,
                launchingAccessibilitySettings = true,
            ),
        )
    }

    @Test fun taskRemovedDisablesWhenSettingOn() {
        assertTrue(disable(AccessibilityDisableTrigger.TASK_REMOVED))
    }

    @Test fun taskRemovedIgnoredWhenSettingOff() {
        assertFalse(
            disable(
                AccessibilityDisableTrigger.TASK_REMOVED,
                autoDisableEnabled = false,
            ),
        )
    }

    @Test fun externalDisplayDisconnectDisablesWhenSettingOn() {
        assertTrue(disable(AccessibilityDisableTrigger.EXTERNAL_DISPLAY_DISCONNECTED))
    }

    @Test fun externalDisplayDisconnectIgnoredWhenSettingOff() {
        assertFalse(
            disable(
                AccessibilityDisableTrigger.EXTERNAL_DISPLAY_DISCONNECTED,
                autoDisableEnabled = false,
            ),
        )
    }

    @Test fun alreadyDisabledServiceIsNeverDisabledAgain() {
        for (trigger in AccessibilityDisableTrigger.entries) {
            assertFalse(
                disable(trigger, serviceEnabled = false, autoDisableEnabled = true),
            )
        }
    }

    @Test fun manualDisableWorksEvenWhenAutoDisableIsOff() {
        assertTrue(
            disable(
                AccessibilityDisableTrigger.MANUAL,
                autoDisableEnabled = false,
            ),
        )
    }

    @Test fun reenablePromptShownOnlyWhenServiceIsOff() {
        assertTrue(AccessibilityAutoDisablePolicy.shouldPromptReenable(false))
        assertFalse(AccessibilityAutoDisablePolicy.shouldPromptReenable(true))
    }

    @Test fun disconnectDetectorIgnoresStartupAndReportsUnplug() {
        val detector = ExternalDisplayDisconnectDetector()
        assertFalse("no display at startup is not a disconnect", detector.onExternalPresent(false))
        assertFalse(detector.onExternalPresent(true))
        assertFalse("still connected", detector.onExternalPresent(true))
        assertTrue(detector.onExternalPresent(false))
        assertFalse("already disconnected", detector.onExternalPresent(false))
        assertFalse(detector.onExternalPresent(true))
        assertTrue(detector.onExternalPresent(false))
    }

    @Test fun disconnectDetectorIgnoresFirstAttach() {
        val detector = ExternalDisplayDisconnectDetector()
        assertFalse(detector.onExternalPresent(true))
    }

    private fun disable(
        trigger: AccessibilityDisableTrigger,
        autoDisableEnabled: Boolean = true,
        serviceEnabled: Boolean = true,
        changingConfigurations: Boolean = false,
        launchingAccessibilitySettings: Boolean = false,
    ) = AccessibilityAutoDisablePolicy.shouldDisable(
        AccessibilityDisableRequest(
            trigger = trigger,
            autoDisableEnabled = autoDisableEnabled,
            serviceEnabled = serviceEnabled,
            changingConfigurations = changingConfigurations,
            launchingAccessibilitySettings = launchingAccessibilitySettings,
        ),
    )
}
