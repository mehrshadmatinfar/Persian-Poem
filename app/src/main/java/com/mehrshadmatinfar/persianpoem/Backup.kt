package com.mehrshadmatinfar.persianpoem

import android.content.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.*
import kotlinx.coroutines.*
import org.json.*

object Backup {
    private const val limit = 16 * 1024 * 1024
    private val ranges =
        mapOf(
            "theme" to 0..4,
            "accent" to tones.indices,
            "font" to 0..2,
            "size" to 14..34,
            "gap" to 4..36,
            "source" to Source.entries.indices,
        )
    private val flags = setOf("paired", "en", "keep", "motion", "numbers", "traditional", "gardenMotion")
    private val refs = setOf("notes", "hearts", "pins", "recent", "fortunes")
    private val name = Regex("[a-zA-Z0-9_-]{1,60}")
    private val ref = Regex("[a-zA-Z0-9_-]{1,60}:[0-9]{1,10}(:[0-9]{1,9})?")
    private val groups = listOf("reader", "studio", "daily")

    private fun prefs(c: Context, k: String) = c.getSharedPreferences(k, Context.MODE_PRIVATE)

    private fun checked(group: String, k: String, v: Any): Any {
        val ok =
            when (group) {
                "reader" ->
                    when {
                        k in ranges -> v is Int && v in ranges.getValue(k)
                        k in flags -> v is Boolean
                        k in refs || k == "favPoets" ->
                            v is String &&
                                (v.isEmpty() ||
                                    v.split('|').all {
                                        (if (k == "favPoets") name else ref).matches(it)
                                    })
                        k.startsWith("note.") -> ref.matches(k.drop(5)) && v is String
                        k.startsWith("at.") -> ref.matches(k.drop(3)) && v is Int && v >= 0
                        else -> false
                    }
                "daily" ->
                    when (k) {
                        "enabled",
                        "randomEnabled" -> v is Boolean
                        "method" -> v is String && DailyMethod.entries.any { it.name == v }
                        "poets" -> v is String && (v.isEmpty() ||
                            v.split('|').let { keys -> keys.size <= 2000 && keys.all(name::matches) })
                        "minute" -> v is Int && v in 0..1439
                        "times" ->
                            v is String &&
                                (v.isEmpty() ||
                                    (v.length <= 120 &&
                                        v.split(',').size <= 24 &&
                                        v.split(',').all { it.toIntOrNull() in 0..1439 }))
                        else -> false
                    }
                "studio" -> {
                    require(k.matches(Regex("template[0-3]")) && v is String && v.length < 8192)
                    val d = Design.decode(v)
                    require(
                        d.width in 320..2560 &&
                            d.height in 320..2560 &&
                            d.width <= 3 * d.height &&
                            d.height <= 3 * d.width
                    )
                    require(
                        d.mode in 0..3 &&
                            d.font in 0..2 &&
                            d.align in 0..2 &&
                            d.signature.length <= 36
                    )
                    require(
                        d.angle in 0f..360f &&
                            d.tint in 0f..1f &&
                            d.scale in 0.55f..1.55f &&
                            d.spacing in 1f..1.8f &&
                            d.gap in 0f..2f &&
                            d.dx in -0.5f..0.5f &&
                            d.dy in -0.5f..0.5f
                    )
                    require(listOf(d.ink, d.bg, d.end).all { it.matches(Regex("#[0-9A-Fa-f]{6}")) })
                    // Never transfer an external content URI into the new installation.
                    return d.copy(photo = "", mode = if (d.mode == 2) 0 else d.mode).json()
                }
                else -> false
            }
        require(ok)
        return v
    }

    data class Snapshot(val data: Map<String, Map<String, Any>>, val books: List<String>)

    fun bytes(c: Context, lib: Library): ByteArray {
        val o = JSONObject().put("format", "PersianPoem").put("version", 1)
        for (g in groups) {
            val group = JSONObject()
            for ((k, v) in prefs(c, g).all) {
                if (g == "daily" && k !in setOf("enabled", "minute", "times", "randomEnabled", "method", "poets"))
                    continue
                if (g == "reader" && k == "restoreBooks") continue
                group.put(k, checked(g, k, requireNotNull(v)))
            }
            o.put(g, group)
        }
        val extras =
            prefs(c, "reader").getString("restoreBooks", "").orEmpty().split('|').filter {
                it.isNotBlank()
            }
        val books =
            lib.poets
                .filter { lib.installed(it) && (!it.bundled || lib.overrideFile(it).exists()) }
                .map { it.key }
        o.put("books", JSONArray((books + extras.filter { it !in lib.byKey }).distinct()))
        return o.toString().toByteArray().also { require(it.size <= limit) }
    }

    fun decode(input: InputStream): Snapshot {
        val buffer = ByteArrayOutputStream()
        val tmp = ByteArray(16384)
        while (true) {
            val n = input.read(tmp)
            if (n < 0) break
            require(buffer.size() + n <= limit)
            buffer.write(tmp, 0, n)
        }
        val o = JSONObject(buffer.toString("UTF-8"))
        require(o.getString("format") == "PersianPoem" && o.getInt("version") == 1)
        val groupsMap =
            groups.associateWith { g ->
                val obj = o.getJSONObject(g)
                obj.keys().asSequence().associateWith { k -> checked(g, k, obj.get(k)) }
            }
        val a = o.getJSONArray("books")
        require(a.length() <= 2000)
        return Snapshot(
            groupsMap,
            List(a.length()) { i -> a.getString(i).also { require(name.matches(it)) } }.distinct(),
        )
    }

