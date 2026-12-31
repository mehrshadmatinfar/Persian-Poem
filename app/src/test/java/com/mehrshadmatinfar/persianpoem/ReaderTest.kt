package com.mehrshadmatinfar.persianpoem

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa-rIR-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @After
    fun clearLocalTestData() {
        val c = rule.activity
        for (name in listOf("reader", "daily", "studio", "scheduled", "volumes")) c
            .getSharedPreferences(name, 0)
            .edit()
            .clear()
            .commit()
    }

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
        waitForUi(8000) { rule.onAllNodesWithText("یادداشت").fetchSemanticsNodes().isNotEmpty() }
        capture("dark")
        rule.runOnIdle { m.root(Tab.Settings) }
        capture("settings")
    }

    @Test
    @Config(sdk = [34, 37])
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
        waitForUi(6000) { rule.onAllNodesWithText("غزلیات").fetchSemanticsNodes().isNotEmpty() }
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
        rule.onNodeWithContentDescription("دیوان حافظ").performClick()
        waitForUi(10000) { m.fortunes.isNotEmpty() && m.page.tab == Tab.Reader }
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
        assertEquals(253, lib.poets.size)
        assertEquals(145660, lib.poets.sumOf { it.works })
        assertEquals(217, lib.poets.count { lib.portrait(it) != null })
        rule.runOnIdle { m.open(Tab.Downloads) }
        capture("downloads")
        val source = System.getenv("GANJOOR_ZIPS") ?: return
        val keys =
            if (System.getenv("GANJOOR_CHECK_ALL") == "1")
                lib.poets.filter { it.archive > 0 }.map { it.key }
            else
                listOf(
                    "hafez",
                    "saadi",
                    "babataher",
                    "saeb",
                    "naserkhosro",
                    "shabestari",
                    "shrab-sphri",
                    "mhdi-akhvan-sals",
                    "ahmd-shamlv",
                )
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
        // FileProvider caches its root by authority. Keep the four formats in one
        // installation because Robolectric creates a fresh cache directory per test.
        val design = falDesign()
        val fal = VerseCard(ctx, design, p.verses, "حافظ", null, p)
        for ((key, mime) in listOf(1 to "image/svg+xml", 2 to "application/pdf")) {
            val shared = shareCards(ctx, fal, design.copy(document = key), 0..0)
            assertEquals(mime, shared.type)
            assertEquals("content", shared.clipData!!.getItemAt(0).uri!!.scheme)
        }
        val multi = shareCards(ctx, pages, jpg.copy(jpeg = false, document = 2), 0..1)
        assertEquals(android.content.Intent.ACTION_SEND, multi.action)
        assertEquals(1, multi.clipData!!.itemCount)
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
    fun seasonalFortune() {
        // 23, 24 and 30 Azar, then 1 Dey. The Gregorian dates shift across years.
        for (start in listOf("2024-12-14", "2025-12-15")) {
            val first = java.time.LocalDate.parse(start)
            for (offset in -1L..7L) {
                val date = first.plusDays(offset)
                assertEquals(date.toString(), offset in 0L..6L, festivalOn(date) == Festival.Azar)
            }
        }
        val m = readyModel()
        rule.runOnIdle { m.root(Tab.Fortune) }
        rule.onNodeWithText("انار").assertDoesNotExist()
        rule.onNodeWithContentDescription("دیوان حافظ").assertExists()
    }

    @Test
    fun calendarBoundariesAndSeasonalThemes() {
        for (start in listOf("2024-03-20", "2025-03-21", "2026-03-21", "2027-03-21")) {
            val first = java.time.LocalDate.parse(start)
            for (offset in -1L..13L) {
                val date = first.plusDays(offset)
                assertEquals(
                    date.toString(),
                    offset in 0L..12L,
                    festivalOn(date) == Festival.Nowruz,
                )
            }
        }
        // In 1402 Esfand ends on Tuesday. The festival still belongs to the preceding Wednesday.
        for (start in listOf("2024-03-12", "2025-03-18", "2026-03-17", "2027-03-16")) {
            val tuesday = java.time.LocalDate.parse(start)
            for (offset in -1L..7L) {
                val date = tuesday.plusDays(offset)
                assertEquals(date.toString(), offset in 0L..1L, festivalOn(date) == Festival.Fire)
            }
        }
        val m = readyModel()
        for ((date, name) in listOf("2026-03-21" to "nowruz", "2026-03-17" to "fire")) {
            val localDate = java.time.LocalDate.parse(date)
            rule.runOnIdle { m.refreshDay(today = localDate) }
            val ref = m.library.daily(localDate).ref
            waitForUi(8000) { m.day?.ref == ref }
            capture(name)
        }
        rule.runOnIdle { m.refreshDay(today = java.time.LocalDate.parse("2026-04-04")) }
        assertEquals(Festival.None, m.festival)
    }

    @Test
    fun navigationAndDailyChoices() {
        val m = readyModel()
        rule.onNodeWithText("همهٔ شاعران").performClick()
        rule.onNodeWithText("روی گوشی").assertExists()
        rule.runOnIdle {
            m.change(m.settings.copy(motion = false))
            m.root(Tab.Home)
        }
        rule.onNodeWithContentDescription("تنظیمات").performClick()
        rule.onNodeWithText("شاعران بیت روز").performScrollTo().performClick()
        rule.onNodeWithText("همه، شامل آثار تازه").assertExists()
        rule.onNodeWithText("حافظ").performClick()
        rule.onNodeWithText("ذخیره").performClick()
        waitForUi(5000) { m.dailySelection.keys.isNotEmpty() }
        rule.onNodeWithText("بیت روز در خانه", substring = true).performScrollTo()
        rule.onNodeWithText("شانس برابر").assertIsDisplayed().performClick()
        waitForUi(5000) { m.dailySelection.method == DailyMethod.EqualPoets }
        assertFalse("hafez" in m.dailySelection.keys)
        assertEquals(m.installed.size - 1, m.dailySelection.keys.size)
        capture("daily")
    }

    @Test
    fun dailyPoolAndRestore() {
        val m = readyModel()
        val c = rule.activity
        assertSame(c.application, m.library.ctx)
        val date = java.time.LocalDate.of(2026, 3, 21)
        val poets = setOf("saadi", "hafez")
        for (method in DailyMethod.entries) {
            val choice = DailySelection(poets, method)
            rule.runOnIdle { m.chooseDaily(choice) }
            val items = (0L..9L).map { m.library.daily(date.plusDays(it)).key }
            assertTrue(items.all { it in poets })
            if (method == DailyMethod.Rotation)
                assertTrue(items.zipWithNext().all { it.first != it.second })
            val second = Library(c.application)
            runBlocking { second.initialize(loadFaces = false) }
            assertEquals(m.library.daily(date).ref, second.daily(date).ref)
        }
        val only = DailySelection(setOf("khayyam"), DailyMethod.EqualPoets)
        rule.runOnIdle { m.chooseDaily(only) }
        waitForUi(8000) { m.day?.key == "khayyam" }
        val data = Backup.decode(Backup.bytes(c, m.library).inputStream())
        rule.runOnIdle {
            m.chooseDaily(DailySelection(setOf("uninstalled")))
            assertTrue(m.library.byKey.getValue(m.library.daily().key).bundled)
            Backup.apply(c, data)
            m.reloadBackup()
        }
        assertEquals(only, m.dailySelection)
        assertEquals("khayyam", m.library.daily().key)
        val invalid =
            """{"format":"PersianPoem","version":1,"books":[],"daily":{"method":"other"},"studio":{},"reader":{}}"""
        assertTrue(runCatching { Backup.decode(invalid.byteInputStream()) }.isFailure)
    }

    @Test
    fun speechOnlyUsesInstalledPersianVoices() {
        fun voice(lang: String, network: Boolean = false, missing: Boolean = false) =
            android.speech.tts.Voice(
                lang,
                java.util.Locale.forLanguageTag(lang),
                300,
                100,
                network,
                if (missing) setOf(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                else emptySet(),
            )
        val unsupported = listOf(voice("en"), voice("fa", true), voice("fa-IR", missing = true))
        assertNull(persianVoice(unsupported))
        val local = voice("fa-IR")
        assertEquals(local, persianVoice(unsupported + local))
        val text = "  بیا تا گل برافشانیم  \n\nو می در ساغر اندازیم\n" + "الف".repeat(300)
        val parts = speechParts(text, 16).toList()
        assertTrue(parts.all { it.length in 1..16 && it.isNotBlank() })
        assertEquals(normal(text), normal(parts.joinToString("")))
        val m = readyModel()
        rule.runOnIdle { m.read("hafez:2130") }
        waitForUi(8000) {
            rule.onAllNodesWithContentDescription("خوانش شعر").fetchSemanticsNodes().isNotEmpty()
        }
        fun startSpeech(): ShadowTextToSpeech {
            rule.onNodeWithContentDescription("خوانش شعر").performClick()
            return shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        }
        val missing = startSpeech()
        missing.onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
        waitForUi(8000) {
            rule.onAllNodesWithText("تنظیمات گفتار").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("بستن").performClick()
        assertTrue(missing.isShutdown)

        ShadowTextToSpeech.addVoice(local)
        val stopped = startSpeech()
        rule.onNodeWithContentDescription("توقف خوانش").performClick()
        stopped.onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
        rule.waitForIdle()
        assertTrue(stopped.isShutdown)
        assertTrue(stopped.spokenTextList.isEmpty())

        val active = startSpeech()
        active.onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
        waitForUi(8000) { active.isShutdown }
        assertEquals(local, active.currentVoice)
        assertEquals(
            speechParts(m.library.poem("hafez:2130")!!.body, 320).toList(),
            active.spokenTextList,
        )
    }

    @Test
    fun holdingDivan() {
        val m = readyModel()
        rule.runOnIdle { m.root(Tab.Fortune) }
        val button = rule.onNodeWithContentDescription("دیوان حافظ")
        button.assertExists()
        rule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1400)
        assertEquals(Tab.Fortune, m.page.tab)
        val active = rule.onNodeWithText("غزل شمارهٔ ", substring = true, useUnmergedTree = true)
        val text =
            active
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                .first()
                .text
        button.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(800)
        rule.mainClock.autoAdvance = true
        waitForUi(5000) { m.fortunes.isNotEmpty() && m.page.tab == Tab.Reader }
        assertEquals(text, m.library.poem(m.fortunes.first())!!.title)
    }

    @Test
    fun restoreReadingAndAlerts() {
        val m = readyModel()
        val c = rule.activity
        val ref = "hafez:2130:1"
        rule.runOnIdle {
            m.updateNote(ref, "یادداشت آزمایشی")
            m.toggle("pins", ref)
            m.change(m.settings.copy(accent = 3, theme = 2))
            m.record("hafez:2130", true)
            m.position("hafez:2130", 2)
            c.getSharedPreferences("studio", 0)
                .edit()
                .putString("template1", falDesign(2).json())
                .apply()
            Daily.prefs(c)
                .edit()
                .putBoolean("randomEnabled", true)
                .putString("times", "700,920,1320")
                .apply()
        }
        val bytes = Backup.bytes(c, m.library)
        val data = Backup.decode(bytes.inputStream())
        assertTrue(
            runCatching { Backup.decode(bytes.copyOf(bytes.size / 2).inputStream()) }.isFailure
        )
        assertTrue(
            runCatching {
                Backup.decode(
                    """{"format":"PersianPoem","version":1,"books":[],"daily":{},"studio":{},"reader":{"accent":999}}"""
                        .byteInputStream()
                )
            }
                .isFailure
        )
        rule.runOnIdle {
            m.updateNote(ref, "")
            m.toggle("pins", ref)
            m.clearHistory()
            m.change(Settings())
            Daily.prefs(c).edit().clear().apply()
            Backup.apply(c, data)
            m.reloadBackup()
            assertEquals("یادداشت آزمایشی", m.note(ref))
            assertEquals(3, m.settings.accent)
            assertTrue(ref in m.pins)
            assertTrue("hafez:2130" in m.fortunes)
            assertEquals(2, m.position("hafez:2130"))
            assertEquals(listOf(700, 920, 1320), Daily.slots(c))
            assertEquals(
                falDesign(2).json(),
                c.getSharedPreferences("studio", 0).getString("template1", ""),
            )
        }
    }

    @Test
    fun differentTimesAndWidget() {
        val m = readyModel()
        val ctx = rule.activity
        org.robolectric.Shadows.shadowOf(ctx.application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        rule.runOnIdle {
            val am =
                org.robolectric.Shadows.shadowOf(
                    ctx.getSystemService(android.app.AlarmManager::class.java)
                )
            val prefs = Daily.prefs(ctx)
            prefs
                .edit()
                .putBoolean("enabled", true)
                .putBoolean("randomEnabled", true)
                .putString("times", "540,600,1000,600")
                .apply()
            Daily.schedule(ctx)
            assertEquals(4, am.scheduledAlarms.size)
            prefs.edit().putString("times", "600,1000").apply()
            Daily.schedule(ctx)
            assertEquals(3, am.scheduledAlarms.size)
            val first = Daily.random(ctx, m.library)
            val second = Daily.random(ctx, m.library)
            assertNotEquals(first.ref, second.ref)
            Daily.notify(ctx, first, first.key, 600)
            Daily.notify(ctx, second, second.key, 1000)
            val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
            assertEquals(2, nm.activeNotifications.map { it.id }.distinct().size)
            val view = ctx.layoutInflater.inflate(R.layout.poem_widget, null)
            val spec = android.view.View.MeasureSpec.EXACTLY
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(960, spec),
                android.view.View.MeasureSpec.makeMeasureSpec(432, spec),
            )
            view.layout(0, 0, 960, 432)
            val b =
                android.graphics.Bitmap.createBitmap(
                    960,
                    432,
                    android.graphics.Bitmap.Config.ARGB_8888,
                )
            view.draw(android.graphics.Canvas(b))
            System.getenv("READER_SNAPSHOTS")?.let { dir ->
                File(dir, "widget.png").outputStream().use {
                    b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            b.recycle()
        }
    }

    @Test
    fun falCardsAndDocuments() {
        val m = readyModel()
        val c = rule.activity
        val p = m.library.poem("hafez:2130")!!
        assertEquals(p.body, textOf(p, null, null))
        assertEquals(p.verses[1] + "\n\n— حافظ", textOf(p, 1, "حافظ"))
        val all =
            if (System.getenv("CHECK_ALL_FAL") == "1") m.ghazals.map { m.library.poem(it.ref)!! }
            else listOf(p)
        all.forEachIndexed { i, poem ->
            val design = falDesign(i % 6)
            val card = VerseCard(c, design, poem.verses, "حافظ", null, poem)
            assertEquals(1, card.count)
            val parts = mutableListOf<String>()
            card.positions(0) { layout, _, y ->
                assertTrue(poem.ref, y >= 0f && y + layout.height <= design.height)
                parts.add(layout.text.toString())
            }
            assertEquals(poem.verses.joinToString("\n"), parts[1])
            assertEquals(poem.summary, parts.last())
        }
        val boxed = falDesign(6)
        assertEquals(boxed, Design.decode(boxed.json()))
        for (poem in all) {
            val card = VerseCard(c, boxed, poem.verses, "حافظ", null, poem)
            val box = requireNotNull(card.summaryBox)
            val parts = mutableListOf<String>()
            card.positions(0) { layout, x, y ->
                if (parts.size < 2) {
                    assertTrue(poem.ref, y >= 0 && y + layout.height < box.top)
                } else {
                    assertTrue(poem.ref, y > box.top && y + layout.height < box.bottom)
                    assertTrue(poem.ref, x > box.left && x + layout.width < box.right)
                }
                parts.add(layout.text.toString())
            }
            assertEquals(poem.verses.joinToString("\n"), parts[1])
            assertEquals(poem.summary, parts.last())
        }
        val boxedSvg = java.io.ByteArrayOutputStream()
        VerseCard(c, boxed, p.verses, "حافظ", null, p).svg(0, boxedSvg)
        assertTrue(boxedSvg.toString("UTF-8").contains(SUMMARY_COLOR))
        for ((i, motif) in listOf(4 to Ornament.Pomegranate, 5 to Ornament.Hafez)) {
            val themed = Design.decode(falDesign(i).json())
            assertEquals(motif, themed.ornament)
            val output = java.io.ByteArrayOutputStream()
            VerseCard(c, themed, p.verses, "حافظ", null, p).svg(0, output)
            assertTrue(output.toString("UTF-8").contains(motif.path))
        }
        val design = falDesign().copy(signature = "test <&>")
        val card = VerseCard(c, design, p.verses, "حافظ", null, p)
        val svg = java.io.ByteArrayOutputStream()
        card.svg(0, svg)
        val xml =
            javax.xml.parsers.DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(svg.toByteArray().inputStream())
        assertTrue(xml.getElementsByTagName("text").length > 10)
        assertTrue(xml.documentElement.textContent.contains("test <&>"))
        val pdf = java.io.ByteArrayOutputStream()
        writePdf(card, design, 0..0, pdf)
        assertTrue(String(pdf.toByteArray().take(4).toByteArray()) == "%PDF")
        System.getenv("READER_SNAPSHOTS")?.let { dir ->
            File(dir, "sample.svg").writeBytes(svg.toByteArray())
            File(dir, "sample.pdf").writeBytes(pdf.toByteArray())
            repeat(7) { i ->
                val bitmap = VerseCard(c, falDesign(i), p.verses, "حافظ", null, p).bitmap(0)
                File(dir, "fal$i.png").outputStream().use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
        }
    }
}
