package app.lanternloom.game

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object CrashLog {
    private const val FILE = "last_crash.txt"

    fun file(context: Context): File = File(context.filesDir, FILE)

    fun write(context: Context, error: Throwable) {
        val text = StringWriter()
        error.printStackTrace(PrintWriter(text))
        runCatching { file(context).writeText(text.toString()) }
    }

    fun read(context: Context): String? {
        val stored = file(context)
        if (!stored.isFile) return null
        return runCatching { stored.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}
