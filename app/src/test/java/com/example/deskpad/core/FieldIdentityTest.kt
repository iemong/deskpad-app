package com.example.deskpad.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldIdentityTest {

    private fun field(
        displayId: Int = 2,
        windowId: Int = 10,
        packageName: String = "com.example.chat",
        viewId: String? = "com.example.chat:id/composer",
        uniqueId: String? = "node-1",
        className: String? = "android.widget.EditText",
        bounds: FieldRect = FieldRect(100, 200, 400, 260),
        isPassword: Boolean = false,
        clickX: Int = 150,
        clickY: Int = 220,
    ) = FieldIdentity(
        displayId, windowId, packageName, viewId, uniqueId, className, bounds, isPassword, clickX, clickY,
    )

    @Test fun sameIdentityMatches() {
        assertTrue(field().matches(field()))
    }

    @Test fun differentWindowDoesNotMatch() {
        assertFalse(field().matches(field(windowId = 11)))
    }

    @Test fun differentPackageDoesNotMatch() {
        assertFalse(field().matches(field(packageName = "com.other.app")))
    }

    @Test fun differentDisplayDoesNotMatch() {
        assertFalse(field().matches(field(displayId = 3)))
    }

    @Test fun differentViewIdDoesNotMatch() {
        assertFalse(field().matches(field(viewId = "com.example.chat:id/search")))
    }

    @Test fun differentUniqueIdDoesNotMatch() {
        assertFalse(field().matches(field(uniqueId = "node-2")))
    }

    @Test fun clickOutsideCandidateBoundsDoesNotMatch() {
        assertFalse(field().matches(field(bounds = FieldRect(0, 0, 50, 50))))
    }

    @Test fun boundsMayChangeWhenStableIdIsPresent() {
        val moved = field(bounds = FieldRect(110, 210, 410, 270), clickX = 150, clickY = 220)
        assertTrue(field().matches(moved))
    }

    @Test fun boundsMustStayEqualWithoutStableId() {
        val original = field(viewId = null, uniqueId = null)
        val moved = field(viewId = null, uniqueId = null, bounds = FieldRect(110, 210, 410, 270))
        assertFalse(original.matches(moved))
        assertTrue(original.matches(field(viewId = null, uniqueId = null)))
    }

    @Test fun passwordBitMustMatch() {
        assertFalse(field().matches(field(isPassword = true)))
    }
}
