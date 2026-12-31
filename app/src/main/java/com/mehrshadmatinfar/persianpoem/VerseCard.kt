package com.mehrshadmatinfar.persianpoem

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.text.*
import kotlin.math.*
import org.json.JSONObject

internal const val SUMMARY_COLOR = "#8B001B"

val palettes =
    listOf(
        listOf("#073E3A", "#187462", "#FFF5D9"),
        listOf("#F9EACD", "#FFF9EF", "#612C2B"),
        listOf("#172E58", "#346587", "#FFE9AD"),
        listOf("#18171A", "#403338", "#F5D694"),
        listOf("#FFFFFF", "#FFFFFF", "#202826"),
        listOf("#78223D", "#BE6648", "#FFF8E5"),
        listOf("#CDE6DE", "#F4EEDA", "#09413F"),
        listOf("#251C4D", "#774675", "#FFE8CF"),
        listOf("#42747A", "#B1D5C3", "#061D26"),
        listOf("#F4B680", "#F6E7D1", "#612A1B"),
        listOf("#192E28", "#425341", "#FFFFFF"),
        listOf("#EEF1F6", "#B4B9D0", "#191D36"),
    )

// Shared vector outlines keep the printed card and SVG export consistent.
enum class Ornament(val path: String) {
    None(""),
    Pomegranate(
        "M-10 -25 L-17 -43 L-5 -36 L0 -48 L5 -36 L17 -43 L10 -25 " +
            "C51 -23 48 41 0 42 C-48 41 -51 -23 -10 -25 Z " +
            "M-10 -25 Q0 -20 10 -25 M0 -12 V-8 M-13 -6 V-2 M13 -6 V-2 " +
            "M-23 6 V10 M0 4 V8 M23 6 V10 M-12 15 V19 M12 15 V19 M0 25 V29"
    ),
    Hafez(
        "M-48 -8 Q-20 -20 0 -45 Q20 -20 48 -8 Z M-24 -8 L0 -45 L24 -8 " +
            "M-36 -6 V33 M-22 -6 V33 M-8 -6 V33 M8 -6 V33 M22 -6 V33 M36 -6 V33 " +
            "M-41 33 H41 M-47 42 H47"
    );

    val outline by lazy { androidx.core.graphics.PathParser.createPathFromPathData(path) }
}

data class Design(
    val width: Int = 1080,
    val height: Int = 1080,
    val bg: String = "#073E3A",
    val end: String = "#187462",
    val ink: String = "#FFF5D9",
    val mode: Int = 1,
    val angle: Float = 75f,
    val tint: Float = .38f,
    val font: Int = 0,
    val scale: Float = 1f,
    val spacing: Float = 1.06f,
    val gap: Float = .28f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val author: Boolean = true,
    val frame: Boolean = true,
    val shadow: Boolean = false,
    val bold: Boolean = false,
    val align: Int = 0,
    val signature: String = "",
    val photo: String = "",
    val jpeg: Boolean = false,
    val document: Int = 0,
    val fortune: Boolean = false,
    val ornament: Ornament = Ornament.None,
    val boxedSummary: Boolean = false,
) {
    fun json() =
        JSONObject()
            .apply {
                put("w", width)
                put("h", height)
                put("bg", bg)
                put("end", end)
                put("ink", ink)
                put("mode", mode)
                put("angle", angle)
                put("tint", tint)
                put("font", font)
                put("scale", scale)
                put("spacing", spacing)
                put("gap", gap)
                put("dx", dx)
                put("dy", dy)
                put("author", author)
                put("frame", frame)
                put("shadow", shadow)
                put("bold", bold)
                put("align", align)
                put("signature", signature)
                put("photo", photo)
                put("jpeg", jpeg)
                put("document", document)
                put("fortune", fortune)
                put("ornament", ornament.name)
                put("boxedSummary", boxedSummary)
            }
            .toString()

    companion object {
        fun decode(s: String) =
            JSONObject(s).run {
                Design(
                    getInt("w"),
                    getInt("h"),
                    getString("bg"),
                    getString("end"),
                    getString("ink"),
                    getInt("mode"),
                    getDouble("angle").toFloat(),
                    getDouble("tint").toFloat(),
                    getInt("font"),
                    getDouble("scale").toFloat(),
                    getDouble("spacing").toFloat(),
                    getDouble("gap").toFloat(),
                    getDouble("dx").toFloat(),
                    getDouble("dy").toFloat(),
                    getBoolean("author"),
                    getBoolean("frame"),
                    getBoolean("shadow"),
                    getBoolean("bold"),
                    getInt("align"),
                    getString("signature"),
                    getString("photo"),
                    getBoolean("jpeg"),
                    optInt("document", 0).coerceIn(0, 2),
                    optBoolean("fortune", false),
                    Ornament.entries.find { it.name == optString("ornament") } ?: Ornament.None,
                    optBoolean("boxedSummary", false),
                )
            }
    }
}

