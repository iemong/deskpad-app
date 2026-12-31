package com.example.deskpad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.example.deskpad.core.PadFrame
import com.example.deskpad.core.PadPhase

/**
 * The phone-side trackpad surface. Translates raw [MotionEvent]s into framework-free [PadFrame]s
 * and hands them to [onPadFrame]; all interpretation happens in the pure `GestureRecognizer`.
 *
 * The rounded pad is drawn inside the view; the full view still receives touches so chrome
 * insets never shrink the gesture area.
 */
class TouchpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onPadFrame: ((PadFrame) -> Unit)? = null

    private val palette = Palette(context)
    private val density = resources.displayMetrics.density
    private val padRect = RectF()
    private val cursorPath = Path()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.padSurface
        style = Paint.Style.FILL
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.padStroke
        style = Paint.Style.STROKE
        strokeWidth = 1.25f * density
    }
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.muted
        alpha = 70
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        strokeJoin = Paint.Join.ROUND
    }
    private val hintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.muted
        alpha = 55
        style = Paint.Style.FILL
    }

    private var chromeTop = 0
    private var chromeBottom = 0

    init {
        setBackgroundColor(palette.padBg)
    }

    /** Visual insets for the drawn pad. Touch handling still uses the full view bounds. */
    fun setChromeInsets(top: Int, bottom: Int) {
        if (chromeTop == top && chromeBottom == bottom) return
        chromeTop = top
        chromeBottom = bottom
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val phase = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> PadPhase.DOWN
            MotionEvent.ACTION_MOVE -> PadPhase.MOVE
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> PadPhase.UP
            else -> return false
        }
        if (phase == PadPhase.UP) performClick()
        onPadFrame?.invoke(
            PadFrame(phase, event.pointerCount, event.getX(0), event.getY(0), event.eventTime)
        )
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = 12f * density
        padRect.set(
            inset,
            chromeTop + inset,
            width - inset,
            height - chromeBottom - inset,
        )
        if (padRect.width() < 48f * density || padRect.height() < 48f * density) return

        val radius = 22f * density
        canvas.drawRoundRect(padRect, radius, radius, fill)
        canvas.drawRoundRect(padRect, radius, radius, stroke)
        drawHint(canvas)
    }

    private fun drawHint(canvas: Canvas) {
        val cx = padRect.centerX()
        val cy = padRect.centerY()
        val w = 34f * density
        val h = 22f * density
        val hintRect = RectF(cx - w / 2f, cy - h / 2f - 6f * density, cx + w / 2f, cy + h / 2f - 6f * density)
        canvas.drawRoundRect(hintRect, 6f * density, 6f * density, hint)

        cursorPath.reset()
        val left = cx - 2f * density
        val top = cy - 4f * density
        cursorPath.moveTo(left, top)
        cursorPath.lineTo(left, top + 13f * density)
        cursorPath.lineTo(left + 3.4f * density, top + 9.6f * density)
        cursorPath.lineTo(left + 6.2f * density, top + 15.2f * density)
        cursorPath.lineTo(left + 8.2f * density, top + 14.2f * density)
        cursorPath.lineTo(left + 5.4f * density, top + 8.6f * density)
        cursorPath.lineTo(left + 9.4f * density, top + 8.6f * density)
        cursorPath.close()
        canvas.drawPath(cursorPath, hintFill)
    }
}
