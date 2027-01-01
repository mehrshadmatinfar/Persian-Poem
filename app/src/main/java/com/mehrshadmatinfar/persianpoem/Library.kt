package com.mehrshadmatinfar.persianpoem

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray

data class Poet(
    val key: String,
    val name: String,
    val full: String,
    val bio: String,
    val count: Int,
    val bytes: Int,
    val size: Int,
    val sha: String,
    val bundled: Boolean,
    val number: Int = 0,
    val century: Int = 0,
    val archive: Int = 0,
    val works: Int = 0,
) {
    val fileName
        get() = "$key.db.gz"
}

data class Poem(
    val key: String,
    val id: Int,
    val seq: Int,
    val title: String,
    val first: String,
    val book: String,
    val body: String = "",
    val meter: String = "",
    val summary: String = "",
    val url: String = "",
    val traditional: Boolean = false,
) {
    val summaryTitle
        get() = if (traditional) "تعبیر سنتی فال" else "تفسیر ادبی گنجور"

    val ref
        get() = "$key:$id"

    val verses by lazy { body.split("\n\n") }
}

fun normal(text: String) = buildString {
    text.lowercase().forEach { c ->
        val mapped =
            when (c) {
                'ي',
                'ى',
                'ئ' -> 'ی'
                'ك' -> 'ک'
                'آ',
                'أ',
                'إ' -> 'ا'
                'ؤ' -> 'و'
                'ۀ',
                'ة' -> 'ه'
                in '۰'..'۹' -> '0' + (c - '۰')
                in '٠'..'٩' -> '0' + (c - '٠')
                else -> c
            }
        if (mapped.isLetterOrDigit()) append(mapped)
    }
}

class Library(internal val ctx: Context) {
    private val packs =
        JSONArray(ctx.assets.open("catalog.json").bufferedReader().use { it.readText() }).let { a ->
            List(a.length()) { i ->
                a.getJSONObject(i).run {
                    Poet(
                        getString("key"),
                        getString("name"),
                        getString("full"),
                        getString("bio"),
                        getInt("count"),
                        getInt("bytes"),
                        getInt("size"),
                        getString("sha"),
                        getBoolean("bundled"),
                    )
                }
            }
        }
    private val prefs = ctx.getSharedPreferences("volumes", Context.MODE_PRIVATE)
    val poets = mutableStateListOf<Poet>()
    val byKey = linkedMapOf<String, Poet>()
    private val faces = mutableMapOf<String, ByteArray>()

    init {
        val all =
            JSONArray(ctx.assets.open("directory.json").bufferedReader().use { it.readText() })
        val fallback = packs.associateBy { it.key }
        for (i in 0 until all.length()) {
            val row = all.getJSONObject(i)
            val key = row.getString("key")
            val p =
                fallback[key]
                    ?: Poet(
                        key,
                        row.getString("name"),
                        row.getString("full"),
                        row.getString("bio"),
                        row.getInt("works"),
                        0,
                        0,
                        "",
                        false,
                    )
            byKey[key] =
                p.copy(
                    number = row.getInt("number"),
                    century = row.getInt("century"),
                    archive = row.getInt("archive"),
                    works = row.getInt("works"),
                )
        }
        poets.addAll(
            byKey.values.sortedBy { p ->
                packs.indexOfFirst { it.key == p.key }.let { if (it < 0) 1000 else it }
            }
        )
        appendNew(prefs.getString("directory", null))
    }