fun photo(context: Context, uri: Uri): Bitmap {
    val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opt) }
    require(opt.outWidth > 0 && opt.outHeight > 0)
    while (max(opt.outWidth, opt.outHeight) / opt.inSampleSize.coerceAtLeast(1) > 2400) opt
        .inSampleSize = opt.inSampleSize.coerceAtLeast(1) * 2
    opt.inJustDecodeBounds = false
    return context.contentResolver.openInputStream(uri).use {
        requireNotNull(BitmapFactory.decodeStream(it, null, opt))
    }
}

class VerseCard(
    private val c: Context,
    private val d: Design,
    verses: List<String>,
    author: String,
    private val image: Bitmap?,
    private val ghazal: Poem? = null,
) {
    private val w = d.width.toFloat()
    private val h = d.height.toFloat()
    private val u = min(w, h)
    private val inset = u * .09f
    private val lineWidth = (w - 2 * inset).toInt()
    private val ink = Color.parseColor(d.ink)
    private val font =
        c.resources.getFont(listOf(R.font.naskh, R.font.vazir, R.font.nastaliq)[d.font])
    private val pages = mutableListOf<MutableList<StaticLayout>>(mutableListOf())
    val count
        get() = pages.size

    private val byline =
        listOf(if (d.author) author else "", d.signature)
            .filter { it.isNotBlank() }
            .joinToString("  ·  ")
    private val footer = if (byline.isBlank()) null else layout(byline, u * .032f, true)
    private var gap = u * d.gap * .051f
    private val room = h - 2 * inset - (footer?.let { it.height + .04f * u } ?: 0f)

    private fun layout(
        s: String,
        px: Float,
        footer: Boolean = false,
        width: Int = lineWidth,
    ): StaticLayout {
        val paint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = if (footer) c.resources.getFont(R.font.vazir) else font
                color = ink
                textSize = px
                isFakeBoldText = d.bold && !footer
                if (d.shadow) setShadowLayer(u * .007f, 0f, u * .003f, 0x99000000.toInt())
            }
        return StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(
                if (footer || d.align == 0) Layout.Alignment.ALIGN_CENTER
                else if (d.align == 1) Layout.Alignment.ALIGN_NORMAL
                else Layout.Alignment.ALIGN_OPPOSITE
            )
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(true)
            .setLineSpacing(0f, if (footer) 1f else d.spacing)
            .build()
    }

    internal val summaryBox =
        if (d.boxedSummary && d.fortune && ghazal != null) {
            val bottom = min(.88f * h, inset + room)
            RectF(.115f * w, min(.68f * h, bottom - room * .24f), .885f * w, bottom)
        } else null

    private fun fitted(
        text: String,
        maxSize: Float,
        height: Float,
        width: Int,
        caption: Boolean,
    ): StaticLayout {
        var low = .5f
        var high = maxSize
        repeat(13) {
            val mid = (low + high) / 2
            if (layout(text, mid, caption, width).height <= height) low = mid else high = mid
        }
        return layout(text, low, caption, width)
    }

    private fun fitBoxedFortune(p: Poem, box: RectF) {
        val title = layout("فال حافظ  ·  " + p.title, u * .035f, true)
        val width = (box.width() - .08f * u).toInt()
        val header = layout("تفسیر ادبی گنجور", u * .025f, true, width)
        gap = min(u * (.016f + d.gap * .024f), room * .04f)
        val body =
            fitted(
                p.verses.joinToString("\n"),
                u * .055f * d.scale,
                box.top - inset - title.height - gap - .04f * u,
                lineWidth,
                false,
            )
        val summary =
            fitted(
                p.summary,
                u * .032f * d.scale,
                box.height() - header.height - u * .046f,
                width,
                true,
            )
        pages[0].addAll(listOf(title, body, header, summary))
    }

    // The complete text and summary must fit the very same canvas, including the byline.
    private fun fitFortune(p: Poem) {
        val title = layout("فال حافظ  ·  " + p.title, u * .035f, true)
        val header = layout("◆   تفسیر ادبی گنجور   ◆", u * .029f, true)
        val body = p.verses.joinToString("\n")
        fun blocks(size: Float) =
            listOf(title, layout(body, size), header, layout(p.summary, size * .82f, true))
        gap = min(u * (.013f + d.gap * .023f), room * .04f)
        var low = .5f
        var high = u * .055f * d.scale
        repeat(13) {
            val mid = (low + high) / 2
            if (blocks(mid).sumOf { it.height } + 3 * gap <= room) low = mid else high = mid
        }
        pages[0].addAll(blocks(low))
    }

    init {
        when {
            summaryBox != null && ghazal != null -> fitBoxedFortune(ghazal, summaryBox)
            d.fortune && ghazal != null -> fitFortune(ghazal)
            else -> paginate(verses)
        }
    }

    private fun paginate(verses: List<String>) {
        var used = 0f
        for (v in verses) {
            val block = layout(v, u * (if (d.font == 2) .043f else .052f) * d.scale)
            var line = 0
            while (line < block.lineCount) {
                var last = line + 1
                while (
                    last < block.lineCount &&
                        block.getLineBottom(last) - block.getLineTop(line) < room - u * .06f
                ) last++
                val content =
                    if (line == 0 && last == block.lineCount) block
                    else
                        layout(
                            v.substring(block.getLineStart(line), block.getLineEnd(last - 1))
                                .trimEnd(),
                            u * (if (d.font == 2) .043f else .052f) * d.scale,
                        )
                if (used + content.height > room && pages.last().isNotEmpty()) {
                    pages.add(mutableListOf())
                    used = 0f
                }
                pages.last().add(content)
                used += content.height + gap
                line = last
            }
        }
    }

    fun bitmap(index: Int, preview: Boolean = false): Bitmap {
        val factor = if (preview) min(1f, 850f / max(w, h)) else 1f
        val bitmap =
            Bitmap.createBitmap(
                (w * factor).roundToInt(),
                (h * factor).roundToInt(),
                Bitmap.Config.ARGB_8888,
            )
        val cv = Canvas(bitmap)
        cv.scale(factor, factor)
        paintPage(cv, index)
        return bitmap
    }

    fun paintPage(cv: Canvas, index: Int) {
        drawBackground(cv)
        positions(index) { layout, x, y ->
            cv.save()
            cv.translate(x, y)
            layout.draw(cv)
            cv.restore()
        }
    }

    private fun drawBackground(cv: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val start = Color.parseColor(d.bg)
        if (d.mode == 2 && image != null) {
            val scale = max(w / image.width, h / image.height)
            val x = (w - image.width * scale) / 2
            val y = (h - image.height * scale) / 2
            cv.drawBitmap(image, null, RectF(x, y, w - x, h - y), paint)
            cv.drawColor(
                Color.argb(
                    (255 * d.tint).roundToInt(),
                    Color.red(start),
                    Color.green(start),
                    Color.blue(start),
                )
            )
        } else if (d.mode == 1) {
            val a = d.angle * PI / 180
            val span = (w * abs(cos(a)) + h * abs(sin(a))) / 2
            val x = (cos(a) * span).toFloat()
            val y = (sin(a) * span).toFloat()
            paint.shader =
                LinearGradient(
                    w / 2 - x,
                    h / 2 - y,
                    w / 2 + x,
                    h / 2 + y,
                    start,
                    Color.parseColor(d.end),
                    Shader.TileMode.CLAMP,
                )
            cv.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        } else if (d.mode != 3) cv.drawColor(start)
        summaryBox?.let { box ->
            paint.color = Color.parseColor(SUMMARY_COLOR)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = u * .007f
            cv.drawRoundRect(box, u * .118f, u * .072f, paint)
        }
        if (d.frame) {
            paint.color = ink
            paint.alpha = 140
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = u * .0016f
            val edge = u * .038f
            cv.drawRoundRect(edge, edge, w - edge, h - edge, u * .017f, u * .017f, paint)
            for (x in listOf(edge, w - edge)) for (y in listOf(edge, h - edge)) {
                cv.save()
                cv.translate(x, y)
                cv.rotate(45f)
                val r = u * .012f
                cv.drawRect(-r, -r, r, r, paint)
                cv.restore()
            }
            cv.save()
            cv.translate(w / 2, edge)
            cv.rotate(45f)
            paint.style = Paint.Style.FILL
            val r = u * .009f
            cv.drawRect(-r, -r, r, r, paint)
            cv.restore()
            if (d.fortune && d.ornament != Ornament.None) {
                cv.save()
                cv.translate(w / 2, u * .065f)
                cv.scale(u * .00045f, u * .00045f)
                paint.color = ink
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                cv.drawPath(d.ornament.outline, paint)
                cv.restore()
            }
        }
    }

    internal fun positions(index: Int, draw: (StaticLayout, Float, Float) -> Unit) {
        val blocks = pages[index.coerceIn(0, pages.lastIndex)]
        val main = if (summaryBox == null) blocks else blocks.take(2)
        val height = main.sumOf { it.height } + gap * (main.size - 1)
        val availableHeight = summaryBox?.let { it.top - inset - u * .04f } ?: room
        var y = inset + (availableHeight - height).coerceAtLeast(0f) * (.5f + d.dy)
        for (layout in main) {
            val available =
                (w -
                        layout.let { l -> (0 until l.lineCount).maxOf { l.getLineWidth(it) } } -
                        u * .13f)
                    .coerceAtLeast(0f)
            val x = inset + if (d.align == 0) available * d.dx else 0f
            draw(layout, x, y)
            y += layout.height + gap
        }
        summaryBox?.let { box ->
            val header = blocks[2]
            val summary = blocks[3]
            val spacing = u * .008f
            val top = box.centerY() - (header.height + summary.height + spacing) / 2
            val left = (w - summary.width) / 2
            draw(header, left, top)
            draw(summary, left, top + header.height + spacing)
        }
        footer?.let { draw(it, inset, h - inset - it.height) }
    }

    fun svg(page: Int, out: java.io.OutputStream) = Svg.write(c, d, this, page, image, out)
}
