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
    val aLabel: Box,
    val bLabel: Box,
    val startLabel: Box,
    val selectLabel: Box,
) {
    fun buttons(): List<Pair<String, Box>> = listOf(
        "dpad" to dpad,
        "a" to a,
        "b" to b,
        "start" to start,
        "select" to select,
        "lantern" to lantern,
        "aLabel" to aLabel,
        "bLabel" to bLabel,
        "startLabel" to startLabel,
        "selectLabel" to selectLabel,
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
        val innerW = strip.width.coerceAtLeast(1f)
        val innerH = strip.height.coerceAtLeast(1f)
        val gap = max(8f, innerW * 0.015f)

        val leftW = innerW * 0.34f
        val rightW = innerW * 0.34f
        val labelH = min(28f, innerH * 0.08f)
        val edge = max(gap, innerW * 0.03f)

        val dpadZone = Box(left, top, left + leftW, bottom)
        val pad = (min(dpadZone.width, innerH - gap * 2f) * 0.92f).coerceAtLeast(1f)
        val dpad = Box(
            dpadZone.centerX - pad * 0.5f,
            dpadZone.centerY - pad * 0.5f,
            dpadZone.centerX + pad * 0.5f,
            dpadZone.centerY + pad * 0.5f,
        )

        val stackGaps = gap * 3f + 4f + labelH * 2f
        val button = min(rightW * 0.46f, (innerH - stackGaps) * 0.5f).coerceAtLeast(1f)
        val a = Box(right - edge - button, top + gap, right - edge, top + gap + button)
        val aLabel = Box(a.left, a.bottom + 2f, a.right, a.bottom + 2f + labelH)
        var bTop = aLabel.bottom + gap
        if (bTop + button + 2f + labelH > bottom - gap) {
            bTop = (bottom - gap - labelH - 2f - button).coerceAtLeast(aLabel.bottom + gap)
        }
        val b = Box(right - rightW, bTop, right - rightW + button, bTop + button)
        val bLabelBottom = min(bottom - gap, b.bottom + 2f + labelH)
        val bLabel = Box(b.left, b.bottom + 2f, b.right, bLabelBottom.coerceAtLeast(b.bottom + 3f))

        val lanternSize = min(innerH * 0.28f, innerW * 0.16f).coerceAtLeast(1f)
        val lantern = Box(
            strip.centerX - lanternSize * 0.5f,
            top + gap,
            strip.centerX + lanternSize * 0.5f,
            top + gap + lanternSize,
        )

        val pillW = min(innerW * 0.16f, 150f).coerceAtLeast(1f)
        val pillH = min(innerH * 0.12f, 46f).coerceAtLeast(1f)
        val pillsBottom = bottom - gap - labelH
        val select = Box(strip.centerX - gap * 0.5f - pillW, pillsBottom - pillH, strip.centerX - gap * 0.5f, pillsBottom)
        val start = Box(strip.centerX + gap * 0.5f, pillsBottom - pillH, strip.centerX + gap * 0.5f + pillW, pillsBottom)
        val selectLabel = Box(select.left, select.bottom + 2f, select.right, select.bottom + 2f + labelH)
        val startLabel = Box(start.left, start.bottom + 2f, start.right, start.bottom + 2f + labelH)

        // Menu lives in the game area's top-right corner, outside this strip.
        val menu = Box(0f, 0f, 0f, 0f)

        return ControlRects(
            strip = strip,
            dpadZone = dpadZone,
            dpad = dpad,
            a = a,
            b = b,
            lantern = lantern,
            start = start,
            select = select,
            menu = menu,
            aLabel = aLabel,
            bLabel = bLabel,
            startLabel = startLabel,
            selectLabel = selectLabel,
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
