package app.lanternloom.game

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom

    fun overlaps(other: Box, gap: Float = 0f): Boolean =
        left < other.right + gap && right + gap > other.left &&
            top < other.bottom + gap && bottom + gap > other.top
}

data class ControlRects(
    val strip: Box,
    val dpadZone: Box,
    val dpad: Box,
    val a: Box,
    val b: Box,
    val start: Box,
    val select: Box,
    val lantern: Box,
    val menu: Box,
) {
    fun buttons(): List<Pair<String, Box>> = listOf(
        "dpad" to dpad,
        "a" to a,
        "b" to b,
        "start" to start,
        "select" to select,
        "lantern" to lantern,
        "menu" to menu,
    )
}

object ControlLayout {
    const val GAME_FRACTION = 0.75f

    fun gameHeight(screenHeight: Int): Int = (screenHeight * GAME_FRACTION).roundToInt()

    fun controls(
        width: Float,
        stripTop: Float,
        stripBottom: Float,
        insetLeft: Float,
        insetRight: Float,
        insetBottom: Float,
    ): ControlRects {
        val left = insetLeft
        val right = width - insetRight
        val top = stripTop
        val bottom = (stripBottom - insetBottom).coerceAtLeast(top + 1f)
        val strip = Box(left, top, right, bottom)
        val innerW = strip.width
        val innerH = strip.height
        val gap = max(8f, innerW * 0.015f)

        val leftW = innerW * 0.36f
        val rightW = innerW * 0.36f
        val centerLeft = left + leftW + gap
        val centerRight = right - rightW - gap

        val dpadZone = Box(left, top, left + leftW, bottom)
        val pad = min(dpadZone.width, innerH) * 0.86f
        val dpad = Box(
            dpadZone.centerX - pad * 0.5f,
            dpadZone.centerY - pad * 0.5f,
            dpadZone.centerX + pad * 0.5f,
            dpadZone.centerY + pad * 0.5f,
        )

        val button = min(rightW, innerH) * 0.42f
        val rightZoneLeft = right - rightW
        val edge = max(gap, innerW * 0.03f)
        val a = Box(right - edge - button, top + gap, right - edge, top + gap + button)
        val b = Box(rightZoneLeft, bottom - gap - button, rightZoneLeft + button, bottom - gap)

        val centerW = (centerRight - centerLeft).coerceAtLeast(1f)
        val itemH = ((innerH - gap * 5f) / 4f).coerceAtLeast(1f)
        val itemW = min(centerW, itemH * 2.4f)
        fun centerItem(index: Int): Box {
            val itemTop = top + gap + index * (itemH + gap)
            val itemLeft = (centerLeft + centerRight - itemW) * 0.5f
            return Box(itemLeft, itemTop, itemLeft + itemW, itemTop + itemH)
        }

        return ControlRects(
            strip = strip,
            dpadZone = dpadZone,
            dpad = dpad,
            a = a,
            b = b,
            lantern = centerItem(0),
            start = centerItem(1),
            select = centerItem(2),
            menu = centerItem(3),
        )
    }

    fun dpadMask(dx: Float, dy: Float, radius: Float, previous: Int, fourWay: Boolean): Int {
        val dist = hypot(dx, dy)
        val dead = radius * 0.22f
        if (dist < dead) return 0
        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (angle < 0f) angle += 360f
        val previousCenter = centerFor(previous)
        val half = if (previousCenter != null && angleDistance(angle, previousCenter) <= 35f + 8f) 35f + 8f else 35f
        val cardinal = nearestCardinal(angle)
        val chosen = if (angleDistance(angle, cardinal) <= half) {
            cardinal
        } else if (fourWay) {
            if (abs(dx) >= abs(dy)) {
                if (dx >= 0f) 0f else 180f
            } else {
                if (dy >= 0f) 90f else 270f
            }
        } else {
            nearestDiagonal(angle)
        }
        return maskFor(chosen)
    }

    private fun nearestCardinal(angle: Float): Float {
        val centers = floatArrayOf(0f, 90f, 180f, 270f)
        return centers.minBy { angleDistance(angle, it) }
    }

    private fun nearestDiagonal(angle: Float): Float {
        val centers = floatArrayOf(45f, 135f, 225f, 315f)
        return centers.minBy { angleDistance(angle, it) }
    }

    private fun centerFor(mask: Int): Float? = when (mask and (GameKeys.LEFT or GameKeys.RIGHT or GameKeys.UP or GameKeys.DOWN)) {
        GameKeys.RIGHT -> 0f
        GameKeys.DOWN -> 90f
        GameKeys.LEFT -> 180f
        GameKeys.UP -> 270f
        GameKeys.RIGHT or GameKeys.DOWN -> 45f
        GameKeys.LEFT or GameKeys.DOWN -> 135f
        GameKeys.LEFT or GameKeys.UP -> 225f
        GameKeys.RIGHT or GameKeys.UP -> 315f
        else -> null
    }

    private fun maskFor(center: Float): Int = when (center) {
        0f -> GameKeys.RIGHT
        90f -> GameKeys.DOWN
        180f -> GameKeys.LEFT
        270f -> GameKeys.UP
        45f -> GameKeys.RIGHT or GameKeys.DOWN
        135f -> GameKeys.LEFT or GameKeys.DOWN
        225f -> GameKeys.LEFT or GameKeys.UP
        else -> GameKeys.RIGHT or GameKeys.UP
    }

    private fun angleDistance(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    fun overlappingPairs(rects: ControlRects): List<String> {
        val items = rects.buttons()
        val hits = mutableListOf<String>()
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                if (items[i].second.overlaps(items[j].second, gap = 1f)) {
                    hits += "${items[i].first}/${items[j].first}"
                }
            }
        }
        return hits
    }
}

data class ClassicCamera(
    val scale: Float,
    val drawW: Float,
    val drawH: Float,
    val u0: Float,
    val u1: Float,
    val v0: Float,
    val v1: Float,
)

object ScreenScale {
    fun classic(viewW: Int, viewH: Int, playerX: Float, fitWhole: Boolean): ClassicCamera {
        val width = viewW.coerceAtLeast(1).toFloat()
        val height = viewH.coerceAtLeast(1).toFloat()
        if (fitWhole) {
            val scale = min(width / 240f, height / 160f)
            return ClassicCamera(scale, 240f * scale, 160f * scale, 0f, 1f, 0f, 1f)
        }
        val exact = height / 160f
        val nearest = exact.roundToInt().coerceAtLeast(1).toFloat()
        val scale = if (abs(nearest - exact) / exact <= 0.12f) nearest else exact
        val visibleW = (width / scale).coerceAtMost(240f)
        val playerScreenX = playerX + 120f
        var camX = playerScreenX - visibleW * 0.5f
        val maxCam = (240f - visibleW).coerceAtLeast(0f)
        camX = camX.coerceIn(0f, maxCam)
        val drawW = visibleW * scale
        val drawH = 160f * scale
        return ClassicCamera(
            scale = scale,
            drawW = drawW,
            drawH = drawH,
            u0 = camX / 240f,
            u1 = (camX + visibleW) / 240f,
            v0 = 0f,
            v1 = 1f,
        )
    }
}
