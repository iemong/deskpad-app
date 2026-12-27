package com.example.deskpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockControllerTest {

    @Test fun startsUnlocked() {
        assertFalse(LockController().isLocked)
    }

    @Test fun lockSetsLocked() {
        val c = LockController()
        c.lock()
        assertTrue(c.isLocked)
    }

    @Test fun gatePassesActionsWhenUnlocked() {
        val c = LockController()
        assertEquals(listOf("a", "b"), c.gate(listOf("a", "b")))
    }

    @Test fun gateBlocksActionsWhenLocked() {
        val c = LockController()
        c.lock()
        assertTrue(c.gate(listOf("a", "b")).isEmpty())
    }

    @Test fun unlockRestoresForwarding() {
        val c = LockController()
        c.lock()
        c.unlock()
        assertEquals(listOf("x"), c.gate(listOf("x")))
    }

    @Test fun lockAdvancesGenerationAndBlocksContinuation() {
        val c = LockController()
        val token = c.snapshot()
        assertTrue(c.canProceed())
        assertTrue(c.isCurrent(token))
        c.lock()
        assertFalse(c.canProceed())
        assertFalse(c.isCurrent(token))
        c.unlock()
        assertTrue(c.canProceed())
        assertFalse("stale token must stay invalid after unlock", c.isCurrent(token))
        assertTrue(c.isCurrent(c.snapshot()))
    }
}
