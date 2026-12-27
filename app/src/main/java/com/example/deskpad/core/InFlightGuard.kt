package com.example.deskpad.core

/**
 * One delayed action (the 180 ms Enter retry). [arm] captures the lock generation so a later
 * lock — even if followed by unlock — cannot revive the callback.
 */
class PendingWork {
    private var armed = false
    private var token = 0

    val isArmed: Boolean get() = armed

    fun arm(lock: LockController): Int {
        armed = true
        token = lock.snapshot()
        return token
    }

    fun cancel() {
        armed = false
    }

    /** Disarms and returns true only if the work is still allowed to run. */
    fun consume(lock: LockController): Boolean {
        if (!armed) return false
        armed = false
        return lock.isCurrent(token)
    }
}

/**
 * Tracks a live drag and queued scroll so locking can drop both, and so completion callbacks
 * refuse to dispatch another segment while locked.
 */
class InFlightGestures {
    var dragActive: Boolean = false
        private set
    var scrollPending: Boolean = false
        private set

    fun startDrag() {
        dragActive = true
    }

    fun endDrag() {
        dragActive = false
    }

    fun queueScroll() {
        scrollPending = true
    }

    fun clearScroll() {
        scrollPending = false
    }

    fun abort() {
        dragActive = false
        scrollPending = false
    }

    fun mayContinueDrag(lock: LockController): Boolean = dragActive && lock.canProceed()

    fun mayDispatchScroll(lock: LockController): Boolean = scrollPending && lock.canProceed()
}

/** Left-click may record a field and read its text only while input is unlocked. */
object ClickCapturePolicy {
    fun mayCapture(lock: LockController): Boolean = lock.canProceed()
}
