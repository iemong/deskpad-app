package com.example.deskpad.core

/** Integer screen rectangle, matching Android `Rect.contains` (left/top inclusive, right/bottom exclusive). */
data class FieldRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Int, y: Int): Boolean = x >= left && x < right && y >= top && y < bottom
    val centerX: Int get() = (left + right) / 2
}

/**
 * Stable identity of the editable field the user clicked. Typing is allowed only while a later
 * lookup still describes this same field — same display, window, package, and node identity
 * (or unchanged bounds when the node has no view/unique id).
 */
data class FieldIdentity(
    val displayId: Int,
    val windowId: Int,
    val packageName: String,
    val viewId: String?,
    val uniqueId: String?,
    val className: String?,
    val bounds: FieldRect,
    val isPassword: Boolean,
    val clickX: Int,
    val clickY: Int,
) {
    fun matches(candidate: FieldIdentity): Boolean {
        if (displayId != candidate.displayId) return false
        if (windowId != candidate.windowId) return false
        if (packageName != candidate.packageName) return false
        if (isPassword != candidate.isPassword) return false
        if (!candidate.bounds.contains(clickX, clickY)) return false

        val storedUnique = uniqueId.orEmpty().ifEmpty { null }
        val candidateUnique = candidate.uniqueId.orEmpty().ifEmpty { null }
        if (storedUnique != null && candidateUnique != null && storedUnique != candidateUnique) return false

        val storedView = viewId.orEmpty().ifEmpty { null }
        val candidateView = candidate.viewId.orEmpty().ifEmpty { null }
        if (storedView != null && candidateView != null && storedView != candidateView) return false

        if (!className.isNullOrEmpty() && !candidate.className.isNullOrEmpty() && className != candidate.className) {
            return false
        }

        val hasStableId =
            (storedUnique != null && candidateUnique != null) ||
                (storedView != null && candidateView != null)
        if (!hasStableId && bounds != candidate.bounds) return false
        return true
    }
}

/** Password fields are never buffered, injected into, or previewed. */
object PasswordFieldPolicy {
    fun mayBufferOrInject(isPassword: Boolean): Boolean = !isPassword
    fun mayShowKeyPreview(isPassword: Boolean): Boolean = !isPassword
}

/** Enter's Send/Search/Go search stays inside the target field's window. */
object SubmitSearchPolicy {
    fun sameWindow(fieldWindowId: Int, candidateWindowId: Int): Boolean =
        fieldWindowId == candidateWindowId
}
