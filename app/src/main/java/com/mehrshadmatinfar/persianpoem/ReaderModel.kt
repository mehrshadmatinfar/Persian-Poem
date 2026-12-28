package com.mehrshadmatinfar.persianpoem

import android.app.Application
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.*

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
)

class ReaderModel(app: Application) : AndroidViewModel(app) {
    val library = Library(app)
    private val prefs = app.getSharedPreferences("reader", Context.MODE_PRIVATE)
    var settings by
        mutableStateOf(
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
            )
        )
        private set

    fun change(s: Settings) {
        settings = s
        prefs
            .edit()
            .putInt("theme", s.theme)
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

    init {
        start()
    }

    fun start() =
        viewModelScope.launch {
            failed = false
            try {
                withContext(Dispatchers.IO) {
                    library.initialize()
                    ghazals = library.ghazals()
                }
                installed.clear()
                installed.addAll(library.poets.filter(library::installed))
                day =
                    withContext(Dispatchers.IO) {
                        val today = LocalDate.now().toEpochDay()
                        val p = installed[(today % 5).toInt()]
                        library.at(p, 1 + ((today * 757 + 31) % p.count).toInt())
                    }
                ready = true
            } catch (e: Exception) {
                failed = true
            }
        }

    fun download(p: Poet) {
        if (p.key in progress || p in installed) return
        progress[p.key] = 0f
        jobs[p.key] =
            viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) { library.download(p) { f -> progress[p.key] = f } }
                    installed.add(p)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    toast(
                        tr(
                            "دریافت ${p.name} کامل نشد. اینترنت و فضای دستگاه را بررسی کنید.",
                            "Could not install ${p.name}. Check network and storage.",
                        )
                    )
                } finally {
                    progress.remove(p.key)
                    jobs.remove(p.key)
                }
            }
    }

    fun remove(p: Poet) {
        try {
            library.remove(p)
            installed.remove(p)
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
        var draw = (1..pool.sumOf { it.count }).random()
        for (poet in pool) {
            if (draw <= poet.count) {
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
            draw -= poet.count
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

    fun position(ref: String) = prefs.getInt("at.$ref", 0)

    fun position(ref: String, line: Int) = prefs.edit().putInt("at.$ref", line).apply()
}
