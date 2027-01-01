package app.lanternloom.game

import android.app.Activity
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: ClassicRenderer
    private lateinit var status: TextView
    private lateinit var lanternButton: Button
    @Volatile private var running = false
    @Volatile private var keys = 0
    @Volatile private var lantern = false
    private var loop: Thread? = null
    private var audio: AudioTrack? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        renderer = ClassicRenderer()
        renderer.mapRows = assets.open("overworld_map.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        val pad = TouchPadView(this).apply { onKeys = { keys = it } }
        lanternButton = Button(this).apply {
            text = "Lantern"
            textSize = 12f
            setOnClickListener {
                lantern = !lantern
                renderer.lantern = lantern
                text = if (lantern) "Weave" else "Lantern"
            }
        }
        status = TextView(this).apply {
            setTextColor(0xFFE8F0D8.toInt())
            textSize = 12f
            setPadding(16, 8, 16, 8)
            text = "Lantern & Loom"
        }
        val licenses = Button(this).apply {
            text = "Licenses"
            textSize = 12f
            setOnClickListener { showLicenses() }
        }

        val screen = FrameLayout(this)
        screen.addView(glView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        screen.addView(status, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))

        val controls = FrameLayout(this)
        controls.addView(pad, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        controls.addView(
            lanternButton,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )
        controls.addView(
            licenses,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = 12
            },
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF101814.toInt())
        }
        root.addView(screen, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 0f))
        root.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        root.post {
            val width = root.width
            val screenHeight = (width * 160f / 240f).toInt()
            screen.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, screenHeight)
            controls.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            root.requestLayout()
        }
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
        val rom = File(filesDir, "LanternLoom.gba")
        assets.open("LanternLoom.gba").use { input -> rom.outputStream().use { input.copyTo(it) } }
        val save = File(filesDir, "LanternLoom.sav")
        if (!NativeGame.boot(rom.absolutePath, save.absolutePath)) {
            status.text = "Could not boot the bundled cartridge"
            return
        }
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
        running = true
        loop = thread(name = "lantern-emu") {
            val video = ByteBuffer.allocateDirect(240 * 160 * 4).order(ByteOrder.nativeOrder())
            val pcm = ShortArray(2048)
            val frameNs = (1_000_000_000.0 / 59.7275).toLong()
            var next = System.nanoTime()
            while (running) {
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
                val frame = NativeGame.frame()
                runOnUiThread {
                    status.text = "frame $frame"
                }
                next += frameNs
                val sleep = next - System.nanoTime()
                if (sleep > 0) Thread.sleep(sleep / 1_000_000, (sleep % 1_000_000).toInt())
                else next = System.nanoTime()
            }
            NativeGame.close()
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

    private fun showLicenses() {
        val text = assets.open("THIRD_PARTY_NOTICES").bufferedReader().use { it.readText() }
        android.app.AlertDialog.Builder(this)
            .setTitle("Licenses")
            .setMessage(text)
            .setPositiveButton("Close", null)
            .show()
    }
}