    fun appendNew(text: String?) {
        if (text == null) return
        val list = org.json.JSONObject(text).getJSONArray("Poets")
        require(list.length() in 1..2000)
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val k = obj.optString("FullUrl").removePrefix("/")
            val id = obj.optInt("Id")
            val name = obj.optString("Nickname").take(80)
            if (
                k.matches(Regex("[a-z0-9_-]{1,60}")) &&
                    id > 0 &&
                    name.isNotBlank() &&
                    k !in byKey &&
                    byKey.values.none { it.number == id }
            ) {
                val p = Poet(k, name, name, "", 0, 0, 0, "", false, id, archive = 1)
                byKey[k] = p
                poets.add(p)
            }
        }
        if (prefs.getString("directory", null) != text)
            prefs.edit().putString("directory", text).apply()
    }

    fun portrait(p: Poet) = faces[p.key]

    val dir = File(ctx.noBackupFilesDir, "poetry").apply { mkdirs() }

    private fun baseFile(p: Poet) = File(dir, p.key + "-" + p.sha + ".db")

    fun overrideFile(p: Poet) = File(dir, p.key + ".ganjoor.db")

    private fun file(p: Poet) = overrideFile(p).takeIf { it.isFile } ?: baseFile(p)

    fun count(p: Poet) = if (overrideFile(p).isFile) prefs.getInt(p.key, p.works) else p.count

    fun rememberCount(p: Poet, n: Int) {
        prefs.edit().putInt(p.key, n).apply()
    }

    fun installed(p: Poet) =
        overrideFile(p).isFile || (p.size > 0 && baseFile(p).length() == p.size.toLong())

    fun remove(p: Poet) {
        check(!p.bundled)
        overrideFile(p).delete()
        baseFile(p).delete()
        check(!installed(p))
    }

    fun originalSummaries(p: Poet): Map<Int, Pair<String, String>> {
        return SQLiteDatabase.openDatabase(
                baseFile(p).path,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
            .use { db ->
                db.rawQuery("SELECT id,meter,summary FROM poems", null).use { c ->
                    buildMap {
                        while (c.moveToNext()) put(c.getInt(0), c.getString(1) to c.getString(2))
                    }
                }
            }
    }

    suspend fun initialize(loadFaces: Boolean = true) {
        for (p in poets) if (p.bundled && baseFile(p).length() != p.size.toLong())
            ctx.assets.open(p.key + ".db.pp").use { install(p, it) {} }
        if (loadFaces)
            ZipInputStream(ctx.assets.open("portraits.zip").buffered()).use { z ->
                while (true) {
                    val entry = z.nextEntry ?: break
                    faces[entry.name.substringBeforeLast('.')] = z.readBytes()
                }
            }
    }

    suspend fun install(p: Poet, source: InputStream, progress: (Float) -> Unit) {
        val packed = File.createTempFile("pack", ".tmp", dir)
        val tmp = File.createTempFile("volume", ".tmp", dir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(32768)
            var read = 0
            packed.outputStream().use { out ->
                while (true) {
                    coroutineContext.ensureActive()
                    val n = source.read(buf)
                    if (n < 0) break
                    read += n
                    check(read <= p.bytes)
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    progress(read.toFloat() / p.bytes)
                }
            }
            check(
                read == p.bytes && digest.digest().joinToString("") { "%02x".format(it) } == p.sha
            )
            GZIPInputStream(packed.inputStream().buffered()).use { zip ->
                tmp.outputStream().buffered().use { out ->
                    check(zip.copyTo(out) == p.size.toLong())
                }
            }
            coroutineContext.ensureActive()
            check(tmp.renameTo(baseFile(p)))
        } finally {
            tmp.delete()
            packed.delete()
        }
    }

    private fun <T> query(key: String, action: (SQLiteDatabase) -> T): T {
        val db =
            SQLiteDatabase.openDatabase(
                file(byKey.getValue(key)).path,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
        return db.use(action)
    }

    fun books(key: String) =
        query(key) { db ->
            db.rawQuery("SELECT book, count(*) FROM poems GROUP BY book ORDER BY min(seq)", null)
                .use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) }
                }
        }

    private fun rows(
        key: String,
        clause: String,
        args: Array<String> = emptyArray(),
        full: Boolean = false,
    ) =
        query(key) { db ->
            val more = if (full) ",body,meter,summary,url" else ",url"
            db.rawQuery("SELECT id,seq,title,first,book$more FROM poems $clause", args).use { c ->
                buildList {
                    fun value(i: Int) = if (full) c.getString(i) else ""
                    while (c.moveToNext()) add(
                        Poem(
                            key,
                            c.getInt(0),
                            c.getInt(1),
                            c.getString(2),
                            c.getString(3),
                            c.getString(4),
                            value(5),
                            value(6),
                            value(7),
                            c.getString(if (full) 8 else 5).orEmpty(),
                        )
                    )
                }
            }
        }

    fun book(key: String, title: String) = rows(key, "WHERE book=? ORDER BY seq", arrayOf(title))

    private val interpretations by lazy {
        ctx.assets.open("hafez-faal.json").bufferedReader().use {
            org.json.JSONObject(it.readText())
        }
    }

    fun poem(ref: String, traditional: Boolean = false): Poem? {
        val key = ref.substringBefore(':')
        if (byKey[key]?.let(::installed) != true) return null
        val poem =
            rows(key, "WHERE id=?", arrayOf(ref.substringAfter(':').substringBefore(':')), true)
                .firstOrNull() ?: return null
        if (!traditional || key != "hafez" || !poem.url.startsWith("/hafez/ghazal/")) return poem
        val text = interpretations.optString(poem.url.trimEnd('/'))
        return if (text.isBlank()) poem else poem.copy(summary = text, traditional = true)
    }

    fun at(p: Poet, seq: Int) = rows(p.key, "WHERE seq=?", arrayOf(seq.toString()), true).single()

    fun ghazals() = rows("hafez", "WHERE url LIKE '/hafez/ghazal/sh%' ORDER BY seq")

    fun search(key: String, q: String, limit: Int) =
        rows(
            key,
            "WHERE instr(search,?)>0 ORDER BY seq LIMIT ?",
            arrayOf(normal(q), limit.toString()),
        )

    fun saved(refs: List<String>): Map<String, Poem> {
        val all = mutableMapOf<String, Poem>()
        for ((k, group) in refs.groupBy { it.substringBefore(':') }) {
            if (byKey[k]?.let(::installed) != true) continue
            for (chunk in group.map { it.split(':')[1] }.distinct().chunked(200)) {
                rows(
                        k,
                        "WHERE id IN (" + chunk.joinToString(",") { "?" } + ")",
                        chunk.toTypedArray(),
                        true,
                    )
                    .forEach { all[it.ref] = it }
            }
        }
        return all
    }
}
