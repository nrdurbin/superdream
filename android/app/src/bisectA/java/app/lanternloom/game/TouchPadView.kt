package app.lanternloom.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

class TouchPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    var onKeys: ((Int) -> Unit)? = null
    var onLantern: (() -> Unit)? = null
    var onMenu: (() -> Unit)? = null
    var lanternLabel: String = "Lantern"
    var fourWay: Boolean = true
    private var dpadMask = 0

    private var keys = 0
    private var insetLeft = 0f
    private var insetRight = 0f
    private var insetBottom = 0f
    private var rects: ControlRects? = null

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

    fun setInsets(left: Int, right: Int, bottom: Int) {
        insetLeft = left.toFloat()
        insetRight = right.toFloat()
        insetBottom = bottom.toFloat()
        rebuild()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        rebuild()
    }

    private fun rebuild() {
        if (width <= 0 || height <= 0) return
        rects = ControlLayout.controls(
            width = width.toFloat(),
            stripTop = 0f,
            stripBottom = height.toFloat(),
            insetLeft = insetLeft,
            insetRight = insetRight,
            insetBottom = insetBottom,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val layout = rects ?: return
        drawDpad(canvas, layout.dpad)
        drawOval(canvas, layout.a, "A")
        drawOval(canvas, layout.b, "B")
        drawChip(canvas, layout.lantern, lanternLabel)
        drawChip(canvas, layout.start, "Start")
        drawChip(canvas, layout.select, "Select")
        drawChip(canvas, layout.menu, "Menu")
    }

    private fun drawDpad(canvas: Canvas, box: Box) {
        val arm = box.width * 0.18f
        val radius = arm * 0.45f
        canvas.drawRoundRect(
            RectF(box.centerX - arm, box.top, box.centerX + arm, box.bottom),
            radius, radius, fill,
        )
        canvas.drawRoundRect(
            RectF(box.left, box.centerY - arm, box.right, box.centerY + arm),
            radius, radius, fill,
        )
        canvas.drawCircle(box.centerX, box.centerY, arm * 0.72f, ring)
    }

    private fun drawOval(canvas: Canvas, box: Box, label: String) {
        canvas.drawOval(box.toRect(), fill)
        ink.textSize = box.height * 0.38f
        canvas.drawText(label, box.centerX, box.centerY + ink.textSize * 0.35f, ink)
    }

    private fun drawChip(canvas: Canvas, box: Box, label: String) {
        canvas.drawRoundRect(box.toRect(), 16f, 16f, fill)
        ink.textSize = (box.height * 0.38f).coerceAtMost(28f)
        canvas.drawText(label, box.centerX, box.centerY + ink.textSize * 0.35f, ink)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val layout = rects ?: return true
        var next = 0
        var lanternTap = false
        var menuTap = false
        val ending = event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        if (ending) dpadMask = 0
        if (!ending) {
            for (i in 0 until event.pointerCount) {
                if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && i == event.actionIndex) continue
                val x = event.getX(i)
                val y = event.getY(i)
                next = next or hit(layout, x, y)
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lanternTap = layout.lantern.contains(event.x, event.y)
            menuTap = layout.menu.contains(event.x, event.y)
        }
        val pressed = next and keys.inv()
        if (pressed != 0 || lanternTap || menuTap) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        keys = next
        onKeys?.invoke(keys)
        if (lanternTap) onLantern?.invoke()
        if (menuTap) onMenu?.invoke()
        invalidate()
        return true
    }

    private fun hit(layout: ControlRects, x: Float, y: Float): Int {
        var mask = 0
        if (layout.dpadZone.contains(x, y)) {
            dpadMask = ControlLayout.dpadMask(
                x - layout.dpad.centerX,
                y - layout.dpad.centerY,
                layout.dpad.width * 0.5f,
                dpadMask,
                fourWay,
            )
            mask = mask or dpadMask
        }
        if (layout.a.contains(x, y)) mask = mask or GameKeys.A
        if (layout.b.contains(x, y)) mask = mask or GameKeys.B
        if (layout.start.contains(x, y)) mask = mask or GameKeys.START
        if (layout.select.contains(x, y)) mask = mask or GameKeys.SELECT
        return mask
    }

    private fun Box.toRect() = RectF(left, top, right, bottom)
}
