package app.lanternloom.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LaunchDrawTest {
    @Test
    fun controlsDrawAtPixelSizes() {
        drawControls(1080, 2400, insetBottom = 0)
        drawControls(1080, 2400, insetBottom = 120)
        drawControls(1344, 2992, insetBottom = 0)
        drawControls(1344, 2992, insetBottom = 140)
        drawControls(1344, 80, insetBottom = 48)
    }

    @Test
    fun mainActivityCreatesLayoutsAndDrawsAtPixelSizes() {
        launchAndDraw(1080, 2400)
        launchAndDraw(1344, 2992)
    }

    private fun drawControls(screenW: Int, screenH: Int, insetBottom: Int) {
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val stripH = (screenH - ControlLayout.gameHeight(screenH)).coerceAtLeast(1)
        val pad = TouchPadView(activity)
        pad.setInsets(0, 0, insetBottom)
        pad.measure(
            View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(stripH, View.MeasureSpec.EXACTLY),
        )
        pad.layout(0, 0, screenW, stripH)
        pad.pulseLantern()
        val bitmap = Bitmap.createBitmap(screenW, stripH, Bitmap.Config.ARGB_8888)
        pad.draw(Canvas(bitmap))
        if (stripH > 100) {
            var painted = 0
            for (y in 0 until stripH step 17) {
                for (x in 0 until screenW step 17) {
                    if (bitmap.getPixel(x, y) != 0) painted++
                }
            }
            assertTrue("controls painted nothing at ${screenW}x$screenH", painted > 20)
        }
    }

    private fun launchAndDraw(screenW: Int, screenH: Int) {
        // create() runs onCreate. resume() is skipped here: the JVM cannot load the arm64 emulator libs.
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        val root = activity.findViewById<View>(android.R.id.content)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, screenW, screenH)
        val content = (root as ViewGroup).getChildAt(0)
        drawTree(content)
        val pad = findPad(content)
        assertTrue("pad was not laid out at ${screenW}x$screenH", pad.width > 0 && pad.height > 0)
        val gear = findGear(content)
        assertTrue("menu gear missing", gear != null && gear.text.contains("⚙"))
        controller.pause().stop().destroy()
    }

    private fun drawTree(view: View) {
        if (view.width <= 0 || view.height <= 0) return
        if (view is android.opengl.GLSurfaceView) return
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) drawTree(view.getChildAt(i))
        }
    }

    private fun findPad(view: View): TouchPadView {
        if (view is TouchPadView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = runCatching { findPad(view.getChildAt(i)) }.getOrNull()
                if (found != null) return found
            }
        }
        error("TouchPadView missing")
    }

    private fun findGear(view: View): TextView? {
        if (view is TextView && view.text.contains("⚙")) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findGear(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }
}
