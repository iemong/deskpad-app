package com.example.deskpad

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.deskpad.core.AccessibilityDisableTrigger
import com.example.deskpad.core.Bounds
import com.example.deskpad.core.ClickCapturePolicy
import com.example.deskpad.core.CursorController
import com.example.deskpad.core.DisplayInfo
import com.example.deskpad.core.DisplaySessionTracker
import com.example.deskpad.core.DisplayTargetResolver
import com.example.deskpad.core.ExternalDisplayDisconnectDetector
import com.example.deskpad.core.FieldIdentity
import com.example.deskpad.core.FieldRect
import com.example.deskpad.core.GestureRecognizer
import com.example.deskpad.core.InputConfig
import com.example.deskpad.core.InputPipeline
import com.example.deskpad.core.InputSettings
import com.example.deskpad.core.LockController
import com.example.deskpad.core.PadFrame
import com.example.deskpad.core.PasswordFieldPolicy
import com.example.deskpad.core.PendingWork
import com.example.deskpad.core.Point
import com.example.deskpad.core.SubmitSearchPolicy
import com.example.deskpad.core.TextTargetSession

/**
 * The hub for the no-adb build. As an enabled AccessibilityService it runs whenever the user has
 * turned it on in Settings, and it: owns the pure pipeline (gesture → cursor → lock → sink), draws
 * the cursor on the external display, tracks which display is external, and dispatches gestures.
 * The UI ([MainActivity]) feeds it pad frames via [instance].
 *
 * Everything runs on the **main thread** — pad frames arrive there (touch events) and display
 * callbacks are delivered there — so [CursorController] is only ever touched from one thread and
 * `dispatchGesture` is called where the platform expects it. No background handler.
 */
class DeskPadA11yService : AccessibilityService() {

    data class State(val external: DisplayInfo?, val locked: Boolean)

    var onState: ((State) -> Unit)? = null
        set(value) { field = value; value?.invoke(currentState()) }

    private val lock = LockController()
    private val settings = InputSettings()
    private val cursor = CursorController(sensitivity = InputConfig.DEFAULT_POINTER_SPEED)
    private val gestures = GestureRecognizer()
    private val resolver = DisplayTargetResolver()
    private val session = TextTargetSession()
    private val displaySession = DisplaySessionTracker()
    private val displayDisconnect = ExternalDisplayDisconnectDetector()
    private val pendingEnter = PendingWork()

