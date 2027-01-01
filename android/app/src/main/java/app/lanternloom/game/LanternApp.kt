package app.lanternloom.game

import android.app.Application
import java.io.File

class LanternApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Breadcrumbs.beginLaunch(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            CrashLog.write(this, error)
            previous?.uncaughtException(thread, error)
        }
        try {
            NativeCrash.install(File(filesDir, "last_crash.txt").absolutePath)
            Breadcrumbs.mark(this, "native load")
        } catch (error: Throwable) {
            CrashLog.write(this, error)
        }
    }
}
