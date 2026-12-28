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

    // Compose's virtual frame clock does not always drain Robolectric's paused Android looper.
    // Allow background database work to resume on Dispatchers.Main while waiting for UI state.
    private fun waitForUi(timeout: Long, condition: () -> Boolean) {
        rule.waitUntil(timeout) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            condition()
        }
    }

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
        waitForUi(45000) { m.ready || m.failed }
        rule.runOnIdle {
            m.change(m.settings.copy(theme = 2, size = 23))
            m.query = "صلاح کار"
            m.filter = "hafez"
            m.root(Tab.Search)
        }
        waitForUi(10000) {
            rule
                .onAllNodesWithText("غزل شمارهٔ ۲", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        capture("search")
        rule.onAllNodesWithText("غزل شمارهٔ ۲", substring = true)[0].performClick()
        waitForUi(10000) {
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
        waitForUi(8000) {
            rule.onAllNodesWithText("حافظ · یادداشت").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("حافظ · یادداشت").performClick()
        waitForUi(8000) {
            rule.onAllNodesWithText("یادداشت").fetchSemanticsNodes().isNotEmpty()
        }
        capture("dark")
        rule.runOnIdle { m.root(Tab.Settings) }
        capture("settings")
    }

    @Test
    fun offlineSmoke() {
        val m = rule.activity.model
        waitForUi(45000) { m.ready || m.failed }
        assertTrue(m.ready)
        assertEquals(9328, m.installed.sumOf { it.count })
        assertEquals(495, m.ghazals.size)
        assertEquals("یک", normal("ي‌ك"))
        assertTrue(m.library.search("hafez", "الا یا ایها الساقی", 10).any { it.id == 2130 })
        capture("home")
        rule.onNodeWithText("کتابخانه").performClick()
        capture("library")
        rule.onNodeWithText("حافظ").performClick()
        waitForUi(6000) {
            rule.onAllNodesWithText("غزلیات").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("غزلیات").performClick()
        waitForUi(6000) {
            rule.onAllNodesWithText("غزل شمارهٔ ۱").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("غزل شمارهٔ ۱").performClick()
        waitForUi(6000) {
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
        waitForUi(10000) { m.fortunes.isNotEmpty() }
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

    private fun readyModel(): ReaderModel {
        val m = rule.activity.model
        waitForUi(45000) { m.ready || m.failed }
        assertTrue(m.ready)
        return m
    }

    @Test
    fun catalogAndImport() {
        val m = readyModel()
        val lib = m.library
        assertEquals(250, lib.poets.size)
        assertEquals(145085, lib.poets.sumOf { it.works })
        assertEquals(217, lib.poets.count { lib.portrait(it) != null })
        rule.runOnIdle { m.open(Tab.Downloads) }
        capture("downloads")
        val source = System.getenv("GANJOOR_ZIPS") ?: return
        val keys =
            if (System.getenv("GANJOOR_CHECK_ALL") == "1")
                lib.poets.filter { it.archive > 0 }.map { it.key }
            else listOf("hafez", "saadi", "babataher", "saeb", "naserkhosro", "shabestari")
        try {
            runBlocking {
                for (k in keys) {
                    val p = lib.byKey.getValue(k)
                    val zip = File(source, k + ".zip")
                    try {
                        assertEquals(p, lib.importBook(zip, p) {})
                    } catch (e: Exception) {
                        throw AssertionError("Could not import $k", e)
                    }
                    assertTrue(lib.installed(p))
                    assertTrue(lib.count(p) > 0)
                    assertEquals(
                        k,
                        p.works -
                            when (k) {
                                "saeb" -> 3
                                "daye" -> 1
                                else -> 0
                            },
                        lib.count(p),
                    )
                    assertTrue(lib.books(k).isNotEmpty())
                    assertTrue(lib.at(p, 1).body.isNotBlank())
                    assertTrue(lib.at(p, lib.count(p)).body.isNotBlank())
                }
                assertEquals(495, lib.ghazals().size)
                assertTrue(lib.poem("hafez:2130")!!.summary.isNotBlank())
                assertEquals("roodaki", lib.importBook(File(source, "roodaki.zip"), null) {}.key)
                assertTrue(
                    runCatching { lib.importBook(File(source, "hafez.zip"), lib.byKey["saadi"]) {} }
                        .isFailure
                )
                assertTrue(lib.poem("saadi:9323")!!.body.isNotBlank())
            }
        } finally {
            lib.poets.forEach { lib.overrideFile(it).delete() }
        }
    }

    @Test
    fun dailyReminder() {
        val m = readyModel()
        val ctx = rule.activity
        val now = java.time.ZonedDateTime.parse("2026-12-28T10:00:00+03:30[Asia/Tehran]")
        assertEquals(28, Daily.next(now, 620).dayOfMonth)
        assertEquals(29, Daily.next(now, 600).dayOfMonth)
        val app = ctx.application
        org.robolectric.Shadows.shadowOf(app)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        rule.runOnIdle {
            Daily.prefs(ctx).edit().putBoolean("enabled", true).putInt("minute", 1000).apply()
            Daily.schedule(ctx)
            val am = ctx.getSystemService(android.app.AlarmManager::class.java)
            assertTrue(org.robolectric.Shadows.shadowOf(am).scheduledAlarms.isNotEmpty())
            val verse = m.library.daily()
            assertEquals(m.day!!.id, verse.id)
            Daily.notify(ctx, verse, "حافظ")
            assertTrue(
                ctx.getSystemService(android.app.NotificationManager::class.java)
                    .activeNotifications
                    .isNotEmpty()
            )
            val manager =
                org.robolectric.Shadows.shadowOf(
                    android.appwidget.AppWidgetManager.getInstance(ctx)
                )
            val id = manager.createWidget(VerseWidget::class.java, R.layout.poem_widget)
            Daily.display(ctx, verse, "حافظ")
            val view = manager.getViewFor(id)
            assertTrue(
                view
                    .findViewById<android.widget.TextView>(R.id.widget_verse)
                    .text
                    .toString()
                    .startsWith(verse.first)
            )
            val posted =
                ctx.getSystemService(android.app.NotificationManager::class.java)
                    .activeNotifications
                    .first()
            val tap =
                org.robolectric.Shadows.shadowOf(posted.notification.contentIntent).savedIntent
            assertEquals(verse.ref, tap.getStringExtra("poem"))
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(ctx, tap)
        }
        waitForUi(10000) { m.page.tab == Tab.Reader }
        assertEquals(m.day!!.ref, m.page.key)
    }

    @Test
    fun cardStudio() {
        val m = readyModel()
        val ctx = rule.activity
        val p = m.library.poem("hafez:2130")!!
        for (i in 0..2) {
            val d = Design(font = i, width = 1080, height = 1350)
            assertEquals(d, Design.decode(d.json()))
            val card = VerseCard(ctx, d, p.verses, "حافظ", null)
            val out = card.bitmap(0)
            assertEquals(1350, out.height)
            assertEquals(1080, out.width)
            val intent = shareCards(ctx, card, d, 0..0)
            assertEquals("image/png", intent.type)
            assertEquals("content", intent.clipData!!.getItemAt(0).uri!!.scheme)
            System.getenv("READER_SNAPSHOTS")?.let { dir ->
                File(dir, "example$i.png").outputStream().use {
                    out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            out.recycle()
        }
        val square = Design(mode = 3)
        val png = VerseCard(ctx, square, p.verses, "حافظ", null).bitmap(0)
        assertEquals(1080, png.width)
        assertEquals(png.width, png.height)
        assertEquals(0, png.getPixel(0, 0))
        png.recycle()
        val jpg = Design(jpeg = true)
        val pages = VerseCard(ctx, jpg, p.verses, "حافظ", null)
        assertTrue(pages.count > 1)
        val intent = shareCards(ctx, pages, jpg, 0..1)
        assertEquals("image/jpeg", intent.type)
        assertEquals(android.content.Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals(2, intent.clipData!!.itemCount)
        rule.runOnIdle { m.read(p.ref) }
        waitForUi(8000) {
            rule.onAllNodesWithContentDescription("تصویر شعر").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("تصویر شعر").performClick()
        waitForUi(10000) {
            rule.onAllNodesWithContentDescription("پیش‌نمایش").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("کل شعر").performClick()
        rule.onNodeWithText("انتخاب ابیات").assertExists()
    }

    @Test
    fun holdingDivan() {
        val m = readyModel()
        rule.runOnIdle { m.root(Tab.Fortune) }
        val button = rule.onNodeWithText("فال بگیر")
        button.assertExists()
        rule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1400)
        assertEquals(Tab.Fortune, m.page.tab)
        val active = rule.onNodeWithText("غزل شمارهٔ ", substring = true)
        val text =
            active
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                .first()
                .text
        active.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(800)
        rule.mainClock.autoAdvance = true
        waitForUi(5000) { m.fortunes.isNotEmpty() }
        assertEquals(text, m.library.poem(m.fortunes.first())!!.title)
    }
}
