package com.example.deskpad.core

/**
 * In-memory editing session for the field the user last clicked.
 *
 * The buffer is a local mirror of a *verified* non-password field. If a later lookup no longer
 * matches that identity, the session is wiped so buffered text cannot be written into another
 * window or app. Password fields may be recorded as the current target (so the UI can refuse
 * typing) but their characters are never stored.
 */
class TextTargetSession {
    var identity: FieldIdentity? = null
        private set

    private val buffer = StringBuilder()

    var caret: Int = 0
        private set

    val hasTarget: Boolean get() = identity != null
    val isPasswordTarget: Boolean get() = identity?.isPassword == true
    val mayEditText: Boolean
        get() = identity?.let { PasswordFieldPolicy.mayBufferOrInject(it.isPassword) } == true

    fun bind(identity: FieldIdentity, currentText: String) {
        this.identity = identity
        buffer.setLength(0)
        caret = 0
        if (PasswordFieldPolicy.mayBufferOrInject(identity.isPassword)) {
            buffer.append(currentText)
            caret = buffer.length
        }
    }

    fun clear() {
        identity = null
        buffer.setLength(0)
        caret = 0
    }

    /**
     * Confirms [candidate] is still the bound field. A missing or mismatched candidate clears
     * the session (including the text buffer) and returns false.
     */
    fun verify(candidate: FieldIdentity?): Boolean {
        val current = identity ?: return false
        if (candidate == null || !current.matches(candidate)) {
            clear()
            return false
        }
        identity = candidate.copy(clickX = current.clickX, clickY = current.clickY)
        return true
    }

    fun text(): String = buffer.toString()

    fun insert(insert: CharSequence): String? {
        if (!mayEditText) return null
        val c = caret.coerceIn(0, buffer.length)
        buffer.insert(c, insert)
        caret = c + insert.length
        return buffer.toString()
    }

    fun backspace(): String? {
        if (!mayEditText) return null
        val c = caret.coerceIn(0, buffer.length)
        if (c > 0) {
            buffer.deleteCharAt(c - 1)
            caret = c - 1
        }
        return buffer.toString()
    }

    /** Drop the session after a failed write so a stale buffer is not reused. */
    fun onWriteFailed() {
        clear()
    }
}

/**
 * Detects external-display disconnect, replacement, or size change so the click target and
 * text buffer can be discarded. Same-id, same-size refreshes are ignored.
 */
class DisplaySessionTracker {
    private var lastId: Int? = null
    private var lastWidth: Int? = null
    private var lastHeight: Int? = null

    /** @return true when any previously tracked target must be cleared. */
    fun onExternalDisplay(id: Int?, width: Int?, height: Int?): Boolean {
        val changed = when {
            lastId == null -> false
            id == null -> true
            lastId != id -> true
            lastWidth != width || lastHeight != height -> true
            else -> false
        }
        lastId = id
        lastWidth = width
        lastHeight = height
        return changed
    }
}
