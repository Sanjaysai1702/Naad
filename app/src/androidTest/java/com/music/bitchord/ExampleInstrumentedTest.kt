package com.music.bitchord

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test fun launchAndRecreateAcrossAppearanceModes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.naad.app", context.packageName)
        val originalGlass = AppSettings.liquidGlass.value
        val original = AppSettings.themeMode.value
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                for (mode in ThemeMode.entries) {
                    scenario.onActivity { AppSettings.setThemeMode(mode) }
                    scenario.recreate()
                    scenario.onActivity {
                        assertEquals(mode, AppSettings.themeMode.value)
                        assertEquals(originalGlass, AppSettings.liquidGlass.value)
                        assertTrue(it.window.decorView.isAttachedToWindow)
                    }
                }
            } finally {
                AppSettings.setThemeMode(original)
            }
        }
    }
}
