package com.mehrshadmatinfar.persianpoem

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection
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
) {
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

class Library(private val ctx: Context) {
    val poets =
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
    val byKey = poets.associateBy { it.key }
    val dir = File(ctx.noBackupFilesDir, "poetry").apply { mkdirs() }

    private fun file(p: Poet) = File(dir, p.key + "-" + p.sha + ".db")

    fun installed(p: Poet) = file(p).length() == p.size.toLong()

    fun remove(p: Poet) {
        check(!p.bundled)
        check(file(p).delete())
    }

    suspend fun initialize() {
        for (p in poets) if (p.bundled && !installed(p))
            ctx.assets.open(p.key + ".db.pp").use { install(p, it) {} }
    }

    // This is the only network entry point, called by an explicit download action.
    suspend fun download(p: Poet, progress: (Float) -> Unit) {
        require(!p.bundled && byKey[p.key] == p)
        val url =
            "https://raw.githubusercontent.com/mehrshadmatinfar/Persian-Poem/main/packs/" +
                p.fileName
        val c = URL(url).openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 25000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept-Encoding", "identity")
            check(c.responseCode == 200)
            c.inputStream.use { install(p, it, progress) }
        } finally {
            c.disconnect()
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
            check(tmp.renameTo(file(p)))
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
            val more = if (full) ",body,meter,summary,url" else ""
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
                            value(8),
                        )
                    )
                }
            }
        }

    fun book(key: String, title: String) = rows(key, "WHERE book=? ORDER BY seq", arrayOf(title))

    fun poem(ref: String): Poem? {
        val key = ref.substringBefore(':')
        if (byKey[key]?.let(::installed) != true) return null
        return rows(key, "WHERE id=?", arrayOf(ref.substringAfter(':').substringBefore(':')), true)
            .firstOrNull()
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