    private lateinit var overlay: CursorOverlay
    private lateinit var sink: AccessibilityInputSink
    private lateinit var pipeline: InputPipeline
    private lateinit var displayManager: DisplayManager
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var targetDisplayId = INVALID
    private var lastClick: Point? = null
    private var enterRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = CursorOverlay(this)
        sink = AccessibilityInputSink(this, overlay, lock)
        applyInputConfig(InputSettingsStore(this).load())
        pipeline = InputPipeline(sink, cursor, lock, settings)
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayManager.registerDisplayListener(displayListener, main)
        instance = this
        refreshDisplays()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        cancelPendingEnter()
        clearTextTarget()
        if (::sink.isInitialized) sink.abortForLock()
        if (instance === this) instance = null
        if (::displayManager.isInitialized) runCatching { displayManager.unregisterDisplayListener(displayListener) }
        if (::overlay.isInitialized) runCatching { overlay.detach() }
    }

    /** Called on the main thread (touch events). Runs the whole pipeline inline. */
    fun submitPadFrame(frame: PadFrame) {
        val displayId = targetDisplayId
        if (displayId == INVALID) return
        for (action in gestures.onFrame(frame)) {
            // Remember where the user clicked on the desktop — that's the text field to type into,
            // since it is never truly input-focused while this app is foreground.
            // Locked input must not record a click or read field text.
            if (action == com.example.deskpad.core.GestureAction.LeftClick &&
                ClickCapturePolicy.mayCapture(lock)
            ) {
                captureClickTarget(displayId)
            }
            pipeline.dispatch(displayId, action)
        }
    }

    fun setLocked(locked: Boolean) {
        if (locked) {
            lock.lock()
            cancelPendingEnter()
            if (::sink.isInitialized) sink.abortForLock()
            clearTextTarget()
        } else {
            lock.unlock()
        }
        overlay.setDimmed(locked)
        notifyState()
    }

    val isLocked: Boolean get() = lock.isLocked

    /** Applies pointer/scroll settings immediately; the next gesture uses the new values. */
    fun applyInputConfig(config: InputConfig) {
        val applied = settings.update(config)
        cursor.setSensitivity(applied.pointerSpeed)
    }

    val inputConfig: InputConfig get() = settings.config

    /** True when the last verified click landed on a password field. */
    val isPasswordField: Boolean
        get() {
            verifiedTarget()
            return session.isPasswordTarget
        }

    val shouldShowKeyPreview: Boolean
        get() = PasswordFieldPolicy.mayShowKeyPreview(isPasswordField)

    // ---- keyboard (accessibility edits on the focused desktop field) ----
    //
    // The DeskPad keys are Buttons, which never take input focus, so the desktop field stays
    // focused while you type. Each keystroke edits that focused field's text via accessibility —
    // insert at the caret, delete, submit, and the standard clipboard actions.

    val hasFocusedField: Boolean get() = verifiedTarget() != null && session.mayEditText

    /** The field's real text ("" when it's only showing its hint placeholder). */
    private fun currentText(n: AccessibilityNodeInfo): String =
        if (n.isShowingHintText) "" else (n.text?.toString() ?: "")

    private fun captureClickTarget(displayId: Int) {
        val point = cursor.positionFor(displayId)
        lastClick = point
        val found = findEditableAt(point)
        if (found == null) {
            session.clear()
            lastClick = null
            return
        }
        val identity = identityOf(found, displayId, point)
        val text = if (identity.isPassword) "" else currentText(found)
        session.bind(identity, text)
    }

    private fun clearTextTarget() {
        lastClick = null
        session.clear()
    }

    /** Insert [insert] at the caret and push the buffer to the clicked desktop field. */
    fun typeText(insert: CharSequence): Boolean {
        if (lock.isLocked) return false
        val n = verifiedEditableTarget() ?: return false
        val next = session.insert(insert) ?: return false
        val ok = setText(n, next, session.caret)
        if (!ok) session.onWriteFailed()
        return ok
    }

    /** A user-facing summary of what the accessibility service can see, for on-device debugging. */
    fun keyboardDiagnostics(): KeyboardDiagnostics {
        val all = windowsOnAllDisplays
        val ids = (0 until all.size()).map { all.keyAt(it) }
        val external = ids.filter { it != Display.DEFAULT_DISPLAY }
        val target = verifiedTarget()
        return when {
            external.isEmpty() -> KeyboardDiagnostics(
                getString(R.string.kb_no_external_display, ids.toString()),
                ready = false,
            )
            session.isPasswordTarget -> KeyboardDiagnostics(
                getString(R.string.kb_password_field),
                ready = false,
            )
            target != null && session.mayEditText -> KeyboardDiagnostics(
                getString(R.string.kb_field_ready, external.toString()),
                ready = true,
            )
            else -> KeyboardDiagnostics(
                getString(R.string.kb_click_field_on_display, external.toString()),
                ready = false,
            )
        }
    }

    data class KeyboardDiagnostics(val message: String, val ready: Boolean)

    /** Delete the selection, or the char before the caret. */
    fun backspace(): Boolean {
        if (lock.isLocked) return false
        val n = verifiedEditableTarget() ?: return false
        val next = session.backspace() ?: return false
        val ok = setText(n, next, session.caret)
        if (!ok) session.onWriteFailed()
        return ok
    }

    /**
     * Enter submits the field (send / go / search), like pressing Enter on a real keyboard.
     *
     * The editor action only fires on an input-focused field with a bound IME, and the desktop field
     * is neither while this app is foreground. So we try, in order:
     *   1. the editor action directly (works if the field already has an active IME connection);
     *   2. request input focus (in desktop mode each display keeps its own focus, so this doesn't
     *      disturb the phone), wait for the IME to bind, then retry the editor action;
     *   3. click the app's own send/submit button — the fallback for fields with no editor action.
     */
    fun enter(): Boolean {
        if (lock.isLocked) return false
        val n = verifiedEditableTarget() ?: return false
        // 1) A send/submit button on the field's own row (chat, search) — the most reliable submit,
        //    and it needs no input focus.
        if (clickSubmitNear(n)) { resyncIfSafe(); return true }
        // 2) Otherwise (e.g. a browser address bar with no button) give the field input focus, let the
        //    IME bind, then fire its editor action. IME_ENTER's return value is unreliable — it reports
        //    success even on an unfocused field where nothing happens — so we always focus first and
        //    don't branch on it.
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        cancelPendingEnter()
        pendingEnter.arm(lock)
        val runnable = Runnable {
            enterRunnable = null
            if (!pendingEnter.consume(lock)) return@Runnable
            if (lock.isLocked) return@Runnable
            verifiedEditableTarget()?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            resyncIfSafe()
        }
        enterRunnable = runnable
        main.postDelayed(runnable, IME_ENTER_RETRY_MS)
        return true
    }

    /** Click a send/submit button sitting on the same row as [field], in the same window. */
    private fun clickSubmitNear(field: AccessibilityNodeInfo): Boolean {
        val displayId = targetDisplayId
        if (displayId == INVALID) return false
        if (verifiedEditableTarget() == null) return false
        val fieldWindowId = field.windowId
        val fieldRect = Rect().also { field.getBoundsInScreen(it) }
        val all = windowsOnAllDisplays
        for (i in 0 until all.size()) {
            if (all.keyAt(i) != displayId) continue
            for (w in all.valueAt(i)) {
                if (!SubmitSearchPolicy.sameWindow(fieldWindowId, w.id)) continue
                val hit = w.root?.let { findSubmitNear(it, fieldRect) }
                if (hit != null) return hit.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        }
        return false
    }

    /** A visible, clickable Send/Search/Go control that overlaps [fieldRect]'s row and sits right of it. */
    private fun findSubmitNear(node: AccessibilityNodeInfo, fieldRect: Rect): AccessibilityNodeInfo? {
        if (node.isClickable && node.isVisibleToUser) {
            val label = (node.contentDescription ?: node.text)?.toString()?.trim()?.lowercase()
            if (label != null && label.length <= 14 &&
                SUBMIT_HINTS.any { label == it || label.startsWith("$it ") }
            ) {
                val b = Rect().also { node.getBoundsInScreen(it) }
                val sameRow = b.top <= fieldRect.bottom && b.bottom >= fieldRect.top
                if (sameRow && b.left >= fieldRect.centerX()) return node
            }
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child -> findSubmitNear(child, fieldRect)?.let { return it } }
        }
        return null
    }

    /** Clipboard / selection actions: ACTION_COPY / ACTION_PASTE / ACTION_CUT. */
    fun editAction(actionId: Int): Boolean {
        if (lock.isLocked) return false
        val n = verifiedEditableTarget() ?: return false
        val ok = n.performAction(actionId)
        resyncIfSafe() // paste/cut change the field's text — re-read it
        return ok
    }

    fun selectAll(): Boolean {
        if (lock.isLocked) return false
        val n = verifiedEditableTarget() ?: return false
        val len = n.text?.length ?: 0
        return n.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len)
            },
        )
    }

    private fun setText(n: AccessibilityNodeInfo, text: String, caret: Int): Boolean {
        val ok = n.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) },
        )
        n.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret)
            },
        )
        return ok
    }

    /**
     * The editable node the user last clicked on the external display — found by coordinates, then
     * accepted only if window/package/node identity still matches the original click.
     */
    private fun verifiedTarget(): AccessibilityNodeInfo? {
        if (session.identity == null) return null
        val p = lastClick ?: return null
        val displayId = targetDisplayId
        if (displayId == INVALID) {
            clearTextTarget()
            return null
        }
        val node = findEditableAt(p)
        val candidate = node?.let { identityOf(it, displayId, p) }
        if (!session.verify(candidate)) {
            lastClick = null
            return null
        }
        return node
    }

    /** Verified non-password field that DeskPad may read or write. */
    private fun verifiedEditableTarget(): AccessibilityNodeInfo? {
        val n = verifiedTarget() ?: return null
        if (n.isPassword || session.isPasswordTarget) return null
        return n
    }

    private fun resyncIfSafe() {
        val n = verifiedEditableTarget()
        if (n == null) {
            if (!session.isPasswordTarget) session.clear()
            return
        }
        val identity = session.identity ?: return
        session.bind(identity, currentText(n))
    }

    private fun findEditableAt(p: Point): AccessibilityNodeInfo? {
        val displayId = targetDisplayId
        if (displayId == INVALID) return null
        val all = windowsOnAllDisplays
        for (i in 0 until all.size()) {
            if (all.keyAt(i) != displayId) continue
            for (w in all.valueAt(i)) {
                val hit = w.root?.let { editableAtPoint(it, p.x.toInt(), p.y.toInt()) }
                if (hit != null) return hit
            }
        }
        return null
    }

    /** Deepest editable node whose on-screen bounds contain (x, y). */
    private fun editableAtPoint(node: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        val r = Rect()
        node.getBoundsInScreen(r)
        if (!r.contains(x, y)) return null
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child -> editableAtPoint(child, x, y)?.let { return it } }
        }
        return if (node.isEditable) node else null
    }

    private fun identityOf(n: AccessibilityNodeInfo, displayId: Int, click: Point): FieldIdentity {
        val r = Rect().also { n.getBoundsInScreen(it) }
        val windowId = n.windowId.takeIf { it != -1 } ?: n.window?.id ?: -1
        return FieldIdentity(
            displayId = displayId,
            windowId = windowId,
            packageName = n.packageName?.toString() ?: "",
            viewId = n.viewIdResourceName,
            uniqueId = uniqueIdOf(n),
            className = n.className?.toString(),
            bounds = FieldRect(r.left, r.top, r.right, r.bottom),
            isPassword = n.isPassword,
            clickX = click.x.toInt(),
            clickY = click.y.toInt(),
        )
    }

    private fun uniqueIdOf(n: AccessibilityNodeInfo): String? =
        if (Build.VERSION.SDK_INT >= 33) n.uniqueId else null

    private fun cancelPendingEnter() {
        pendingEnter.cancel()
        enterRunnable?.let { main.removeCallbacks(it) }
        enterRunnable = null
    }

    // ---- displays ----

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays()
        override fun onDisplayRemoved(displayId: Int) = refreshDisplays()
        override fun onDisplayChanged(displayId: Int) = refreshDisplays()
    }

    private fun refreshDisplays() {
        val external = resolveExternal()
        if (displaySession.onExternalDisplay(external?.id, external?.width, external?.height)) {
            cancelPendingEnter()
            if (::sink.isInitialized) sink.abortForLock()
            clearTextTarget()
        }
        targetDisplayId = external?.id ?: INVALID
        if (external != null) {
            cursor.setBounds(external.id, Bounds(external.width.toFloat(), external.height.toFloat()))
            sink.setDisplayBounds(external.width.toFloat(), external.height.toFloat())
            displayManager.getDisplay(external.id)?.let { overlay.attach(it) }
            // Do NOT re-centre here — setBounds preserves the current position across refreshes.
            val p = cursor.positionFor(external.id)
            overlay.moveTo(p.x, p.y)
        } else {
            overlay.detach()
        }
        notifyState()
        if (displayDisconnect.onExternalPresent(external != null)) {
            AccessibilityEnablement.maybeDisable(
                this,
                AccessibilityDisableTrigger.EXTERNAL_DISPLAY_DISCONNECTED,
            )
        }
    }

    private fun resolveExternal(): DisplayInfo? =
        resolver.pickExternal(
            displayManager.displays.map { d ->
                val m = DisplayMetrics().also { @Suppress("DEPRECATION") d.getRealMetrics(it) }
                DisplayInfo(d.displayId, m.widthPixels, m.heightPixels, d.displayId == Display.DEFAULT_DISPLAY)
            }
        )

    private fun currentState() = State(if (targetDisplayId == INVALID) null else resolveExternal(), lock.isLocked)

    private fun notifyState() {
        val s = currentState()
        main.post { onState?.invoke(s) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        private const val INVALID = -1
        private const val IME_ENTER_RETRY_MS = 180L
        private val SUBMIT_HINTS = listOf("send", "search", "go", "submit", "post", "reply", "return")

        /** Set while the service is connected; the UI talks to it through this. */
        @Volatile
        var instance: DeskPadA11yService? = null
            private set
    }
}
