package app.lanternloom.game

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: ClassicRenderer
    private lateinit var pad: TouchPadView
    private lateinit var dialogueBox: TextView
    @Volatile private var running = false
    @Volatile private var keys = 0
    @Volatile private var lantern = false
    @Volatile private var frameCount = 0
    @Volatile private var fitWholeScreen = false
    private var fourWay = true
    private var loop: Thread? = null
    private var audio: AudioTrack? = null
    private var versionName = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Breadcrumbs.mark(this, "Activity.onCreate")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = getSharedPreferences("lantern", Context.MODE_PRIVATE)
        fitWholeScreen = SafePrefs.boolean(prefs, "fitWholeScreen", false)
        fourWay = SafePrefs.boolean(prefs, "fourWay", true)
        versionName = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        renderer = ClassicRenderer()
        renderer.appContext = applicationContext
        renderer.fitWholeScreen = fitWholeScreen
        renderer.mapRows = assets.open("overworld_map.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        pad = TouchPadView(this).apply {
            this.fourWay = fourWay
            onKeys = { keys = it }
            onLantern = {
                lantern = !lantern
                renderer.lantern = lantern
                lanternActive = lantern
                invalidate()
            }
        }
        val menuButton = TextView(this).apply {
            text = "⚙"
            textSize = 20f
            setTextColor(0xFFE0A24A.toInt())
            setPadding(18, 10, 18, 10)
            setOnClickListener { showMenu() }
        }

        dialogueBox = TextView(this).apply {
            setTextColor(0xFFF6F1DE.toInt())
            textSize = 22f
            setPadding(36, 28, 36, 28)
            setBackgroundColor(0xE61B2420.toInt())
            visibility = android.view.View.GONE
        }
        val gameArea = FrameLayout(this)
        gameArea.addView(glView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        gameArea.addView(
            menuButton,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END),
        )
        gameArea.addView(
            dialogueBox,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
                leftMargin = 24
                rightMargin = 24
                bottomMargin = 24
            },
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF101814.toInt())
        }
        root.addView(gameArea, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 3f))
        root.addView(pad, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        Breadcrumbs.mark(this, "view inflate")
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.setPadding(0, bars.top, 0, 0)
            pad.setInsets(bars.left, bars.right, bars.bottom)
            insets
        }
        window.decorView.post { showLastCrash(fromLaunch = true) }
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        startLoop()
    }

    override fun onPause() {
        stopLoop()
        glView.onPause()
        super.onPause()
    }

    private fun startLoop() {
        if (running) return
        try {
            val rom = File(filesDir, "LanternLoom.gba")
            assets.open("LanternLoom.gba").use { input -> rom.outputStream().use { input.copyTo(it) } }
            val save = File(filesDir, "LanternLoom.sav")
            Breadcrumbs.mark(this, "native load")
            if (!NativeGame.boot(rom.absolutePath, save.absolutePath)) {
                showError("The cartridge did not boot.")
                return
            }
            Breadcrumbs.mark(this, "ROM load")
            val minBuf = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            audio = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(48000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf.coerceAtLeast(48000 / 5 * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        } catch (error: Throwable) {
            CrashLog.write(this, error)
            showError(error.stackTraceToString())
            return
        }
        running = true
        loop = thread(name = "lantern-emu") {
            try {
                val video = ByteBuffer.allocateDirect(240 * 160 * 4).order(ByteOrder.nativeOrder())
                val pcm = ShortArray(2048)
                val frameNs = (1_000_000_000.0 / 59.7275).toLong()
                var next = System.nanoTime()
                while (running) {
                    NativeGame.setHideRomText(!fitWholeScreen)
                    NativeGame.step(keys)
                    video.clear()
                    if (NativeGame.copyVideo(video)) {
                        renderer.submitFrame(video, NativeGame.width(), NativeGame.height())
                    }
                    val frames = NativeGame.drainAudio(pcm, 800)
                    audio?.write(pcm, 0, frames * 2)
                    val markers = NativeGame.markers()
                    if (markers[0] > 0.5f) {
                        renderer.playerX = markers[1]
                        renderer.playerY = markers[2]
                        renderer.npcX = markers[3]
                        renderer.npcY = markers[4]
                        renderer.wispX = markers[5]
                        renderer.wispY = markers[6]
                    }
                    frameCount = NativeGame.frame()
                    val line = NativeGame.dialogue()
                    val showOverlay = !fitWholeScreen && line != null && line.isNotEmpty() && line[0] == "1"
                    val speaker = line?.getOrNull(1).orEmpty()
                    val body = line?.getOrNull(2).orEmpty()
                    runOnUiThread {
                        if (showOverlay) {
                            dialogueBox.text = "$speaker\n$body"
                            dialogueBox.visibility = android.view.View.VISIBLE
                        } else {
                            dialogueBox.visibility = android.view.View.GONE
                        }
                    }
                    next += frameNs
                    val sleep = next - System.nanoTime()
                    if (sleep > 0) Thread.sleep(sleep / 1_000_000, (sleep % 1_000_000).toInt())
                    else next = System.nanoTime()
                }
            } catch (error: Throwable) {
                CrashLog.write(this, error)
                runOnUiThread { showError(error.stackTraceToString()) }
            } finally {
                NativeGame.close()
            }
        }
    }

    private fun stopLoop() {
        running = false
        loop?.join(500)
        loop = null
        audio?.pause()
        audio?.flush()
        audio?.release()
        audio = null
    }

    private fun showMenu() {
        val scaleLabel = if (fitWholeScreen) "Scale: fit whole screen" else "Scale: fill game height"
        val padLabel = if (fourWay) "4-way d-pad: on" else "4-way d-pad: off"
        android.app.AlertDialog.Builder(this)
            .setTitle("Menu")
            .setMessage("$versionName\nFrame $frameCount")
            .setItems(arrayOf(scaleLabel, padLabel, "Licenses", "Last crash")) { _, which ->
                when (which) {
                    0 -> {
                        fitWholeScreen = !fitWholeScreen
                        renderer.fitWholeScreen = fitWholeScreen
                        savePrefs()
                    }
                    1 -> {
                        fourWay = !fourWay
                        pad.fourWay = fourWay
                        savePrefs()
                    }
                    2 -> showLicenses()
                    else -> showLastCrash(fromLaunch = false)
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun savePrefs() {
        getSharedPreferences("lantern", Context.MODE_PRIVATE).edit()
            .putBoolean("fitWholeScreen", fitWholeScreen)
            .putBoolean("fourWay", fourWay)
            .apply()
    }

    private fun showLastCrash(fromLaunch: Boolean) {
        val text = CrashLog.read(this)
        if (text == null) {
            if (!fromLaunch) showError("No crash has been recorded.")
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Last crash")
            .setMessage(text)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showError(text: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("Lantern & Loom")
            .setMessage(text)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showLicenses() {
        val text = assets.open("THIRD_PARTY_NOTICES").bufferedReader().use { it.readText() }
        android.app.AlertDialog.Builder(this)
            .setTitle("Licenses")
            .setMessage(text)
            .setPositiveButton("Close", null)
            .show()
    }
}
