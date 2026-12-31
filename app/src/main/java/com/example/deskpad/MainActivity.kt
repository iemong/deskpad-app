package com.example.deskpad

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.example.deskpad.core.AccessibilityAutoDisablePolicy
import com.example.deskpad.core.AccessibilityDisableTrigger
import com.example.deskpad.core.InputConfig
import kotlin.math.roundToInt

/**
 * Option A — full-bleed trackpad. Touches drive [DeskPadA11yService] (cursor + gestures on the
 * external display).
 *
 * Keyboard: on-screen keys (Buttons, which never take input focus, so the desktop field you clicked
 * stays selected) that edit that focused field's text via the accessibility service.
 */
class MainActivity : Activity() {

    private lateinit var palette: Palette
    private lateinit var touchpad: TouchpadView
    private lateinit var statusText: TextView
    private lateinit var statusDot: View
    private lateinit var lockButton: ImageButton
    private lateinit var lockOverlay: FrameLayout
    private lateinit var keyboardPanel: LinearLayout
    private lateinit var kbStatus: TextView
    private lateinit var statusBar: LinearLayout
    private lateinit var topChrome: LinearLayout
    private lateinit var rowsContainer: LinearLayout
    private lateinit var root: FrameLayout
    private lateinit var keyPreview: TextView
    private lateinit var reenableBanner: LinearLayout
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var invertScrollSwitch: Switch
    private lateinit var pointerSpeedBar: SeekBar
    private lateinit var pointerSpeedValue: TextView
    private lateinit var scrollSpeedBar: SeekBar
    private lateinit var scrollSpeedValue: TextView
    private lateinit var autoDisableSwitch: Switch
    private lateinit var manualDisableButton: Button
    private lateinit var inputSettingsStore: InputSettingsStore
    private lateinit var accessibilitySettingsStore: AccessibilitySettingsStore

    private val handler = Handler(Looper.getMainLooper())
    private val pollRunnable = Runnable { pollForService() }
    private var unlockHold: Runnable? = null
    private var wiredService: DeskPadA11yService? = null
    private var shiftOn = false
    private var page = LETTERS // LETTERS, SYMBOLS, or MORE_SYMBOLS
    private var shiftKey: ImageButton? = null

    private var launchingAccessibilitySettings = false
    private var inputConfig = InputConfig()
    private var bindingSettings = false

