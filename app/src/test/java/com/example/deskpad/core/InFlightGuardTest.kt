package com.example.deskpad.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InFlightGuardTest {

    @Test fun pendingEnterRunsWhenStillUnlocked() {
        val lock = LockController()
        val pending = PendingWork()
        pending.arm(lock)
        assertTrue(pending.consume(lock))
        assertFalse(pending.isArmed)
    }

    @Test fun lockCancelsPendingEnter() {
        val lock = LockController()
        val pending = PendingWork()
        pending.arm(lock)
        lock.lock()
        pending.cancel()
        assertFalse(pending.consume(lock))
    }

    @Test fun lockThenUnlockDoesNotReviveStaleEnter() {
        val lock = LockController()
        val pending = PendingWork()
        pending.arm(lock)
        lock.lock()
        lock.unlock()
        assertFalse(pending.consume(lock))
    }

    @Test fun lockAbortsDragAndQueuedScroll() {
        val lock = LockController()
        val gestures = InFlightGestures()
        gestures.startDrag()
        gestures.queueScroll()
        assertTrue(gestures.mayContinueDrag(lock))
        assertTrue(gestures.mayDispatchScroll(lock))

        lock.lock()
        gestures.abort()
        assertFalse(gestures.dragActive)
        assertFalse(gestures.scrollPending)
        assertFalse(gestures.mayContinueDrag(lock))
        assertFalse(gestures.mayDispatchScroll(lock))
    }

    @Test fun lockedContinuationIsRejectedEvenIfGestureStillMarkedActive() {
        val lock = LockController()
        val gestures = InFlightGestures()
        gestures.startDrag()
        gestures.queueScroll()
        lock.lock()
        assertFalse(gestures.mayContinueDrag(lock))
        assertFalse(gestures.mayDispatchScroll(lock))
    }
}
