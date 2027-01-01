package app.lanternloom.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class TouchPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    var onKeys: ((Int) -> Unit)? = null
    private var keys = 0
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88304A3A.toInt() }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8F0D8.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 36f
    }
    private val dpad = RectF()
    private val aBtn = RectF()
    private val bBtn = RectF()
    private val startBtn = RectF()
    private val selectBtn = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val s = h.toFloat()
        dpad.set(24f, 24f, 24f + s * 0.72f, 24f + s * 0.72f)
        aBtn.set(w - s * 0.42f, s * 0.28f, w - 28f, s * 0.62f)
        bBtn.set(w - s * 0.78f, s * 0.42f, w - s * 0.46f, s * 0.76f)
        selectBtn.set(w * 0.38f, h - 70f, w * 0.48f, h - 22f)
        startBtn.set(w * 0.52f, h - 70f, w * 0.62f, h - 22f)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRoundRect(dpad, 28f, 28f, fill)
        canvas.drawOval(aBtn, fill)
        canvas.drawOval(bBtn, fill)
        canvas.drawRoundRect(startBtn, 16f, 16f, fill)
        canvas.drawRoundRect(selectBtn, 16f, 16f, fill)
        canvas.drawText("A", aBtn.centerX(), aBtn.centerY() + 12f, ink)
        canvas.drawText("B", bBtn.centerX(), bBtn.centerY() + 12f, ink)
        canvas.drawText("Start", startBtn.centerX(), startBtn.centerY() + 10f, ink.apply { textSize = 26f })
        canvas.drawText("Select", selectBtn.centerX(), selectBtn.centerY() + 10f, ink)
        ink.textSize = 36f
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        keys = 0
        for (i in 0 until event.pointerCount) {
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
            ) break
            if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && i == event.actionIndex) continue
            keys = keys or hit(event.getX(i), event.getY(i))
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            keys = 0
        }
        onKeys?.invoke(keys)
        invalidate()
        return true
    }

    private fun hit(x: Float, y: Float): Int {
        var mask = 0
        if (dpad.contains(x, y)) {
            val cx = dpad.centerX()
            val cy = dpad.centerY()
            if (x < cx - dpad.width() * 0.18f) mask = mask or GameKeys.LEFT
            if (x > cx + dpad.width() * 0.18f) mask = mask or GameKeys.RIGHT
            if (y < cy - dpad.height() * 0.18f) mask = mask or GameKeys.UP
            if (y > cy + dpad.height() * 0.18f) mask = mask or GameKeys.DOWN
        }
        if (aBtn.contains(x, y)) mask = mask or GameKeys.A
        if (bBtn.contains(x, y)) mask = mask or GameKeys.B
        if (startBtn.contains(x, y)) mask = mask or GameKeys.START
        if (selectBtn.contains(x, y)) mask = mask or GameKeys.SELECT
        return mask
    }
}
