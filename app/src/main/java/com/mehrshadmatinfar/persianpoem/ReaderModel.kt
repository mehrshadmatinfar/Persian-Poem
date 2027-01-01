package com.mehrshadmatinfar.persianpoem

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Tab {
    Home,
    Library,
    Fortune,
    Search,
    Saved,
    Settings,
    Poet,
    Book,
    Reader,
    Downloads,
    Credits,
}

data class Page(
    val tab: Tab,
    val key: String = "",
    val label: String = "",
    val line: Int = -1,
    val query: String = "",
)

data class Settings(
    val theme: Int = 0,
    val font: Int = 0,
    val size: Int = 21,
    val gap: Int = 16,
    val numbers: Boolean = true,
    val keep: Boolean = false,
    val motion: Boolean = true,
    val en: Boolean = false,
    val paired: Boolean = false,
    val accent: Int = 0,
    val traditional: Boolean = false,
    val gardenMotion: Boolean = true,
)

class ReaderModel(app: Application) : AndroidViewModel(app) {
    val library = Library(app)
    private val prefs = app.getSharedPreferences("reader", Context.MODE_PRIVATE)

    private fun loadSettings() =
        Settings(
            prefs.getInt("theme", 0),
            prefs.getInt("font", 0),
            prefs.getInt("size", 21),
            prefs.getInt("gap", 16),
            prefs.getBoolean("numbers", true),
            prefs.getBoolean("keep", false),
            prefs.getBoolean("motion", true),
            prefs.getBoolean("en", false),
            prefs.getBoolean("paired", false),
            prefs.getInt("accent", 0),
            prefs.getBoolean("traditional", false),
            prefs.getBoolean("gardenMotion", true),
        )

    var settings by mutableStateOf(loadSettings())
        private set

    fun change(s: Settings) {
        settings = s
        prefs
            .edit()
            .putInt("theme", s.theme)
            .putInt("accent", s.accent)
            .putBoolean("traditional", s.traditional)
            .putBoolean("gardenMotion", s.gardenMotion)
            .putInt("font", s.font)
            .putInt("size", s.size)
            .putInt("gap", s.gap)
            .putBoolean("numbers", s.numbers)
            .putBoolean("keep", s.keep)
            .putBoolean("motion", s.motion)
            .putBoolean("en", s.en)
            .putBoolean("paired", s.paired)
            .apply()
    }

    fun tr(fa: String, en: String) = if (settings.en) en else fa

    val stack = mutableStateListOf(Page(Tab.Home))
    val page
        get() = stack.last()

    val installed = mutableStateListOf<Poet>()
    var ready by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var day by mutableStateOf<Poem?>(null)
    var ghazals = listOf<Poem>()
    var query by mutableStateOf("")
    var filter by mutableStateOf("")
    var savedTab by mutableIntStateOf(0)
    var poetQuery by mutableStateOf("")
    val progress = mutableStateMapOf<String, Float>()
    val jobs = mutableMapOf<String, Job>()

    fun toast(s: String) =
        Toast.makeText(getApplication<Application>(), s, Toast.LENGTH_LONG).show()

    internal var clock by mutableStateOf(java.time.ZonedDateTime.now())
        private set

    private val date by derivedStateOf { clock.toLocalDate() }
    internal val festival by derivedStateOf { festivalOn(date) }
    internal var dailySelection by mutableStateOf(DailySelection.read(Daily.prefs(app)))
        private set

    private var dayJob: Job? = null

    internal fun chooseDaily(selection: DailySelection) {
        if (selection == dailySelection) return
        selection.save(Daily.prefs(getApplication()))
        dailySelection = selection
        refreshDay(force = true)
    }

