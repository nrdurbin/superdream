package app.lanternloom.game

import android.app.Application

class LanternApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            CrashLog.write(this, error)
            previous?.uncaughtException(thread, error)
        }
    }
}