    private fun put(p: SharedPreferences, data: Map<String, *>) {
        val edit = p.edit().clear()
        data.forEach { (k, v) ->
            when (v) {
                is Boolean -> edit.putBoolean(k, v)
                is String -> edit.putString(k, v)
                is Int -> edit.putInt(k, v)
                is Long -> edit.putLong(k, v)
            }
        }
        check(edit.commit())
    }

    fun apply(c: Context, backup: Snapshot) {
        val old = groups.associateWith { prefs(c, it).all.toMap() }
        try {
            for (g in groups) {
                val map = backup.data.getValue(g).toMutableMap()
                if (g == "reader") map["restoreBooks"] = backup.books.joinToString("|")
                put(prefs(c, g), map)
            }
        } catch (e: Exception) {
            groups.forEach { runCatching { put(prefs(c, it), old.getValue(it)) } }
            throw e
        }
    }
}

@Composable
fun ReaderModel.BackupSettings() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Backup.Snapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    val names =
        remember(restored) {
            ctx.getSharedPreferences("reader", 0)
                .getString("restoreBooks", "")
                .orEmpty()
                .split('|')
                .filter { it.isNotBlank() }
        }
    val missing =
        remember(names, changes, installed.size, library.poets.size) {
            names
                .mapNotNull { library.byKey[it] }
                .filter { it !in installed || it.bundled && !library.overrideFile(it).exists() }
        }
    fun perform(task: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                task()
            } catch (e: Exception) {
                toast(
                    tr(
                        "فایل پشتیبان معتبر نیست یا دسترسی به فایل ممکن نشد.",
                        "Invalid backup or file access error.",
                    )
                )
            } finally {
                busy = false
            }
        }
    }
    val create =
        rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
            if (uri != null)
                perform {
                    withContext(Dispatchers.IO) {
                        val bytes = Backup.bytes(ctx, library)
                        requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).use {
                            it.write(bytes)
                        }
                    }
                    toast(tr("پشتیبان ذخیره شد", "Backup saved"))
                }
        }
    val open =
        rememberLauncherForActivityResult(OpenDocument()) { uri ->
            if (uri != null)
                perform {
                    pending =
                        withContext(Dispatchers.IO) {
                            requireNotNull(ctx.contentResolver.openInputStream(uri)).use {
                                Backup.decode(it)
                            }
                        }
                }
        }
    val active = !busy && progress.isEmpty() && !importing && queue == null
    Column(Modifier.fillMaxWidth().clip(soft).background(cs.surfaceContainer).padding(16.dp)) {
        Label(tr("پشتیبان‌گیری و بازیابی", "Backup and restore"), 16, bold = true)
        Label(
            tr(
                "یادداشت‌ها، نشان‌ها، تاریخچه، تنظیمات، طرح‌ها و فهرست مجموعه‌ها در یک فایل خوانا ذخیره می‌شوند. عکس‌ها و متن کتاب‌ها در فایل نیستند.",
                "Plain JSON includes notes, bookmarks, history, settings, templates and the book list. Photos and book contents are excluded.",
            ),
            13,
            cs.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                { create.launch("Persian-Poem-" + java.time.LocalDate.now() + ".json") },
                enabled = active,
            ) {
                Label(tr("پشتیبان‌گیری", "Back up"), 14, cs.onPrimary)
            }
            OutlinedButton({ open.launch(arrayOf("*/*")) }, enabled = active) {
                Label(tr("بازیابی", "Restore"), 14, cs.primary)
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (missing.isNotEmpty())
            TextButton(
                {
                    open(Tab.Downloads)
                    downloadAll(missing, Source.Auto)
                },
                enabled = active,
            ) {
                Label(
                    tr("دریافت دوبارهٔ مجموعه‌ها", "Download missing books") +
                        " (" +
                        num(missing.size) +
                        ")",
                    14,
                    cs.primary,
                )
            }
    }
    pending?.let { snapshot ->
        AlertDialog(
            { pending = null },
            title = { Label(tr("بازیابی پشتیبان؟", "Restore backup?"), 18, bold = true) },
            text = {
                Label(
                    tr(
                        "یادداشت‌ها، تاریخچه، نشان‌ها، اعلان‌ها و تنظیمات فعلی با محتوای فایل جایگزین می‌شوند. کتاب‌های نصب‌شده باقی می‌مانند.",
                        "This replaces notes, history, saved items, reminders and settings. Installed books stay on this device.",
                    )
                )
            },
            confirmButton = {
                TextButton({
                    pending = null
                    perform {
                        withContext(Dispatchers.IO) { Backup.apply(ctx, snapshot) }
                        reloadBackup()
                        toast(
                            tr(
                                "بازیابی انجام شد. مجوز اعلان‌ها را روی دستگاه بررسی کنید.",
                                "Restored. Check notification permission on this device.",
                            )
                        )
                    }
                }) {
                    Label(tr("جایگزینی", "Replace"), color = cs.primary)
                }
            },
            dismissButton = { TextButton({ pending = null }) { Label(tr("انصراف", "Cancel")) } },
        )
    }
}
