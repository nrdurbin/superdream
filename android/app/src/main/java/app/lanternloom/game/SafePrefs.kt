package app.lanternloom.game

import android.content.SharedPreferences

/** Reads that survive a key whose stored type changed across installs. */
object SafePrefs {
    fun boolean(prefs: SharedPreferences, key: String, default: Boolean): Boolean {
        return try {
            prefs.getBoolean(key, default)
        } catch (_: ClassCastException) {
            prefs.edit().remove(key).apply()
            default
        }
    }

    fun int(prefs: SharedPreferences, key: String, default: Int): Int {
        return try {
            prefs.getInt(key, default)
        } catch (_: ClassCastException) {
            prefs.edit().remove(key).apply()
            default
        }
    }

    fun string(prefs: SharedPreferences, key: String, default: String): String {
        return try {
            prefs.getString(key, default) ?: default
        } catch (_: ClassCastException) {
            prefs.edit().remove(key).apply()
            default
        }
    }
}
