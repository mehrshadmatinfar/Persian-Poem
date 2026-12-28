package com.mehrshadmatinfar.persianpoem

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa-rIR-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        val dir = System.getenv("READER_SNAPSHOTS") ?: return
        rule.waitForIdle()
        rule.runOnIdle {
            val root = rule.activity.window.decorView
            val bitmap =
                android.graphics.Bitmap.createBitmap(
                    root.width,
                    root.height,
                    android.graphics.Bitmap.Config.ARGB_8888,
                )
            root.draw(android.graphics.Canvas(bitmap))
            File(dir, name + ".png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }

    @Test
    fun localReadingData() {
        val m = rule.activity.model
        rule.waitUntil(45000) { m.ready || m.failed }
        rule.runOnIdle {
            m.change(m.settings.copy(theme = 2, size = 23))
            m.query = "صلاح کار"
            m.filter = "hafez"
            m.root(Tab.Search)
        }
        rule.waitUntil(10000) {
            rule
                .onAllNodesWithText("غزل شمارهٔ ۲", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        capture("search")
        rule.onAllNodesWithText("غزل شمارهٔ ۲", substring = true)[0].performClick()
        rule.waitUntil(10000) {
            rule.onAllNodesWithText("صلاح", substring = true).fetchSemanticsNodes().isNotEmpty() ||
                m.recent.isNotEmpty()
        }
        rule.runOnIdle {
            assertEquals("hafez:2131", m.page.key)
            m.toggle("pins", "hafez:2131:1")
            m.updateNote("hafez:2131:1", "یادداشت")
            m.savedTab = 2
            m.root(Tab.Saved)
        }
        rule.waitUntil(8000) {
            rule.onAllNodesWithText("حافظ · یادداشت").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("حافظ · یادداشت").performClick()
        rule.waitUntil(8000) {
            rule.onAllNodesWithText("یادداشت").fetchSemanticsNodes().isNotEmpty()
        }
        capture("dark")
        rule.runOnIdle { m.root(Tab.Settings) }
        capture("settings")
    }

    @Test
    fun offlineSmoke() {
        val m = rule.activity.model
        rule.waitUntil(45000) { m.ready || m.failed }
        assertTrue(m.ready)
        assertEquals(9328, m.installed.sumOf { it.count })
        assertEquals(495, m.ghazals.size)
        assertEquals("یک", normal("ي‌ك"))
        assertTrue(m.library.search("hafez", "الا یا ایها الساقی", 10).any { it.id == 2130 })
        capture("home")
        rule.onNodeWithText("کتابخانه").performClick()
        capture("library")
        rule.onNodeWithText("حافظ").performClick()
        rule.waitUntil(6000) {
            rule.onAllNodesWithText("غزلیات").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("غزلیات").performClick()
        rule.waitUntil(6000) {
            rule.onAllNodesWithText("غزل شمارهٔ ۱").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("غزل شمارهٔ ۱").performClick()
        rule.waitUntil(6000) {
            rule
                .onAllNodesWithContentDescription("افزودن به علاقه‌مندی‌ها")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        capture("reader")
        rule.onNodeWithContentDescription("افزودن به علاقه‌مندی‌ها").performClick()
        rule.runOnIdle {
            assertTrue("hafez:2130" in m.hearts)
            m.root(Tab.Fortune)
        }
        capture("fortune")
        rule.onNodeWithText("فال بگیر").performClick()
        rule.waitUntil(10000) { m.fortunes.isNotEmpty() }
        assertEquals(Tab.Reader, m.page.tab)
        val volume = m.library.byKey.getValue("babataher")
        runBlocking {
            val bytes = File("../packs/babataher.db.gz").readBytes()
            val bad = bytes.clone()
            bad[51] = bytes[51].inc()
            assertTrue(runCatching { m.library.install(volume, bad.inputStream()) {} }.isFailure)
            assertFalse(m.library.installed(volume))
            m.library.install(volume, bytes.inputStream()) {}
            assertTrue(m.library.books(volume.key).isNotEmpty())
            m.library.remove(volume)
            assertFalse(m.library.installed(volume))
        }
    }
}
