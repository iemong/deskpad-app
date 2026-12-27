package com.example.deskpad.core

/**
 * User-tunable pointer and scroll settings. Defaults match the previous hardcoded
 * cursor sensitivity (1.4×) and uninverted scroll. Out-of-range values are clamped
 * here so the Android layer can persist whatever the UI produces.
 */
data class InputConfig(
    val invertScroll: Boolean = DEFAULT_INVERT_SCROLL,
    val pointerSpeed: Float = DEFAULT_POINTER_SPEED,
    val scrollSpeed: Float = DEFAULT_SCROLL_SPEED,
) {
    /** Returns a copy whose speeds sit inside the allowed range. */
    fun sanitized(): InputConfig = InputConfig(
        invertScroll = invertScroll,
        pointerSpeed = clampPointerSpeed(pointerSpeed),
        scrollSpeed = clampScrollSpeed(scrollSpeed),
    )

    /**
     * Scales a two-finger scroll delta and, when [invertScroll] is on, flips both axes
     * so a downward finger swipe becomes an upward swipe on the desktop.
     */
    fun applyScroll(dx: Float, dy: Float): Pair<Float, Float> {
        val sign = if (invertScroll) -1f else 1f
        return (dx * scrollSpeed * sign) to (dy * scrollSpeed * sign)
    }

    companion object {
        const val DEFAULT_INVERT_SCROLL = false
        const val DEFAULT_POINTER_SPEED = 1.4f
        const val MIN_POINTER_SPEED = 0.4f
        const val MAX_POINTER_SPEED = 3.0f
        const val DEFAULT_SCROLL_SPEED = 1.0f
        const val MIN_SCROLL_SPEED = 0.4f
        const val MAX_SCROLL_SPEED = 3.0f

        fun clampPointerSpeed(value: Float): Float =
            if (value.isNaN()) DEFAULT_POINTER_SPEED
            else value.coerceIn(MIN_POINTER_SPEED, MAX_POINTER_SPEED)

        fun clampScrollSpeed(value: Float): Float =
            if (value.isNaN()) DEFAULT_SCROLL_SPEED
            else value.coerceIn(MIN_SCROLL_SPEED, MAX_SCROLL_SPEED)
    }
}

/**
 * Mutable holder for [InputConfig]. The pipeline reads [config] on every dispatch, so a
 * settings change applies to the next gesture without rebuilding the service.
 */
class InputSettings(initial: InputConfig = InputConfig()) {
    var config: InputConfig = initial.sanitized()
        private set

    fun update(next: InputConfig): InputConfig {
        config = next.sanitized()
        return config
    }

    fun reset(): InputConfig = update(InputConfig())
}
