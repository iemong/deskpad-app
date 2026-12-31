package com.example.deskpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputConfigTest {

    @Test fun defaultsMatchPreviousHardcodedFeel() {
        val cfg = InputConfig()
        assertFalse(cfg.invertScroll)
        assertEquals(1.4f, cfg.pointerSpeed, 0.0001f)
        assertEquals(1.0f, cfg.scrollSpeed, 0.0001f)
    }

    @Test fun pointerSpeedClampsToBounds() {
        assertEquals(InputConfig.MIN_POINTER_SPEED, InputConfig.clampPointerSpeed(0.1f), 0.0001f)
        assertEquals(InputConfig.MAX_POINTER_SPEED, InputConfig.clampPointerSpeed(9f), 0.0001f)
        assertEquals(1.4f, InputConfig.clampPointerSpeed(Float.NaN), 0.0001f)
        assertEquals(1.8f, InputConfig.clampPointerSpeed(1.8f), 0.0001f)
    }

    @Test fun scrollSpeedClampsToBounds() {
        assertEquals(InputConfig.MIN_SCROLL_SPEED, InputConfig.clampScrollSpeed(-2f), 0.0001f)
        assertEquals(InputConfig.MAX_SCROLL_SPEED, InputConfig.clampScrollSpeed(4.5f), 0.0001f)
        assertEquals(1.0f, InputConfig.clampScrollSpeed(Float.NaN), 0.0001f)
    }

    @Test fun sanitizedClampsBothSpeeds() {
        val cfg = InputConfig(invertScroll = true, pointerSpeed = 0.05f, scrollSpeed = 12f).sanitized()
        assertTrue(cfg.invertScroll)
        assertEquals(InputConfig.MIN_POINTER_SPEED, cfg.pointerSpeed, 0.0001f)
        assertEquals(InputConfig.MAX_SCROLL_SPEED, cfg.scrollSpeed, 0.0001f)
    }

    @Test fun normalScrollKeepsDirectionAndScales() {
        val (dx, dy) = InputConfig(scrollSpeed = 2f).applyScroll(3f, 10f)
        assertEquals(6f, dx, 0.0001f)
        assertEquals(20f, dy, 0.0001f)
    }

    @Test fun invertedScrollFlipsBothAxes() {
        val (dx, dy) = InputConfig(invertScroll = true, scrollSpeed = 1f).applyScroll(4f, -8f)
        assertEquals(-4f, dx, 0.0001f)
        assertEquals(8f, dy, 0.0001f)
    }

    @Test fun invertedScrollStillAppliesSpeed() {
        val (_, dy) = InputConfig(invertScroll = true, scrollSpeed = 1.5f).applyScroll(0f, 10f)
        assertEquals(-15f, dy, 0.0001f)
    }

    @Test fun liveUpdateAppliesSanitizedConfig() {
        val settings = InputSettings()
        val applied = settings.update(InputConfig(invertScroll = true, pointerSpeed = 8f, scrollSpeed = 0.1f))
        assertTrue(applied.invertScroll)
        assertEquals(InputConfig.MAX_POINTER_SPEED, settings.config.pointerSpeed, 0.0001f)
        assertEquals(InputConfig.MIN_SCROLL_SPEED, settings.config.scrollSpeed, 0.0001f)
    }

    @Test fun resetRestoresDefaults() {
        val settings = InputSettings(InputConfig(invertScroll = true, pointerSpeed = 2.2f, scrollSpeed = 2f))
        val reset = settings.reset()
        assertEquals(InputConfig(), reset)
        assertEquals(InputConfig(), settings.config)
    }
}