    private val service get() = DeskPadA11yService.instance

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        palette = Palette(this)
        inputSettingsStore = InputSettingsStore(this)
        accessibilitySettingsStore = AccessibilitySettingsStore(this)
        inputConfig = inputSettingsStore.load()
        setContentView(buildUi())
        bindSettingsUi(inputConfig)
        refreshAccessibilityUi()
    }

    override fun onResume() {
        super.onResume()
        launchingAccessibilitySettings = false
        handler.removeCallbacks(pollRunnable)
        refreshAccessibilityUi()
        pollForService()
    }

    override fun onPause() {
        super.onPause()
        wiredService?.onState = null
        wiredService = null
        handler.removeCallbacksAndMessages(null)
    }

    override fun onStop() {
        super.onStop()
        maybeAutoDisable(AccessibilityDisableTrigger.LEFT_FOREGROUND)
    }

    override fun onDestroy() {
        if (isFinishing) {
            maybeAutoDisable(AccessibilityDisableTrigger.TASK_REMOVED)
        }
        super.onDestroy()
    }

    private fun pollForService() {
        val svc = service
        if (svc !== wiredService) {
            wiredService?.onState = null
            wiredService = svc
            if (svc != null) {
                touchpad.onPadFrame = { service?.submitPadFrame(it) }
                svc.onState = { renderState(it) }
                svc.applyInputConfig(inputConfig)
            }
        }
        refreshAccessibilityUi()
        handler.postDelayed(pollRunnable, POLL_MS)
    }

    private fun refreshAccessibilityUi() {
        val enabled = AccessibilityEnablement.isServiceEnabled(this)
        val prompt = AccessibilityAutoDisablePolicy.shouldPromptReenable(enabled)
        if (::reenableBanner.isInitialized) {
            reenableBanner.visibility = if (prompt) View.VISIBLE else View.GONE
        }
        if (!enabled) {
            setStatusDot(palette.warn)
            statusText.text = getString(R.string.status_a11y_off)
            touchpad.onPadFrame = null
        } else if (service == null) {
            setStatusDot(palette.warn)
            statusText.text = getString(R.string.status_a11y_starting)
        }
        if (::manualDisableButton.isInitialized) {
            manualDisableButton.visibility = if (enabled) View.VISIBLE else View.GONE
        }
        refreshAutoDisableSwitch()
        updatePadInsets()
    }

    private fun refreshAutoDisableSwitch() {
        if (!::autoDisableSwitch.isInitialized) return
        bindingSettings = true
        autoDisableSwitch.isChecked = accessibilitySettingsStore.autoDisableEnabled
        bindingSettings = false
    }

    private fun maybeAutoDisable(trigger: AccessibilityDisableTrigger) {
        AccessibilityEnablement.maybeDisable(
            context = this,
            trigger = trigger,
            changingConfigurations = isChangingConfigurations,
            launchingAccessibilitySettings = launchingAccessibilitySettings,
        )
    }

    private fun renderState(s: DeskPadA11yService.State) {
        if (!AccessibilityEnablement.isServiceEnabled(this)) {
            refreshAccessibilityUi()
            return
        }
        val ready = s.external != null
        setStatusDot(if (ready) palette.good else palette.warn)
        statusText.text = when {
            s.external == null -> getString(R.string.status_connect_display)
            else -> getString(
                R.string.status_ready,
                s.external.id,
                s.external.width,
                s.external.height,
            )
        }
        lockButton.setImageResource(if (s.locked) R.drawable.ic_lock else R.drawable.ic_lock_open)
        lockButton.setColorFilter(if (s.locked) palette.warn else palette.muted)
        lockButton.contentDescription = getString(
            if (s.locked) R.string.cd_locked else R.string.cd_lock,
        )
        lockOverlay.visibility = if (s.locked) View.VISIBLE else View.GONE
        if (::reenableBanner.isInitialized) reenableBanner.visibility = View.GONE
        updatePadInsets()
    }

    private fun openAccessibilitySettings() {
        launchingAccessibilitySettings = true
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, R.string.toast_enable_a11y, Toast.LENGTH_LONG).show()
        } catch (t: RuntimeException) {
            launchingAccessibilitySettings = false
            throw t
        }
    }

    private fun toggleSettings() {
        val show = settingsOverlay.visibility != View.VISIBLE
        if (show) {
            keyboardPanel.visibility = View.GONE
            bindSettingsUi(inputConfig)
            refreshAccessibilityUi()
        }
        settingsOverlay.visibility = if (show) View.VISIBLE else View.GONE
        updatePadInsets()
    }

    private fun toggleAutoDisable(enabled: Boolean) {
        accessibilitySettingsStore.autoDisableEnabled = enabled
    }

    private fun turnOffAccessibility() {
        AccessibilityEnablement.maybeDisable(this, AccessibilityDisableTrigger.MANUAL)
        settingsOverlay.visibility = View.GONE
        refreshAccessibilityUi()
        handler.postDelayed({ refreshAccessibilityUi() }, 300L)
    }

    // ---- keyboard ----

    private fun locked() = service?.isLocked == true

    private fun toggleKeyboard() {
        val show = keyboardPanel.visibility != View.VISIBLE
        if (show) settingsOverlay.visibility = View.GONE
        keyboardPanel.visibility = if (show) View.VISIBLE else View.GONE
        if (show) refreshKbStatus()
        keyboardPanel.post { updatePadInsets() }
    }

    private fun onKey(c: Char) {
        if (locked()) return
        val ch = if (shiftOn && c in 'a'..'z') c.uppercaseChar() else c
        service?.typeText(ch.toString())
        if (shiftOn) { shiftOn = false; refreshShift() }
        refreshKbStatus()
    }

    /** Shows what the accessibility service can actually see — the key on-device signal. */
    private fun refreshKbStatus() {
        if (!::kbStatus.isInitialized) return
        val svc = service
        if (svc == null) { setKb(getString(R.string.kb_need_a11y), palette.warn); return }
        val diag = svc.keyboardDiagnostics()
        setKb(diag.message, if (diag.ready) palette.good else palette.warn)
        if (svc.isPasswordField) hideKeyPreview()
    }

    private fun setKb(text: String, color: Int) {
        kbStatus.text = text; kbStatus.setTextColor(color)
    }

    private fun buildKeyboardPanel(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(palette.keyboardBg)
                cornerRadii = floatArrayOf(
                    dp(18).toFloat(), dp(18).toFloat(),
                    dp(18).toFloat(), dp(18).toFloat(),
                    0f, 0f, 0f, 0f,
                )
            }
            setPadding(dp(8), dp(10), dp(8), dp(12))
            visibility = View.GONE
            elevation = dp(10).toFloat()
        }
        kbStatus = TextView(this).apply {
            text = getString(R.string.kb_click_field_first)
            setTextColor(palette.muted); textSize = 12f
            setPadding(dp(8), 0, 0, dp(4))
        }
        panel.addView(kbStatus)
        rowsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(rowsContainer)
        populateRows()
        panel.addView(actionsRow())
        return panel
    }

    private fun populateRows() {
        rowsContainer.removeAllViews()
        letterKeys.clear()
        shiftKey = null
        when (page) {
            SYMBOLS -> {
                rowsContainer.addView(keyRow("1234567890"))
                rowsContainer.addView(keyRow("@#\$_&-+()/"))
                rowsContainer.addView(row {
                    addView(specialKey(getString(R.string.key_more_symbols), 1.5f) { page = MORE_SYMBOLS; populateRows() })
                    for (c in "*\"':;!?") addView(charKey(c))
                    addView(backspaceKey())
                })
            }
            MORE_SYMBOLS -> {
                rowsContainer.addView(keyRow("~`|•√π÷×¶∆"))
                rowsContainer.addView(keyRow("£¢€¥^°={}"))
                rowsContainer.addView(row {
                    addView(specialKey(getString(R.string.key_symbols), 1.5f) { page = SYMBOLS; populateRows() })
                    for (c in "\\©®™℅[]") addView(charKey(c))
                    addView(backspaceKey())
                })
            }
            else -> { // LETTERS — Gboard's default layout (no persistent number row)
                rowsContainer.addView(keyRow("qwertyuiop"))
                rowsContainer.addView(centeredKeyRow("asdfghjkl"))
                rowsContainer.addView(row {
                    shiftKey = iconKey(R.drawable.ic_shift, 1.5f, getString(R.string.cd_shift)) {
                        shiftOn = !shiftOn; refreshShift()
                    }
                    addView(shiftKey)
                    for (c in "zxcvbnm") addView(charKey(c))
                    addView(backspaceKey())
                })
            }
        }
        rowsContainer.addView(bottomRow())
        refreshShift()
    }

    /** Gboard-style bottom row: mode-switch · comma · wide space · period · enter. */
    private fun bottomRow() = row {
        if (page == LETTERS) {
            addView(specialKey(getString(R.string.key_symbols), 1.5f) { page = SYMBOLS; shiftOn = false; populateRows() })
        } else {
            addView(specialKey(getString(R.string.key_abc), 1.5f) { page = LETTERS; populateRows() })
        }
        addView(charKey(if (page == MORE_SYMBOLS) '<' else ','))
        addView(specialKey(getString(R.string.key_space), 5f) { onKey(' ') })
        addView(charKey(if (page == MORE_SYMBOLS) '>' else '.'))
        addView(iconKey(R.drawable.ic_enter, 1.5f, getString(R.string.cd_enter)) { if (!locked()) service?.enter() })
    }

    private fun backspaceKey() = iconKey(R.drawable.ic_backspace, 1.5f, getString(R.string.cd_backspace)) {
        if (!locked()) service?.backspace()
    }

    private fun actionsRow() = row {
        addView(specialKey(getString(R.string.key_copy), 1f) { if (!locked()) service?.editAction(AccessibilityNodeInfo.ACTION_COPY) })
        addView(specialKey(getString(R.string.key_paste), 1f) { if (!locked()) service?.editAction(AccessibilityNodeInfo.ACTION_PASTE) })
        addView(specialKey(getString(R.string.key_cut), 1f) { if (!locked()) service?.editAction(AccessibilityNodeInfo.ACTION_CUT) })
        addView(specialKey(getString(R.string.key_select_all), 1f) { if (!locked()) service?.selectAll() })
    }

    private val letterKeys = mutableListOf<Button>()

    private fun keyRow(chars: String) = row { for (c in chars) addView(charKey(c)) }

    /** Like [keyRow] but inset by half a key on each side, so a 9-key row centers under a 10-key one. */
    private fun centeredKeyRow(chars: String) = row {
        addView(spacer(0.5f))
        for (c in chars) addView(charKey(c))
        addView(spacer(0.5f))
    }

    // Space (not a bare View) shrink-wraps to zero height; a plain View would expand to fill the
    // row's available height and stretch the whole panel.
    private fun spacer(weight: Float) = android.widget.Space(this).apply {
        layoutParams = LinearLayout.LayoutParams(0, WRAP, weight)
    }

    private fun row(block: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) }
        block()
    }

    private fun charKey(c: Char): Button {
        val b = Button(this).apply {
            text = c.toString(); textSize = 14f; setTextColor(palette.text); isAllCaps = false
            background = keyBackground(palette.keyFill)
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(3) }
            setPadding(0, dp(11), 0, dp(11))
            minHeight = dp(44)
            minimumHeight = dp(44)
            setOnClickListener { onKey(c) }
            // Gboard-style feedback: haptic + a magnified character bubble while the key is held.
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        hapticTap(v)
                        if (service?.shouldShowKeyPreview != false) showKeyPreview(v, displayLabel(c))
                        false
                    }
                    MotionEvent.ACTION_UP -> {
                        hideKeyPreview()
                        v.performClick()
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        hideKeyPreview()
                        false
                    }
                    else -> false
                }
            }
        }
        if (c in 'a'..'z') letterKeys.add(b)
        return b
    }

    /** The glyph shown in the preview bubble — uppercased while shift is engaged. */
    private fun displayLabel(c: Char) =
        if (shiftOn && c in 'a'..'z') c.uppercaseChar().toString() else c.toString()

    private fun specialKey(label: String, weight: Float, onClick: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; setTextColor(palette.muted); isAllCaps = false
        background = keyBackground(palette.keySpecial)
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(0, WRAP, weight).apply { marginEnd = dp(3) }
        setPadding(0, dp(11), 0, dp(11))
        minHeight = dp(44)
        minimumHeight = dp(44)
        setOnClickListener { v -> hapticTap(v); onClick() }
    }

    private fun iconKey(icon: Int, weight: Float, description: String, onClick: () -> Unit) =
        ImageButton(this).apply {
            setImageResource(icon)
            setColorFilter(palette.muted)
            background = keyBackground(palette.keySpecial)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(0, dp(44), weight).apply { marginEnd = dp(3) }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { v -> hapticTap(v); onClick() }
        }

    private fun hapticTap(v: View) {
        v.performHapticFeedback(
            HapticFeedbackConstants.KEYBOARD_TAP,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
        )
    }

    // ---- key-preview bubble (Gboard-style) ----

    private fun makeKeyPreview() = TextView(this).apply {
        setTextColor(palette.text); textSize = 26f; isAllCaps = false; gravity = Gravity.CENTER
        setPadding(dp(16), dp(6), dp(16), dp(10))
        visibility = View.GONE
        elevation = dp(8).toFloat()
        background = GradientDrawable().apply {
            setColor(palette.keyPreview); cornerRadius = dp(12).toFloat()
            setStroke(dp(1), palette.stroke)
        }
        layoutParams = FrameLayout.LayoutParams(WRAP, WRAP)
    }

    private fun showKeyPreview(anchor: View, label: String) {
        keyPreview.text = label
        val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        keyPreview.measure(spec, spec)
        val a = IntArray(2); anchor.getLocationOnScreen(a)
        val r = IntArray(2); root.getLocationOnScreen(r)
        (keyPreview.layoutParams as FrameLayout.LayoutParams).apply {
            gravity = Gravity.TOP or Gravity.START
            leftMargin = (a[0] - r[0] + anchor.width / 2 - keyPreview.measuredWidth / 2).coerceAtLeast(dp(2))
            topMargin = (a[1] - r[1] - keyPreview.measuredHeight - dp(6)).coerceAtLeast(dp(2))
        }
        keyPreview.requestLayout()
        keyPreview.visibility = View.VISIBLE
    }

    private fun hideKeyPreview() {
        if (::keyPreview.isInitialized) keyPreview.visibility = View.GONE
    }

    private fun refreshShift() {
        letterKeys.forEach { it.text = if (shiftOn) it.text.toString().uppercase() else it.text.toString().lowercase() }
        // Filled key when shift is engaged, outline when not — the Gboard cue.
        shiftKey?.apply {
            setImageResource(if (shiftOn) R.drawable.ic_shift_on else R.drawable.ic_shift)
            setColorFilter(if (shiftOn) palette.text else palette.muted)
            background = keyBackground(if (shiftOn) palette.shiftOn else palette.keySpecial)
        }
    }

    // ---- UI scaffold ----

    private fun buildUi(): View {
        root = FrameLayout(this).apply { setBackgroundColor(palette.bg) }

        touchpad = TouchpadView(this)
        root.addView(touchpad, FrameLayout.LayoutParams(MATCH, MATCH))

        statusBar = buildStatusBar()
        reenableBanner = buildReenableBanner()
        topChrome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            addView(statusBar, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(reenableBanner, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        root.addView(topChrome, FrameLayout.LayoutParams(MATCH, WRAP).apply { gravity = Gravity.TOP })

        keyboardPanel = buildKeyboardPanel()
        root.addView(keyboardPanel, FrameLayout.LayoutParams(MATCH, WRAP).apply { gravity = Gravity.BOTTOM })

        // Above the keyboard panel so the bubble is never clipped by it; below the lock overlay.
        keyPreview = makeKeyPreview()
        root.addView(keyPreview)

        settingsOverlay = buildSettingsOverlay()
        root.addView(settingsOverlay, FrameLayout.LayoutParams(MATCH, MATCH))

        lockOverlay = buildLockOverlay()
        root.addView(lockOverlay, FrameLayout.LayoutParams(MATCH, MATCH))

        // Inset the top bar below the status bar / cutout, and the keyboard panel above the
        // navigation bar (3-button or gesture), so its bottom row is never hidden.
        root.setOnApplyWindowInsetsListener { _, insets ->
            val top = insets.getInsets(WindowInsets.Type.statusBars()).top
            val nav = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            topChrome.setPadding(0, top, 0, 0)
            statusBar.setPadding(dp(16), dp(10), dp(12), dp(10))
            reenableBanner.setPadding(dp(16), dp(4), dp(16), dp(14))
            keyboardPanel.setPadding(dp(8), dp(10), dp(8), dp(12) + nav)
            settingsOverlay.setPadding(0, top, 0, nav)
            updatePadInsets()
            insets
        }
        topChrome.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updatePadInsets() }
        keyboardPanel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updatePadInsets() }
        return root
    }

    private fun updatePadInsets() {
        if (!::touchpad.isInitialized || !::topChrome.isInitialized) return
        val bottom = if (::keyboardPanel.isInitialized && keyboardPanel.visibility == View.VISIBLE) {
            keyboardPanel.height
        } else {
            0
        }
        touchpad.setChromeInsets(topChrome.height, bottom)
    }

    private fun buildReenableBanner(): LinearLayout {
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            isClickable = true
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(palette.bannerBg, 16, palette.stroke)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_accessibility)
            setColorFilter(palette.accent)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) }
        })
        header.addView(TextView(this).apply {
            text = getString(R.string.banner_title)
            setTextColor(palette.text); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(header)
        card.addView(TextView(this).apply {
            text = getString(R.string.banner_body)
            setTextColor(palette.muted); textSize = 13f
            setPadding(0, dp(8), 0, dp(12))
        })
        card.addView(filledButton(getString(R.string.banner_enable), palette.accent, palette.onAccent) {
            openAccessibilitySettings()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
        })
        banner.addView(card, LinearLayout.LayoutParams(MATCH, WRAP))
        return banner
    }

    private fun buildStatusBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(10))
            setOnClickListener {
                if (!AccessibilityEnablement.isServiceEnabled(this@MainActivity)) {
                    openAccessibilitySettings()
                }
            }
        }
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(12), dp(7))
            background = rounded(palette.surface, 20, palette.stroke)
        }
        statusDot = View(this).apply {
            background = circle(palette.warn)
        }
        chip.addView(statusDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) })
        statusText = TextView(this).apply {
            text = getString(R.string.status_starting); setTextColor(palette.text); textSize = 13f
            maxLines = 2
        }
        chip.addView(statusText, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(chip, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
        bar.addView(iconButton(R.drawable.ic_settings, getString(R.string.cd_settings)) { toggleSettings() })
        bar.addView(iconButton(R.drawable.ic_keyboard, getString(R.string.cd_keyboard)) { toggleKeyboard() })
        lockButton = iconButton(R.drawable.ic_lock_open, getString(R.string.cd_lock)) { service?.setLocked(true) }
        bar.addView(lockButton)
        return bar
    }

    private fun buildSettingsOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(palette.overlayScrim)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            background = rounded(palette.surface, 20, palette.stroke)
            elevation = dp(12).toFloat()
        }
        card.addView(TextView(this).apply {
            text = getString(R.string.settings_title)
            setTextColor(palette.text)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(TextView(this).apply {
            text = getString(R.string.settings_subtitle)
            setTextColor(palette.muted)
            textSize = 13f
            setPadding(0, dp(4), 0, dp(16))
        })

        card.addView(sectionLabel(getString(R.string.settings_section_trackpad)))
        val trackpadGroup = groupCard()
        invertScrollSwitch = settingSwitch(getString(R.string.settings_invert_scroll)) { checked ->
            if (!bindingSettings) commitSettings(inputConfig.copy(invertScroll = checked))
        }
        trackpadGroup.addView(invertScrollSwitch)
        trackpadGroup.addView(hintText(getString(R.string.settings_invert_scroll_hint)))

        pointerSpeedValue = valueChip()
        trackpadGroup.addView(speedHeader(getString(R.string.settings_pointer_speed), pointerSpeedValue).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(8)
        })
        pointerSpeedBar = speedBar(InputConfig.MIN_POINTER_SPEED, InputConfig.MAX_POINTER_SPEED) { speed ->
            commitSettings(inputConfig.copy(pointerSpeed = speed))
        }
        trackpadGroup.addView(pointerSpeedBar)

        scrollSpeedValue = valueChip()
        trackpadGroup.addView(speedHeader(getString(R.string.settings_scroll_speed), scrollSpeedValue).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(10)
        })
        scrollSpeedBar = speedBar(InputConfig.MIN_SCROLL_SPEED, InputConfig.MAX_SCROLL_SPEED) { speed ->
            commitSettings(inputConfig.copy(scrollSpeed = speed))
        }
        trackpadGroup.addView(scrollSpeedBar)
        card.addView(trackpadGroup)

        card.addView(sectionLabel(getString(R.string.settings_section_a11y)).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(16)
        })
        val a11yGroup = groupCard()
        autoDisableSwitch = settingSwitch(getString(R.string.settings_auto_disable)) { checked ->
            if (!bindingSettings) toggleAutoDisable(checked)
        }
        a11yGroup.addView(autoDisableSwitch)
        a11yGroup.addView(hintText(getString(R.string.settings_auto_disable_hint)))
        manualDisableButton = filledButton(
            getString(R.string.settings_turn_off_a11y),
            palette.dangerSurface,
            palette.dangerText,
        ) { turnOffAccessibility() }
        a11yGroup.addView(manualDisableButton, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            topMargin = dp(8)
        })
        card.addView(a11yGroup)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(16), 0, 0)
        }
        actions.addView(outlineButton(getString(R.string.settings_reset)) { commitSettings(InputConfig()) })
        actions.addView(filledButton(getString(R.string.settings_done), palette.accent, palette.onAccent) {
            settingsOverlay.visibility = View.GONE
        }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(8)
        })
        card.addView(actions)

        val scroller = ScrollView(this).apply {
            isFillViewport = true
            isClickable = true
            setOnClickListener { settingsOverlay.visibility = View.GONE }
            addView(card, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER).apply {
                leftMargin = dp(16)
                rightMargin = dp(16)
                topMargin = dp(12)
                bottomMargin = dp(12)
            })
        }
        overlay.addView(scroller, FrameLayout.LayoutParams(MATCH, MATCH))
        overlay.setOnClickListener { settingsOverlay.visibility = View.GONE }
        card.setOnClickListener { /* keep taps on the card from dismissing */ }
        card.isClickable = true
        return overlay
    }

    private fun sectionLabel(title: String) = TextView(this).apply {
        text = title.uppercase()
        setTextColor(palette.muted)
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.08f
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) }
    }

    private fun groupCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = rounded(palette.surfaceAlt, 14, palette.stroke)
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
    }

    private fun hintText(copy: String) = TextView(this).apply {
        text = copy
        setTextColor(palette.muted)
        textSize = 12f
        setPadding(0, dp(2), 0, dp(8))
    }

    private fun settingSwitch(label: String, onChecked: (Boolean) -> Unit) = Switch(this).apply {
        text = label
        setTextColor(palette.text)
        textSize = 15f
        thumbTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(palette.accent, palette.switchThumbOff),
        )
        trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(palette.accentDim, palette.switchTrackOff),
        )
        setOnCheckedChangeListener { _, checked -> onChecked(checked) }
    }

    private fun speedHeader(title: String, value: TextView) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
        addView(TextView(this@MainActivity).apply {
            text = title
            setTextColor(palette.text)
            textSize = 15f
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(value)
    }

    private fun valueChip() = TextView(this).apply {
        setTextColor(palette.accent)
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(8), dp(3), dp(8), dp(3))
        background = rounded(palette.surface, 10, palette.stroke)
    }

    private fun speedBar(min: Float, max: Float, onSpeed: (Float) -> Unit) = SeekBar(this).apply {
        this.max = speedSteps(min, max)
        progressTintList = ColorStateList.valueOf(palette.accent)
        thumbTintList = ColorStateList.valueOf(palette.accent)
        progressBackgroundTintList = ColorStateList.valueOf(palette.stroke)
        setPadding(dp(4), dp(8), dp(4), dp(4))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || bindingSettings) return
                onSpeed(progressToSpeed(progress, min))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun bindSettingsUi(config: InputConfig) {
        if (!::invertScrollSwitch.isInitialized) return
        bindingSettings = true
        invertScrollSwitch.isChecked = config.invertScroll
        pointerSpeedBar.progress = speedToProgress(config.pointerSpeed, InputConfig.MIN_POINTER_SPEED)
        pointerSpeedValue.text = formatSpeed(config.pointerSpeed)
        scrollSpeedBar.progress = speedToProgress(config.scrollSpeed, InputConfig.MIN_SCROLL_SPEED)
        scrollSpeedValue.text = formatSpeed(config.scrollSpeed)
        bindingSettings = false
        refreshAutoDisableSwitch()
    }

    private fun commitSettings(next: InputConfig) {
        inputConfig = next.sanitized()
        inputSettingsStore.save(inputConfig)
        service?.applyInputConfig(inputConfig)
        bindSettingsUi(inputConfig)
    }

    private fun formatSpeed(speed: Float) = getString(R.string.speed_value, speed)

    private fun speedSteps(min: Float, max: Float) = ((max - min) / SPEED_STEP).roundToInt()

    private fun speedToProgress(speed: Float, min: Float) =
        ((speed - min) / SPEED_STEP).roundToInt().coerceAtLeast(0)

    private fun progressToSpeed(progress: Int, min: Float) = min + progress * SPEED_STEP

    private fun buildLockOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(palette.lockScrim); visibility = View.GONE; isClickable = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        col.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_lock)
            setColorFilter(palette.warn)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        })
        col.addView(TextView(this).apply {
            text = getString(R.string.lock_title); setTextColor(palette.text); textSize = 18f
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        })
        col.addView(TextView(this).apply {
            text = getString(R.string.lock_body)
            setTextColor(palette.muted); textSize = 13f; gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(18))
        })
        col.addView(filledButton(getString(R.string.lock_hold_unlock), palette.surfaceAlt, palette.text) { }.apply {
            setOnTouchListener { v, e ->
                onUnlockTouch(e)
                if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                true
            }
            minWidth = dp(180)
        })
        overlay.addView(col, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        return overlay
    }

    private fun onUnlockTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                unlockHold = Runnable { service?.setLocked(false) }
                handler.postDelayed(unlockHold!!, UNLOCK_HOLD_MS)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                unlockHold?.let { handler.removeCallbacks(it) }
        }
    }

    private fun iconButton(icon: Int, description: String, onClick: () -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        setColorFilter(palette.muted)
        contentDescription = description
        background = ripple(circle(palette.iconButtonBg))
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(6) }
        setPadding(dp(9), dp(9), dp(9), dp(9))
        setOnClickListener { onClick() }
    }

    private fun filledButton(label: String, fill: Int, textColor: Int, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(textColor)
        textSize = 14f
        isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        background = ripple(rounded(fill, 12))
        stateListAnimator = null
        minHeight = dp(44)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP)
        setOnClickListener { onClick() }
    }

    private fun outlineButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(palette.muted)
        textSize = 14f
        isAllCaps = false
        background = ripple(rounded(palette.surfaceAlt, 12, palette.stroke))
        stateListAnimator = null
        minHeight = dp(44)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        setOnClickListener { onClick() }
    }

    private fun setStatusDot(color: Int) {
        statusDot.background = circle(color)
    }

    private fun keyBackground(fill: Int) = ripple(rounded(fill, 8))

    private fun rounded(fill: Int, radiusDp: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun circle(fill: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
    }

    private fun ripple(content: Drawable) = RippleDrawable(
        ColorStateList.valueOf(0x33FFFFFF),
        content,
        rounded(0xFFFFFFFF.toInt(), 12),
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val UNLOCK_HOLD_MS = 600L
        const val POLL_MS = 1500L
        const val LETTERS = 0
        const val SYMBOLS = 1
        const val MORE_SYMBOLS = 2
        const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
        const val SPEED_STEP = 0.1f
    }
}
