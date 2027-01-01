package app.lanternloom.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ClassicRenderer : GLSurfaceView.Renderer {
    @Volatile var lantern = false
    @Volatile var fitWholeScreen = false
    @Volatile var playerX = 0f
    @Volatile var playerY = 0f
    @Volatile var npcX = -67f
    @Volatile var npcY = -11f
    @Volatile var wispX = 50f
    @Volatile var wispY = 24f
    @Volatile var frameWidth = 240
    @Volatile var frameHeight = 160
    @Volatile var mapRows: List<String> = emptyList()

    private val videoLock = Any()
    private var pending: ByteBuffer? = null
    private var tex = 0
    private var program2d = 0
    private var program3d = 0
    private var viewW = 1
    private var viewH = 1
    private lateinit var quad: FloatBuffer
    private lateinit var cube: FloatBuffer

    fun submitFrame(src: ByteBuffer, width: Int, height: Int) {
        synchronized(videoLock) {
            val copy = pending ?: ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            copy.clear()
            src.rewind()
            copy.put(src)
            copy.rewind()
            pending = copy
            frameWidth = width
            frameHeight = height
        }
    }

    @Volatile var appContext: android.content.Context? = null
    @Volatile private var sawFrame = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        appContext?.let { Breadcrumbs.mark(it, "GL surface created") }
        GLES20.glClearColor(0.05f, 0.08f, 0.07f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        program2d = link(VERT_2D, FRAG_2D)
        program3d = link(VERT_3D, FRAG_3D)
        quad = floats(
            -1f, -1f, 0f, 1f,
            1f, -1f, 1f, 1f,
            -1f, 1f, 0f, 0f,
            1f, 1f, 1f, 0f,
        )
        cube = cubeMesh()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width.coerceAtLeast(1)
        viewH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewW, viewH)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (lantern) drawLantern() else drawClassic()
        if (!sawFrame) {
            sawFrame = true
            appContext?.let { Breadcrumbs.markFirstFrame(it) }
        }
    }

    private fun drawClassic() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        synchronized(videoLock) {
            val frame = pending
            if (frame != null) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                    frameWidth, frameHeight, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, frame,
                )
            }
        }
        val camera = ScreenScale.classic(viewW, viewH, playerX, fitWholeScreen)
        val drawW = camera.drawW.toInt().coerceAtLeast(1)
        val drawH = camera.drawH.toInt().coerceAtLeast(1)
        GLES20.glViewport((viewW - drawW) / 2, (viewH - drawH) / 2, drawW, drawH)
        quad = floats(
            -1f, -1f, camera.u0, camera.v1,
            1f, -1f, camera.u1, camera.v1,
            -1f, 1f, camera.u0, camera.v0,
            1f, 1f, camera.u1, camera.v0,
        )
        GLES20.glUseProgram(program2d)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program2d, "uTex"), 0)
        val pos = GLES20.glGetAttribLocation(program2d, "aPos")
        val uv = GLES20.glGetAttribLocation(program2d, "aUv")
        quad.position(0)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, quad)
        quad.position(2)
        GLES20.glEnableVertexAttribArray(uv)
        GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glViewport(0, 0, viewW, viewH)
    }

    private fun drawLantern() {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(program3d)
        val pos = GLES20.glGetAttribLocation(program3d, "aPos")
        val mvpLoc = GLES20.glGetUniformLocation(program3d, "uMvp")
        val colorLoc = GLES20.glGetUniformLocation(program3d, "uColor")
        cube.position(0)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 12, cube)

        val aspect = viewW.toFloat() / viewH.toFloat()
        val proj = perspective(50f, aspect, 0.1f, 40f)
        val view = lookAt(0f, 7.2f, 9.5f, 0f, 0.4f, 0f)
        val vp = mul(proj, view)

        val rows = mapRows
        if (rows.isEmpty()) {
            drawMesh(mvpLoc, colorLoc, vp, 0f, -0.05f, 0f, 7.5f, 0.08f, 5.0f, 0.16f, 0.32f, 0.22f)
        } else {
            for (z in rows.indices) {
                val row = rows[z]
                for (x in row.indices) {
                    val cell = row[x]
                    val color = when (cell) {
                        '#' -> floatArrayOf(0.28f, 0.18f, 0.16f)
                        'p' -> floatArrayOf(0.55f, 0.40f, 0.22f)
                        else -> floatArrayOf(0.14f, 0.34f, 0.24f)
                    }
                    val wx = (x - 7) * 0.95f
                    val wz = (z - 4.5f) * 0.95f
                    val tall = if (cell == '#') 0.55f else 0.08f
                    drawMesh(mvpLoc, colorLoc, vp, wx, tall * 0.5f, wz, 0.46f, tall * 0.5f, 0.46f, color[0], color[1], color[2])
                }
            }
        }
        val player = world(playerX, playerY)
        drawMesh(mvpLoc, colorLoc, vp, player[0], 0.85f, player[1], 0.28f, 0.85f, 0.28f, 0.45f, 0.62f, 0.86f)
        val npc = world(npcX, npcY)
        drawMesh(mvpLoc, colorLoc, vp, npc[0], 0.7f, npc[1], 0.12f, 0.7f, 0.12f, 0.42f, 0.30f, 0.22f)
        drawMesh(mvpLoc, colorLoc, vp, npc[0], 1.45f, npc[1], 0.28f, 0.22f, 0.28f, 0.98f, 0.78f, 0.28f)
        val wisp = world(wispX, wispY)
        drawMesh(mvpLoc, colorLoc, vp, wisp[0], 0.7f, wisp[1], 0.32f, 0.32f, 0.32f, 0.55f, 0.95f, 0.82f)
    }

    private fun world(px: Float, py: Float) = floatArrayOf(px / 16f, py / 16f)

    private fun drawMesh(
        mvpLoc: Int, colorLoc: Int, vp: FloatArray,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
    ) {
        val model = mul(translate(x, y, z), scale(sx, sy, sz))
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mul(vp, model), 0)
        GLES20.glUniform3f(colorLoc, r, g, b)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    companion object {
        private const val VERT_2D = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            varying vec2 vUv;
            void main() {
              vUv = aUv;
              gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """
        private const val FRAG_2D = """
            precision mediump float;
            varying vec2 vUv;
            uniform sampler2D uTex;
            void main() { gl_FragColor = texture2D(uTex, vUv); }
        """
        private const val VERT_3D = """
            attribute vec3 aPos;
            uniform mat4 uMvp;
            void main() { gl_Position = uMvp * vec4(aPos, 1.0); }
        """
        private const val FRAG_3D = """
            precision mediump float;
            uniform vec3 uColor;
            void main() { gl_FragColor = vec4(uColor, 1.0); }
        """

        private fun floats(vararg v: Float): FloatBuffer =
            ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(v).also { it.position(0) }

        private fun cubeMesh(): FloatBuffer {
            val p = floatArrayOf(
                -1f,-1f, 1f,  1f,-1f, 1f,  1f, 1f, 1f,  -1f,-1f, 1f,  1f, 1f, 1f,  -1f, 1f, 1f,
                -1f,-1f,-1f, -1f, 1f,-1f,  1f, 1f,-1f,  -1f,-1f,-1f,  1f, 1f,-1f,   1f,-1f,-1f,
                -1f, 1f,-1f, -1f, 1f, 1f,  1f, 1f, 1f,  -1f, 1f,-1f,  1f, 1f, 1f,   1f, 1f,-1f,
                -1f,-1f,-1f,  1f,-1f,-1f,  1f,-1f, 1f,  -1f,-1f,-1f,  1f,-1f, 1f,  -1f,-1f, 1f,
                 1f,-1f,-1f,  1f, 1f,-1f,  1f, 1f, 1f,   1f,-1f,-1f,  1f, 1f, 1f,   1f,-1f, 1f,
                -1f,-1f,-1f, -1f,-1f, 1f, -1f, 1f, 1f,  -1f,-1f,-1f, -1f, 1f, 1f,  -1f, 1f,-1f,
            )
            return floats(*p)
        }

        private fun link(vs: String, fs: String): Int {
            fun compile(type: Int, src: String): Int {
                val id = GLES20.glCreateShader(type)
                GLES20.glShaderSource(id, src)
                GLES20.glCompileShader(id)
                return id
            }
            val prog = GLES20.glCreateProgram()
            GLES20.glAttachShader(prog, compile(GLES20.GL_VERTEX_SHADER, vs))
            GLES20.glAttachShader(prog, compile(GLES20.GL_FRAGMENT_SHADER, fs))
            GLES20.glBindAttribLocation(prog, 0, "aPos")
            GLES20.glLinkProgram(prog)
            return prog
        }

        private fun perspective(fovDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
            val f = (1.0 / Math.tan(Math.toRadians(fovDeg / 2.0))).toFloat()
            val m = FloatArray(16)
            m[0] = f / aspect
            m[5] = f
            m[10] = (far + near) / (near - far)
            m[11] = -1f
            m[14] = (2f * far * near) / (near - far)
            return m
        }

        private fun lookAt(ex: Float, ey: Float, ez: Float, cx: Float, cy: Float, cz: Float): FloatArray {
            var zx = ex - cx; var zy = ey - cy; var zz = ez - cz
            var len = Math.sqrt((zx * zx + zy * zy + zz * zz).toDouble()).toFloat()
            zx /= len; zy /= len; zz /= len
            var xx = zz; var xy = 0f; var xz = -zx
            len = Math.sqrt((xx * xx + xy * xy + xz * xz).toDouble()).toFloat()
            xx /= len; xy /= len; xz /= len
            val yx = zy * xz - zz * xy
            val yy = zz * xx - zx * xz
            val yz = zx * xy - zy * xx
            return floatArrayOf(
                xx, yx, zx, 0f,
                xy, yy, zy, 0f,
                xz, yz, zz, 0f,
                -(xx * ex + xy * ey + xz * ez),
                -(yx * ex + yy * ey + yz * ez),
                -(zx * ex + zy * ey + zz * ez),
                1f,
            )
        }

        private fun translate(x: Float, y: Float, z: Float) = floatArrayOf(
            1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, x, y, z, 1f,
        )

        private fun scale(x: Float, y: Float, z: Float) = floatArrayOf(
            x, 0f, 0f, 0f, 0f, y, 0f, 0f, 0f, 0f, z, 0f, 0f, 0f, 0f, 1f,
        )

        private fun mul(a: FloatArray, b: FloatArray): FloatArray {
            val o = FloatArray(16)
            for (c in 0..3) for (r in 0..3) {
                o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]
            }
            return o
        }
    }
}
