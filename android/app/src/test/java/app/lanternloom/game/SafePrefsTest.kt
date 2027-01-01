package app.lanternloom.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafePrefsTest {
    @Test
    fun wrongStoredTypeResetsToDefault() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("lantern", Context.MODE_PRIVATE)
        prefs.edit().putInt("fourWay", 1).commit()
        assertTrue(SafePrefs.boolean(prefs, "fourWay", true))
        assertFalse(prefs.contains("fourWay"))
    }
}
