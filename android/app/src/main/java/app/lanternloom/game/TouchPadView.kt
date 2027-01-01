package app.lanternloom.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min

class TouchPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    var onKeys: ((Int) -> Unit)? = null
    private var keys = 0
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC2A4638.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66E8F0D8
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8F0D8.toInt()
        textAlign = Paint.Align.CENTER
    }
    private val dpad = RectF()
    private val aBtn = RectF()
    private val bBtn = RectF()
    private val startBtn = RectF()
    private val selectBtn = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val pad = min(w, h) * 0.46f
        val left = w * 0.04f
        val top = (h - pad) * 0.55f
        dpad.set(left, top, left + pad, top + pad)

        val button = min(w, h) * 0.28f
        aBtn.set(w - button - w * 0.04f, h * 0.18f, w - w * 0.04f, h * 0.18f + button)
        bBtn.set(w - button * 2.15f, h * 0.42f, w - button * 1.15f, h * 0.42f + button)

        val smallW = w * 0.16f
        val smallH = h * 0.10f
        selectBtn.set(w * 0.42f, h * 0.78f, w * 0.42f + smallW, h * 0.78f + smallH)
        startBtn.set(w * 0.42f, h * 0.64f, w * 0.42f + smallW, h * 0.64f + smallH)
        ink.textSize = button * 0.38f
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRoundRect(dpad, dpad.width() * 0.18f, dpad.width() * 0.18f, fill)
        canvas.drawRoundRect(dpad, dpad.width() * 0.18f, dpad.width() * 0.18f, ring)
        val cx = dpad.centerX()
        val cy = dpad.centerY()
        val arm = dpad.width() * 0.16f
        canvas.drawRect(cx - arm, dpad.top + 12f, cx + arm, dpad.bottom - 12f, fill)
        canvas.drawRect(dpad.left + 12f, cy - arm, dpad.right - 12f, cy + arm, fill)
        canvas.drawOval(aBtn, fill)
        canvas.drawOval(bBtn, fill)
        canvas.drawRoundRect(startBtn, 18f, 18f, fill)
        canvas.drawRoundRect(selectBtn, 18f, 18f, fill)
        canvas.drawText("A", aBtn.centerX(), aBtn.centerY() + ink.textSize * 0.35f, ink)
        canvas.drawText("B", bBtn.centerX(), bBtn.centerY() + ink.textSize * 0.35f, ink)
        val small = ink.textSize
        ink.textSize = startBtn.height() * 0.42f
        canvas.drawText("Start", startBtn.centerX(), startBtn.centerY() + ink.textSize * 0.35f, ink)
        canvas.drawText("Select", selectBtn.centerX(), selectBtn.centerY() + ink.textSize * 0.35f, ink)
        ink.textSize = small
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        var next = 0
        val ending = event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        if (!ending) {
            for (i in 0 until event.pointerCount) {
                if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && i == event.actionIndex) continue
                next = next or hit(event.getX(i), event.getY(i))
            }
        }
        val pressed = next and keys.inv()
        if (pressed != 0) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        keys = next
        onKeys?.invoke(keys)
        invalidate()
        return true
    }

    private fun hit(x: Float, y: Float): Int {
        var mask = 0
        // The whole left thumb zone steers, including diagonals, and sliding updates direction.
        if (x <= width * 0.48f) {
            val dx = x - dpad.centerX()
            val dy = y - dpad.centerY()
            val dead = dpad.width() * 0.08f
            if (abs(dx) > dead || abs(dy) > dead) {
                if (dx < -dead * 0.35f) mask = mask or GameKeys.LEFT
                if (dx > dead * 0.35f) mask = mask or GameKeys.RIGHT
                if (dy < -dead * 0.35f) mask = mask or GameKeys.UP
                if (dy > dead * 0.35f) mask = mask or GameKeys.DOWN
            }
        }
        if (aBtn.contains(x, y)) mask = mask or GameKeys.A
        if (bBtn.contains(x, y)) mask = mask or GameKeys.B
        if (startBtn.contains(x, y)) mask = mask or GameKeys.START
        if (selectBtn.contains(x, y)) mask = mask or GameKeys.SELECT
        return mask
    }
}
