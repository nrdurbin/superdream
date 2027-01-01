package app.lanternloom.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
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
    var lanternActive: Boolean = false
    var fourWay: Boolean = true
    private var dpadMask = 0
    private var pulseUntil = 0L

    private var keys = 0
    private var insetLeft = 0f
    private var insetRight = 0f
    private var insetBottom = 0f
    private var rects: ControlRects? = null

    private val panel = Paint().apply { color = 0xFF141C18.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF24352C.toInt() }
    private val amber = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0A24A.toInt() }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66E0A24A }
    private val dimple = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A241E.toInt() }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF3E6C4.toInt()
        textAlign = Paint.Align.CENTER
    }
    private val stroke = Paint(amber).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrow = Path().apply {
        moveTo(0f, -7f)
        lineTo(6f, 5f)
        lineTo(-6f, 5f)
        close()
    }

    fun pulseLantern() {
        pulseUntil = SystemClock.uptimeMillis() + 280
        invalidate()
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
        try {
            drawControls(canvas)
        } catch (error: Throwable) {
            CrashLog.write(context, error)
        }
    }

    private fun drawControls(canvas: Canvas) {
        val layout = rects ?: return
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), panel)
        drawDpad(canvas, layout.dpad)
        drawRoundButton(canvas, layout.a, layout.aLabel, "A")
        drawRoundButton(canvas, layout.b, layout.bLabel, "B")
        drawLantern(canvas, layout.lantern)
        drawPill(canvas, layout.select, layout.selectLabel, "Select")
        drawPill(canvas, layout.start, layout.startLabel, "Start")
        if (SystemClock.uptimeMillis() < pulseUntil) postInvalidateOnAnimation()
    }

    private fun drawDpad(canvas: Canvas, box: Box) {
        val arm = box.width * 0.17f
        val radius = arm * 0.35f
        canvas.drawRoundRect(RectF(box.centerX - arm, box.top, box.centerX + arm, box.bottom), radius, radius, fill)
        canvas.drawRoundRect(RectF(box.left, box.centerY - arm, box.right, box.centerY + arm), radius, radius, fill)
        canvas.drawCircle(box.centerX, box.centerY, arm * 0.42f, dimple)
        amber.alpha = 180
        drawArrow(canvas, box.centerX, box.top + arm * 0.85f, 0f)
        drawArrow(canvas, box.centerX, box.bottom - arm * 0.85f, 180f)
        drawArrow(canvas, box.left + arm * 0.85f, box.centerY, 270f)
        drawArrow(canvas, box.right - arm * 0.85f, box.centerY, 90f)
        amber.alpha = 255
    }

    private fun drawArrow(canvas: Canvas, x: Float, y: Float, degrees: Float) {
        val saved = canvas.save()
        canvas.translate(x, y)
        canvas.rotate(degrees)
        canvas.drawPath(arrow, amber)
        canvas.restoreToCount(saved)
    }

    private fun drawRoundButton(canvas: Canvas, box: Box, labelBox: Box, label: String) {
        if (box.width <= 0f || box.height <= 0f) return
        canvas.drawOval(box.toRect(), fill)
        canvas.drawOval(box.toRect(), stroke)
        ink.textSize = (labelBox.height * 0.72f).coerceAtLeast(1f)
        canvas.drawText(label, labelBox.centerX, labelBox.centerY + ink.textSize * 0.35f, ink)
    }

    private fun drawPill(canvas: Canvas, box: Box, labelBox: Box, label: String) {
        if (box.width <= 0f || box.height <= 0f) return
        val radius = box.height * 0.5f
        canvas.drawRoundRect(box.toRect(), radius, radius, fill)
        ink.textSize = (labelBox.height * 0.62f).coerceAtLeast(1f)
        canvas.drawText(label, labelBox.centerX, labelBox.centerY + ink.textSize * 0.35f, ink)
    }

    private fun drawLantern(canvas: Canvas, box: Box) {
        if (box.width <= 0f || box.height <= 0f) return
        val pulsing = SystemClock.uptimeMillis() < pulseUntil
        val glowRadius = box.width * if (lanternActive || pulsing) 0.72f else 0.58f
        glow.alpha = if (lanternActive) 170 else 90
        canvas.drawCircle(box.centerX, box.centerY, glowRadius, glow)
        canvas.drawCircle(box.centerX, box.centerY, box.width * 0.42f, if (lanternActive) amber else fill)
        icon.color = if (lanternActive) 0xFF2A1C0C.toInt() else 0xFFE0A24A.toInt()
        val w = box.width
        canvas.drawRect(box.centerX - w * 0.08f, box.top + w * 0.22f, box.centerX + w * 0.08f, box.top + w * 0.32f, icon)
        canvas.drawRoundRect(
            RectF(box.centerX - w * 0.16f, box.centerY - w * 0.08f, box.centerX + w * 0.16f, box.centerY + w * 0.18f),
            6f, 6f, icon,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val layout = rects ?: return true
        var next = 0
        var lanternTap = false
        val ending = event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        if (ending) dpadMask = 0
        if (!ending) {
            for (i in 0 until event.pointerCount) {
                if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && i == event.actionIndex) continue
                next = next or hit(layout, event.getX(i), event.getY(i))
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lanternTap = layout.lantern.contains(event.x, event.y)
        }
        val pressed = next and keys.inv()
        if (pressed != 0 || lanternTap) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        keys = next
        onKeys?.invoke(keys)
        if (lanternTap) {
            pulseLantern()
            onLantern?.invoke()
        }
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