    fun refreshDay(
        force: Boolean = false,
        now: java.time.ZonedDateTime = java.time.ZonedDateTime.now(),
    ) {
        val today = now.toLocalDate()
        val previous = date
        clock = now
        if (!force && previous == today) return
        if (!ready) return
        dayJob?.cancel()
        dayJob = viewModelScope.launch {
            val verse =
                try {
                    withContext(Dispatchers.IO) { library.daily(today) }
                } catch (_: android.database.sqlite.SQLiteException) {
                    toast(tr("دریافت بیت روز ممکن نشد.", "Could not load the daily verse."))
                    return@launch
                }
            day = verse
            Daily.display(getApplication(), verse, library.byKey.getValue(verse.key).name)
        }
    }

    init {
        start()
    }

    fun start() = viewModelScope.launch {
        failed = false
        try {
            withContext(Dispatchers.IO) {
                library.initialize()
                ghazals = library.ghazals()
            }
            installed.clear()
            installed.addAll(library.poets.filter(library::installed))
            clock = java.time.ZonedDateTime.now()
            val today = date
            day = withContext(Dispatchers.IO) { library.daily(today) }
            ready = true
        } catch (e: Exception) {
            failed = true
        }
    }

    var source by mutableStateOf(Source.entries[prefs.getInt("source", 0)])
        private set

    var importing by mutableStateOf(false)
    var queue by mutableStateOf<Job?>(null)
    var status by mutableStateOf("")
    var changes by mutableIntStateOf(0)
    private val lock = Mutex()

    fun choose(s: Source) {
        source = s
        prefs.edit().putInt("source", s.ordinal).apply()
        status = ""
    }

    private suspend fun accept(p: Poet) {
        if (p.key == "hafez") ghazals = withContext(Dispatchers.IO) { library.ghazals() }
        if (p !in installed) installed.add(p)
        refreshDay(force = true)
        changes++
        status = tr("نصب شد", "Installed") + " · " + p.name
    }

