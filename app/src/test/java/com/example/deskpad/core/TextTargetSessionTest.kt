package com.example.deskpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTargetSessionTest {

    private fun identity(
        windowId: Int = 10,
        packageName: String = "com.example.chat",
        isPassword: Boolean = false,
        bounds: FieldRect = FieldRect(100, 200, 400, 260),
    ) = FieldIdentity(
        displayId = 2,
        windowId = windowId,
        packageName = packageName,
        viewId = "com.example.chat:id/composer",
        uniqueId = "node-1",
        className = "android.widget.EditText",
        bounds = bounds,
        isPassword = isPassword,
        clickX = 150,
        clickY = 220,
    )

    @Test fun bindLoadsNonPasswordText() {
        val session = TextTargetSession()
        session.bind(identity(), "hello")
        assertEquals("hello", session.text())
        assertEquals(5, session.caret)
        assertTrue(session.mayEditText)
    }

    @Test fun passwordFieldIsNotBuffered() {
        val session = TextTargetSession()
        session.bind(identity(isPassword = true), "secret")
        assertTrue(session.isPasswordTarget)
        assertFalse(session.mayEditText)
        assertEquals("", session.text())
        assertNull(session.insert("x"))
        assertEquals("", session.text())
    }

    @Test fun mismatchClearsBufferAndTarget() {
        val session = TextTargetSession()
        session.bind(identity(), "confidential")
        assertFalse(session.verify(identity(windowId = 99, packageName = "com.other.app")))
        assertFalse(session.hasTarget)
        assertEquals("", session.text())
        assertEquals(0, session.caret)
    }

    @Test fun missingCandidateClearsSession() {
        val session = TextTargetSession()
        session.bind(identity(), "keep")
        assertFalse(session.verify(null))
        assertFalse(session.hasTarget)
        assertEquals("", session.text())
    }

    @Test fun matchingCandidateKeepsBuffer() {
        val session = TextTargetSession()
        session.bind(identity(), "keep")
        assertTrue(session.verify(identity()))
        assertEquals("keep", session.text())
        session.insert("!")
        assertEquals("keep!", session.text())
    }

    @Test fun clearWipesClickSession() {
        val session = TextTargetSession()
        session.bind(identity(), "typed")
        session.clear()
        assertFalse(session.hasTarget)
        assertEquals("", session.text())
        assertNull(session.insert("x"))
    }

    @Test fun writeFailureClearsStaleBuffer() {
        val session = TextTargetSession()
        session.bind(identity(), "old")
        session.insert("!")
        session.onWriteFailed()
        assertFalse(session.hasTarget)
        assertEquals("", session.text())
    }
}
