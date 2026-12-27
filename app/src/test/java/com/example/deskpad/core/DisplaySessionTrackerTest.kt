package com.example.deskpad.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplaySessionTrackerTest {

    @Test fun firstAttachDoesNotClear() {
        val tracker = DisplaySessionTracker()
        assertFalse(tracker.onExternalDisplay(2, 1920, 1080))
    }

    @Test fun sameDisplayRefreshDoesNotClear() {
        val tracker = DisplaySessionTracker()
        tracker.onExternalDisplay(2, 1920, 1080)
        assertFalse(tracker.onExternalDisplay(2, 1920, 1080))
    }

    @Test fun disconnectClears() {
        val tracker = DisplaySessionTracker()
        tracker.onExternalDisplay(2, 1920, 1080)
        assertTrue(tracker.onExternalDisplay(null, null, null))
    }

    @Test fun displayIdChangeClears() {
        val tracker = DisplaySessionTracker()
        tracker.onExternalDisplay(2, 1920, 1080)
        assertTrue(tracker.onExternalDisplay(3, 1920, 1080))
    }

    @Test fun sizeChangeClears() {
        val tracker = DisplaySessionTracker()
        tracker.onExternalDisplay(2, 1920, 1080)
        assertTrue(tracker.onExternalDisplay(2, 1080, 1920))
    }
}
