package com.example.deskpad.core

/**
 * Client-side lock gate that sits ABOVE the Shizuku boundary (SPEC §3.1).
 * While locked, [gate] drops every action so nothing reaches the privileged process.
 */
class LockController {
    private var locked = false

    /**
     * Incremented on every [lock] so in-flight callbacks scheduled before the lock cannot run
     * after a later unlock.
     */
    var generation: Int = 0
        private set

    val isLocked: Boolean get() = locked

    fun lock() {
        if (!locked) {
            locked = true
            generation++
        }
    }

    fun unlock() { locked = false }

    fun canProceed(): Boolean = !locked

    fun snapshot(): Int = generation

    fun isCurrent(token: Int): Boolean = !locked && token == generation

    /** Returns [actions] unchanged when unlocked; an empty list when locked. */
    fun <T> gate(actions: List<T>): List<T> = if (locked) emptyList() else actions
}
