package app.lanternloom.game

import android.content.Context
import java.io.File
import java.io.FileOutputStream

object Breadcrumbs {
    private const val LOG = "startup_breadcrumbs.txt"
    private const val PREVIOUS = "startup_breadcrumbs.prev.txt"
    private const val REACHED = "startup_reached_frame"

    fun beginLaunch(context: Context) {
        val log = File(context.filesDir, LOG)
        val previous = File(context.filesDir, PREVIOUS)
        if (log.isFile) log.copyTo(previous, overwrite = true)
        File(context.filesDir, REACHED).delete()
        log.writeText("")
        mark(context, "Application.onCreate")
    }

    fun mark(context: Context, stage: String) {
        val log = File(context.filesDir, LOG)
        FileOutputStream(log, true).use { out ->
            out.write((stage + "\n").toByteArray())
            out.flush()
            out.fd.sync()
        }
    }

    fun markFirstFrame(context: Context) {
        if (File(context.filesDir, REACHED).isFile) return
        mark(context, "first frame")
        FileOutputStream(File(context.filesDir, REACHED)).use { out ->
            out.write(1)
            out.fd.sync()
        }
    }

    fun previousLaunchIncomplete(context: Context): Boolean {
        val previous = File(context.filesDir, PREVIOUS)
        if (!previous.isFile) return false
        val text = previous.readText()
        return text.contains("Application.onCreate") && !text.contains("first frame")
    }

    fun previousReport(context: Context): String {
        val crash = CrashLog.read(context) ?: "No crash stack was recorded."
        val crumbs = File(context.filesDir, PREVIOUS).takeIf { it.isFile }?.readText().orEmpty()
        return "Last crash:\n$crash\n\nStartup breadcrumbs:\n$crumbs"
    }
}
