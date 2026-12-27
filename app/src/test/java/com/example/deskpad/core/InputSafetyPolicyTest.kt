package com.example.deskpad.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputSafetyPolicyTest {

    @Test fun passwordPolicyBlocksBufferPreviewAndInject() {
        assertFalse(PasswordFieldPolicy.mayBufferOrInject(true))
        assertFalse(PasswordFieldPolicy.mayShowKeyPreview(true))
        assertTrue(PasswordFieldPolicy.mayBufferOrInject(false))
        assertTrue(PasswordFieldPolicy.mayShowKeyPreview(false))
    }

    @Test fun submitSearchRequiresSameWindow() {
        assertTrue(SubmitSearchPolicy.sameWindow(7, 7))
        assertFalse(SubmitSearchPolicy.sameWindow(7, 8))
    }

    @Test fun lockedClickDoesNotCaptureOrReadField() {
        val lock = LockController()
        assertTrue(ClickCapturePolicy.mayCapture(lock))
        lock.lock()
        assertFalse(ClickCapturePolicy.mayCapture(lock))
    }
}