    fun refreshDirectory() {
        if (importing) return
        importing = true
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { directoryUpdate() }
                library.appendNew(json)
                status =
                    tr("فهرست گنجور به‌روز است", "Ganjoor directory is current") +
                        " · " +
                        num(library.poets.size)
            } catch (e: Exception) {
                status = tr("دریافت فهرست ممکن نشد", "Could not refresh the directory")
            } finally {
                importing = false
            }
        }
    }

    fun fromDevice(uri: Uri) {
        if (importing) return
        importing = true
        viewModelScope.launch {
            try {
                val p =
                    withContext(Dispatchers.IO) {
                        lock.withLock { library.importUri(getApplication(), uri) }
                    }
                accept(p)
            } catch (e: Exception) {
                status =
                    tr(
                        "یک فایل تک‌شاعری GDB، ZIP گنجور یا بستهٔ برنامه انتخاب کنید.",
                        "Choose a single-poet GDB, Ganjoor ZIP or app pack.",
                    )
            } finally {
                importing = false
            }
        }
    }

    private suspend fun transfer(p: Poet, s: Source): Boolean {
        val job = currentCoroutineContext().job
        jobs[p.key] = job
        progress[p.key] = 0f
        try {
            withContext(Dispatchers.IO) {
                lock.withLock { library.acquire(p, s) { f -> progress[p.key] = f } }
            }
            accept(p)
            return true
        } catch (e: CancellationException) {
            status = tr("متوقف شد", "Paused") + " · " + p.name
            throw e
        } catch (e: Exception) {
            status =
                tr(
                    "دریافت کامل نشد. اینترنت و منبع را بررسی کنید.",
                    "Check connection and source.",
                ) + " · " + p.name
            return false
        } finally {
            progress.remove(p.key)
            jobs.remove(p.key)
        }
    }

    fun download(p: Poet) {
        if (p.key in progress || queue != null) return
        val selected = source
        viewModelScope.launch { transfer(p, selected) }
    }

    fun downloadAll(list: List<Poet>, selected: Source = source) {
        if (queue != null || list.isEmpty()) return
        queue =
            viewModelScope.launch(start = CoroutineStart.LAZY) {
                var failed = 0
                try {
                    list.forEachIndexed { i, p ->
                        ensureActive()
                        status = num(i + 1) + " / " + num(list.size)
                        if (!transfer(p, selected)) failed++
                    }
                    status =
                        tr("دریافت شد", "Installed") +
                            " · " +
                            num(list.size - failed) +
                            " / " +
                            num(list.size)
                } finally {
                    queue = null
                }
            }
        queue?.start()
    }

    fun remove(p: Poet) {
        try {
            library.remove(p)
            installed.remove(p)
            refreshDay(force = true)
            if (filter == p.key) filter = ""
        } catch (e: Exception) {
            toast(tr("حذف انجام نشد", "Could not remove volume"))
        }
    }

    fun root(t: Tab) {
        stack.clear()
        stack.add(Page(t))
    }

    fun open(t: Tab, k: String = "", label: String = "") {
        stack.add(Page(t, k, label))
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else root(Tab.Home)
    }

    fun read(ref: String, line: Int = -1, query: String = "", replace: Boolean = false) {
        if (replace && page.tab == Tab.Reader) stack.removeAt(stack.lastIndex)
        stack.add(Page(Tab.Reader, ref, line = line, query = query))
    }

    fun random(p: Poet? = null, replace: Boolean = false) {
        val pool = if (p != null) listOf(p) else installed.toList()
        var draw = (1..pool.sumOf { library.count(it) }).random()
        for (poet in pool) {
            if (draw <= library.count(poet)) {
                val seq = draw
                val origin = page
                viewModelScope.launch {
                    val poem =
                        withContext(Dispatchers.IO) {
                            runCatching { library.at(poet, seq) }.getOrNull()
                        }
                    if (page == origin && poem != null) read(poem.ref, replace = replace)
                }
                return
            }
            draw -= library.count(poet)
        }
    }

    private fun string(k: String) = prefs.getString(k, "").orEmpty()

    private fun put(k: String, v: String) = prefs.edit().putString(k, v).apply()

    fun list(k: String) =
        mutableStateListOf<String>().apply {
            addAll(string(k).split('|').filter { it.isNotEmpty() })
        }

    val hearts = list("hearts")
    val pins = list("pins")
    val recent = list("recent")
    val notes = list("notes")
    val fortunes = list("fortunes")
    val favPoets = list("favPoets")

    private fun write(k: String, l: List<String>) = put(k, l.joinToString("|"))

    fun toggle(k: String, ref: String) {
        val l =
            when (k) {
                "hearts" -> hearts
                "pins" -> pins
                else -> favPoets
            }
        if (!l.remove(ref)) l.add(0, ref)
        write(k, l)
    }

    fun record(ref: String, fortune: Boolean = false) {
        val l = if (fortune) fortunes else recent
        l.remove(ref)
        l.add(0, ref)
        if (l.size > 100) l.removeAt(l.lastIndex)
        write(if (fortune) "fortunes" else "recent", l)
    }

    fun clearHistory() {
        recent.clear()
        fortunes.clear()
        write("recent", recent)
        write("fortunes", fortunes)
    }

    var revision by mutableIntStateOf(0)

    fun note(ref: String) = string("note.$ref")

    fun updateNote(ref: String, value: String) {
        put("note.$ref", value.trim())
        notes.remove(ref)
        if (value.isNotBlank()) notes.add(0, ref)
        write("notes", notes)
        revision++
    }

    var restored by mutableIntStateOf(0)

    fun reloadBackup() {
        settings = loadSettings()
        source = Source.entries[prefs.getInt("source", 0)]
        mapOf(
                "notes" to notes,
                "hearts" to hearts,
                "pins" to pins,
                "recent" to recent,
                "fortunes" to fortunes,
                "favPoets" to favPoets,
            )
            .forEach { (k, v) ->
                v.clear()
                v.addAll(list(k))
            }
        dailySelection = DailySelection.read(Daily.prefs(getApplication()))
        refreshDay(force = true)
        restored++
        revision++
        Daily.schedule(getApplication())
    }

    fun position(ref: String) = prefs.getInt("at.$ref", 0)

    fun position(ref: String, line: Int) = prefs.edit().putInt("at.$ref", line).apply()
}
