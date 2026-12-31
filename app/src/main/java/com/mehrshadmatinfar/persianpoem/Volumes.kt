package com.mehrshadmatinfar.persianpoem

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.*
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.*

enum class Source {
    Auto,
    Ganjoor,
    Mirror,
    File,
}

private const val MAX_BYTES = 128L * 1024 * 1024

private suspend fun InputStream.store(
    out: File,
    append: Boolean = false,
    total: Long = 0,
    progress: (Float) -> Unit = {},
) {
    val buf = ByteArray(32768)
    var read = if (append) out.length() else 0L
    FileOutputStream(out, append).use { dst ->
        while (true) {
            coroutineContext.ensureActive()
            val n = read(buf)
            if (n == -1) break
            read += n
            check(read <= MAX_BYTES)
            dst.write(buf, 0, n)
            if (total > 0) progress((read.toFloat() / total).coerceAtMost(1f) * .8f)
        }
    }
}

private fun File.hash(): String {
    val md = MessageDigest.getInstance("SHA-256")
    inputStream().buffered().use { s ->
        val b = ByteArray(32768)
        while (true) {
            val n = s.read(b)
            if (n < 0) break
            md.update(b, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private suspend fun fetch(url: String, out: File, progress: (Float) -> Unit) {
    val tag = File(out.path + ".etag")
    val offset = if (tag.isFile && out.isFile) out.length() else 0L
    val c = URL(url).openConnection() as HttpsURLConnection
    try {
        c.connectTimeout = 15000
        c.readTimeout = 24000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept-Encoding", "identity")
        if (offset > 0) {
            c.setRequestProperty("Range", "bytes=$offset-")
            c.setRequestProperty("If-Range", tag.readText())
        }
        if (c.responseCode == 416 && offset > 0) {
            out.delete()
            tag.delete()
            return fetch(url, out, progress)
        }
        val append = c.responseCode == 206
        check(
            c.responseCode == 200 ||
                (append && c.getHeaderField("Content-Range")?.startsWith("bytes $offset-") == true)
        )
        if (!append) {
            out.delete()
            tag.delete()
        }
        c.getHeaderField("ETag")?.let { tag.writeText(it) }
        val total =
            if (c.contentLengthLong > 0) c.contentLengthLong + (if (append) offset else 0L) else 0L
        check(total <= MAX_BYTES)
        c.inputStream.use { it.store(out, append, total, progress) }
        if (total > 0) check(out.length() == total)
    } finally {
        c.disconnect()
    }
}

fun Library.partial(p: Poet) = File(dir, p.key + ".part")

suspend fun Library.acquire(p: Poet, source: Source, progress: (Float) -> Unit) {
    require(source != Source.File)
    if (source != Source.Mirror && p.archive > 0) {
        val zip = partial(p)
        try {
            fetch("https://i.ganjoor.net/android/gdb/" + p.key + ".zip", zip, progress)
            try {
                importBook(zip, p, progress)
                return
            } finally {
                if (coroutineContext.isActive) {
                    zip.delete()
                    File(zip.path + ".etag").delete()
                }
            }
        } catch (e: Exception) {
            coroutineContext.ensureActive()
            if (source != Source.Auto || p.sha.isBlank() || installed(p)) throw e
        }
    }
    check(p.sha.isNotEmpty() && source != Source.Ganjoor)
    val file = File(dir, p.key + ".mirror.part")
    val prefix = if (p.bundled) "app/src/main/assets/" + p.key + ".db.pp" else "packs/" + p.fileName
    fetch(
        "https://raw.githubusercontent.com/mehrshadmatinfar/Persian-Poem/main/" + prefix,
        file,
        progress,
    )
    try {
        file.inputStream().use { install(p, it) { f -> progress(.8f + .2f * f) } }
        overrideFile(p).delete()
    } finally {
        file.delete()
        File(file.path + ".etag").delete()
    }
}

suspend fun Library.importUri(context: Context, uri: Uri): Poet {
    val src = File.createTempFile("user", ".tmp", dir)
    try {
        require(uri.scheme == "content")
        requireNotNull(context.contentResolver.openInputStream(uri)).use { it.store(src) }
        val digest = src.hash()
        val p = poets.find { it.sha == digest }
        if (p != null) {
            src.inputStream().use { install(p, it) {} }
            overrideFile(p).delete()
            return p
        }
        return importBook(src, null) {}
    } finally {
        src.delete()
    }
}

// Read only a single poet from a Ganjoor ZIP/GDB, or the matching rows of a desktop database.
// Never execute SQL from imported content. Write a new database with our own schema.
suspend fun Library.importBook(src: File, expected: Poet?, progress: (Float) -> Unit): Poet {
    val tmp = File.createTempFile("incoming", ".db", dir)
    val output = File.createTempFile("index", ".db", dir)
    try {
        if (src.inputStream().use { it.read() } == 80) {
            ZipInputStream(src.inputStream().buffered()).use { z ->
                var n = 0
                while (true) {
                    val entry = z.nextEntry ?: error("No GDB")
                    check(++n < 20)
                    if (entry.name.endsWith(".gdb", true) || entry.name.endsWith(".s3db", true)) {
                        z.store(tmp)
                        break
                    }
                    check(entry.size in 0..2097152)
                }
            }
        } else src.inputStream().use { it.store(tmp) }
        val db =
            SQLiteDatabase.openDatabase(
                tmp.path,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
        return db.use { input ->
            val tables =
                input
                    .rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND sql NOT LIKE 'CREATE VIRTUAL%'",
                        null,
                    )
                    .use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
            require(tables.containsAll(listOf("poet", "cat", "poem", "verse")))
            val ids =
                input.rawQuery("SELECT id FROM poet LIMIT 501", null).use { c ->
                    buildSet { while (c.moveToNext()) add(c.getInt(0)) }
                }
            val p = expected ?: poets.single { it.number in ids }
            check(p.number in ids)
            val categories = mutableMapOf<Int, Pair<String, Int>>()
            input
                .rawQuery(
                    "SELECT id,text,parent_id FROM cat WHERE poet_id=? LIMIT 5001",
                    arrayOf(p.number.toString()),
                )
                .use { c ->
                    while (c.moveToNext()) categories[c.getInt(0)] =
                        (c.getString(1) ?: "").take(220) to c.getInt(2)
                }
            fun category(id: Int): String {
                var at = id
                val labels = mutableListOf<String>()
                for (depth in 1..20) {
                    val (name, parent) = categories[at] ?: break
                    if (parent != 0) labels.add(0, name)
                    at = parent
                }
                return labels.joinToString(" · ").ifBlank { p.name }
            }
            val extras = if (p.key == "hafez") originalSummaries(p) else emptyMap()
            var count = 0
            SQLiteDatabase.openOrCreateDatabase(output, null).use { out ->
                out.execSQL(
                    "CREATE TABLE poems(seq INTEGER PRIMARY KEY,id INTEGER UNIQUE NOT NULL,book TEXT NOT NULL,title TEXT,first TEXT,body TEXT,search TEXT,meter TEXT,summary TEXT,url TEXT)"
                )
                out.execSQL("CREATE INDEX books ON poems(book)")
                out.beginTransaction()
                try {
                    val sql =
                        """SELECT p.id,p.cat_id,p.title,p.url,v.position,v.text
                        FROM poem p JOIN cat c ON p.cat_id=c.id JOIN verse v ON p.id=v.poem_id
                        WHERE c.poet_id=? ORDER BY p.cat_id,p.id,v.vorder"""
                    input.rawQuery(sql, arrayOf(p.number.toString())).use { c ->
                        var id = -1
                        var title = ""
                        var url = ""
                        var book = ""
                        val lines = StringBuilder()
                        fun flush() {
                            if (lines.isEmpty()) return
                            val text = lines.toString()
                            val meta = extras[id]
                            out.execSQL(
                                "INSERT INTO poems VALUES(NULL,?,?,?,?,?,?,?,?,?)",
                                arrayOf<Any>(
                                    id,
                                    book,
                                    title,
                                    text.substringBefore('\n').take(100),
                                    text,
                                    normal(title) + " " + normal(text),
                                    meta?.first.orEmpty(),
                                    meta?.second.orEmpty(),
                                    url,
                                ),
                            )
                            lines.clear()
                            count++
                            if (count % 40 == 0)
                                progress(
                                    .8f +
                                        .19f *
                                            (count.toFloat() / p.works.coerceAtLeast(1))
                                                .coerceAtMost(1f)
                                )
                        }
                        var last = -1
                        while (c.moveToNext()) {
                            coroutineContext.ensureActive()
                            if (id != c.getInt(0)) {
                                flush()
                                id = c.getInt(0)
                                book = category(c.getInt(1))
                                title = c.getString(2).orEmpty().take(500)
                                url =
                                    c.getString(3).orEmpty().substringAfter("ganjoor.net").take(500)
                                last = -1
                            }
                            val t = c.getString(5).orEmpty().trim()
                            if (t.isBlank()) continue
                            val pos = c.getInt(4)
                            if (lines.isNotEmpty())
                                lines.append(if (last == 0 && pos == 1) "\n" else "\n\n")
                            lines.append(t)
                            last = pos
                            check(lines.length < 370000 && count < 60000)
                        }
                        flush()
                    }
                    check(count > 0)
                    if (p.key == "hafez")
                        check(
                            out.rawQuery(
                                    "SELECT count(*) FROM poems WHERE url LIKE '/hafez/ghazal/sh%'",
                                    null,
                                )
                                .use {
                                    it.moveToFirst()
                                    it.getInt(0)
                                } == 495
                        )
                    out.setTransactionSuccessful()
                } finally {
                    out.endTransaction()
                }
            }
            coroutineContext.ensureActive()
            check(output.renameTo(overrideFile(p)))
            rememberCount(p, count)
            p
        }
    } finally {
        tmp.delete()
        output.delete()
    }
}

fun directoryUpdate(): String {
    val c =
        URL("https://cdn.jsdelivr.net/gh/ganjoor/ganjoor-data@main/manifest.json").openConnection()
            as HttpsURLConnection
    try {
        c.readTimeout = 20000
        c.connectTimeout = 15000
        c.instanceFollowRedirects = false
        check(c.responseCode == 200)
        return c.inputStream.bufferedReader().use { r ->
            buildString {
                val b = CharArray(8192)
                while (true) {
                    val n = r.read(b)
                    if (n < 0) break
                    append(b, 0, n)
                    check(length < 500000)
                }
            }
        }
    } finally {
        c.disconnect()
    }
}
