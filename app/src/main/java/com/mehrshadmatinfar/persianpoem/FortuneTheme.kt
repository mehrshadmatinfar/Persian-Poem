package com.mehrshadmatinfar.persianpoem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.time.LocalDate

internal enum class Festival {
    None,
    Azar,
    Nowruz,
    Fire,
}

internal fun festivalOn(date: LocalDate): Festival {
    // A UTC midnight preserves the local civil date across changes in time zone.
    val calendar =
        Calendar.getInstance(TimeZone.getTimeZone("UTC"), ULocale("fa_IR@calendar=persian"))
    calendar.timeInMillis = date.toEpochDay() * 86_400_000L
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    return when (calendar.get(Calendar.MONTH)) {
        0 -> if (day in 1..13) Festival.Nowruz else Festival.None
        8 -> if (day in 24..30) Festival.Azar else Festival.None
        11 -> {
            val end =
                date.plusDays((calendar.getActualMaximum(Calendar.DAY_OF_MONTH) - day).toLong())
            val lastWednesday =
                end.with(
                    java.time.temporal.TemporalAdjusters.previousOrSame(
                        java.time.DayOfWeek.WEDNESDAY
                    )
                )
            if (date == lastWednesday || date == lastWednesday.minusDays(1)) Festival.Fire
            else Festival.None
        }
        else -> Festival.None
    }
}

@Composable
internal fun ObserveCivilDate(model: ReaderModel) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    model.refreshDay()
                }
            }
        val filter =
            IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
}

internal val gardenCover = listOf(Color(0xff4d1a29), Color(0xff89384b), Color(0xff612337))
internal val azarCover = listOf(Color(0xff780f29), Color(0xffcc3548), Color(0xff8a102d))

@Composable
internal fun BoxScope.PomegranateBackdrop() {
    val sky = listOf(Color(0xff380e23), Color(0xff871d38))
    Canvas(Modifier.matchParentSize()) {
        drawRect(Brush.verticalGradient(sky))
        val w = size.width
        val h = size.height
        repeat(43) { i ->
            drawCircle(
                gold.copy(.32f),
                (if (i % 5 == 0) 1.dp else .6.dp).toPx(),
                Offset(w * ((i * 37) % 100) / 100, h * ((i * 13) % 93) / 100),
            )
        }
        val factor = minOf(w * .0024f, h * .00165f)
        val motifY = h - 58 * factor - 12.dp.toPx()
        for (x in listOf(.155f, .845f)) {
            withTransform({
                translate(w * x, motifY)
                scale(factor, factor, Offset.Zero)
            }) {
                pomegranate()
            }
        }
        drawLine(
            gold.copy(.65f),
            Offset(.12f * w, h - 10.dp.toPx()),
            Offset(.88f * w, h - 10.dp.toPx()),
            1.dp.toPx(),
        )
    }
}

private fun DrawScope.pomegranate() {
    val ruby = Color(0xffcc2645)
    val crown =
        Path().apply {
            moveTo(-8f, -23f)
            lineTo(-14f, -42f)
            lineTo(-4f, -36f)
            lineTo(0f, -47f)
            lineTo(5f, -36f)
            lineTo(14f, -42f)
            lineTo(8f, -23f)
            close()
        }
    drawPath(crown, ruby)
    drawPath(crown, gold, style = Stroke(1.6f))
    drawCircle(ruby, 34f, Offset(0f, 5f))
    drawCircle(gold, 34f, Offset(0f, 5f), style = Stroke(2f))
    drawCircle(Color(0xff750e2e), 27f, Offset(0f, 5f))
    for (row in -2..2) {
        val n = 4 - kotlin.math.abs(row)
        for (i in 0..n) {
            val seed = Offset((i - n / 2f) * 10f, 5f + row * 9f)
            drawCircle(Color(0xffff6b72), 4f, seed)
            drawCircle(gold, 1.4f, seed - Offset(1f, 1f))
        }
    }
}
