package com.mehrshadmatinfar.persianpoem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.TextUtils
import android.util.Base64
import androidx.core.graphics.createBitmap
import java.io.*
import kotlin.math.*

// Write one lossless RGB page at a time. Persian shaping and embedded photography
// match the preview even on PDF readers without the selected typeface.
fun writePdf(card: VerseCard, d: Design, pages: IntRange, out: OutputStream) {
    require(!pages.isEmpty() && pages.first >= 0 && pages.last < card.count)
    val offsets = mutableListOf<Int>()
    var offset = 0
    fun write(s: String) {
        val bytes = s.toByteArray(Charsets.US_ASCII)
        out.write(bytes)
        offset += bytes.size
    }
    fun begin() {
        offsets.add(offset)
        write("${offsets.size} 0 obj\n")
    }
    val w = d.width
    val h = d.height
    write("%PDF-1.4\n")
    begin()
    write("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
    begin()
    val kids = (0 until pages.count()).joinToString(" ") { "${3+it*3} 0 R" }
    write("<< /Type /Pages /Count ${pages.count()} /Kids [$kids] >>\nendobj\n")
    for ((i, index) in pages.withIndex()) {
        val id = 3 + i * 3
        begin()
        write(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources << /XObject << /Card ${id+2} 0 R >> >> /Contents ${id+1} 0 R >>\nendobj\n"
        )
        val cmd = "q $w 0 0 $h 0 0 cm /Card Do Q\n"
        begin()
        write("<< /Length ${cmd.length} >>\nstream\n${cmd}endstream\nendobj\n")
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream()
        try {
            image.eraseColor(android.graphics.Color.WHITE)
            card.paintPage(android.graphics.Canvas(image), index)
            val pixels = IntArray(w)
            val rgb = ByteArray(w * 3)
            java.util.zip.DeflaterOutputStream(bytes).use { zip ->
                for (y in 0 until h) {
                    image.getPixels(pixels, 0, w, 0, y, w, 1)
                    var pos = 0
                    for (pixel in pixels) {
                        rgb[pos++] = (pixel ushr 16).toByte()
                        rgb[pos++] = (pixel ushr 8).toByte()
                        rgb[pos++] = pixel.toByte()
                    }
                    zip.write(rgb)
                }
            }
        } finally {
            image.recycle()
        }
        begin()
        write(
            "<< /Type /XObject /Subtype /Image /Width $w /Height $h /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length ${bytes.size()} >>\nstream\n"
        )
        bytes.writeTo(out)
        offset += bytes.size()
        write("\nendstream\nendobj\n")
    }
    val start = offset
    write("xref\n0 ${offsets.size+1}\n0000000000 65535 f \n")
    for (n in offsets) write(n.toString().padStart(10, '0') + " 00000 n \n")
    write("trailer\n<< /Size ${offsets.size+1} /Root 1 0 R >>\nstartxref\n$start\n%%EOF\n")
}

object Svg {
    private fun xml(t: String) =
        TextUtils.htmlEncode(t.filter { it >= ' ' || it == '\n' || it == '\t' })

    fun write(
        c: Context,
        d: Design,
        card: VerseCard,
        index: Int,
        image: Bitmap?,
        out: OutputStream,
    ) {
        val w = d.width
        val h = d.height
        val u = min(w, h)
        val fonts = listOf(R.font.naskh, R.font.vazir, R.font.nastaliq)
        val licenses = listOf("Naskh-OFL.txt", "Vazirmatn-OFL.txt", "Nastaliq-OFL.txt")
        val writer = out.bufferedWriter()
        fun emit(s: String) {
            writer.write(s)
            writer.newLine()
        }
        emit(
            """<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="$w" height="$h" viewBox="0 0 $w $h">"""
        )
        emit("<defs>")
        for (i in setOf(d.font, 1)) {
            val data =
                c.resources.openRawResource(fonts[i]).use {
                    Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)
                }
            val notice = c.assets.open(licenses[i]).bufferedReader().use { it.readText() }
            emit("<desc>" + xml(notice) + "</desc>")
            emit(
                """<style>@font-face {font-family:Poem$i;src:url(data:font/ttf;base64,$data) format('truetype')}</style>"""
            )
        }
        val a = d.angle * PI / 180
        val span = (w * abs(cos(a)) + h * abs(sin(a))) / 2
        val x = cos(a) * span
        val y = sin(a) * span
        emit(
            """<linearGradient id="wash" gradientUnits="userSpaceOnUse" x1="${w/2.0-x}" y1="${h/2.0-y}" x2="${w/2.0+x}" y2="${h/2.0+y}"><stop stop-color="${d.bg}"/><stop offset="1" stop-color="${d.end}"/></linearGradient>"""
        )
        if (d.shadow)
            emit(
                """<filter id="shade"><feDropShadow dx="0" dy="${u*.003}" stdDeviation="${u*.004}" flood-opacity="0.6"/></filter>"""
            )
        emit("</defs>")
        if (d.paper != null || (d.mode == 2 && image != null)) {
            val bytes = ByteArrayOutputStream()
            if (d.paper != null) {
                val layer = createBitmap(w, h)
                try {
                    card.drawBackground(Canvas(layer))
                    layer.compress(Bitmap.CompressFormat.PNG, 100, bytes)
                } finally {
                    layer.recycle()
                }
            } else requireNotNull(image).compress(Bitmap.CompressFormat.PNG, 100, bytes)
            emit(
                """<image width="$w" height="$h" preserveAspectRatio="xMidYMid slice" xlink:href="data:image/png;base64,${Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)}"/>"""
            )
        }
        val background = if (d.mode == 1) "url(#wash)" else d.bg
        if (d.mode != 3 && d.paper == null)
            emit(
                """<rect width="$w" height="$h" fill="$background" opacity="${if(d.mode==2)d.tint else 1}"/>"""
            )
        if (d.frame && d.paper == null) {
            val e = u * .038
            val r = u * .012
            emit(
                """<g opacity=".55" stroke="${d.ink}" stroke-width="${u*.0016}" fill="none"><rect x="$e" y="$e" width="${w-e*2}" height="${h-e*2}" rx="${u*.017}"/>"""
            )
            for (xx in listOf(e, w - e)) for (yy in listOf(e, h - e)) emit(
                """<rect width="${2*r}" height="${2*r}" transform="translate($xx $yy) rotate(45) translate(${-r} ${-r})"/>"""
            )
            emit(
                """<rect width="${r*1.5}" height="${r*1.5}" transform="translate(${w/2.0} $e) rotate(45) translate(${-r*.75} ${-r*.75})" fill="${d.ink}"/></g>"""
            )
            if (d.fortune && d.ornament != Ornament.None) {
                emit(
                    """<path transform="translate(${w/2.0} ${u*.065}) scale(${u*.00045})" d="${d.ornament.path}" fill="none" stroke="${d.ink}" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"/>"""
                )
            }
        }
        emit(
            """<g direction="rtl" text-anchor="middle" fill="${d.ink}" ${if(d.shadow)"filter='url(#shade)'" else ""}>"""
        )
        val body = c.resources.getFont(fonts[d.font])
        card.positions(index) { layout, dx, dy ->
            val i = if (layout.paint.typeface == body) d.font else 1
            val fill = "#%06X".format(layout.paint.color and 0xffffff)
            for (line in 0 until layout.lineCount) {
                val text =
                    layout.text
                        .subSequence(layout.getLineStart(line), layout.getLineEnd(line))
                        .toString()
                        .trimEnd()
                if (text.isBlank()) continue
                val left = dx + (layout.getLineLeft(line) + layout.getLineRight(line)) / 2
                val baseline = dy + layout.getLineBaseline(line)
                emit(
                    """<text fill="$fill" x="$left" y="$baseline" font-family="Poem$i, serif" font-size="${layout.paint.textSize}" font-weight="${if(layout.paint.isFakeBoldText)700 else 400}">${xml(text)}</text>"""
                )
            }
        }
        emit("</g></svg>")
        writer.flush()
    }
}
