package com.mehrshadmatinfar.persianpoem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.*

internal data class DailySky(
    val daytime: Boolean,
    val progress: Float,
    val daylight: Float,
    val twilight: Float,
    val phase: Float,
    val evening: Boolean,
) {
    private val azimuth
        get() = cos(PI * progress)

    val x
        get() = .5f + .5f * sin(azimuth * PI / 2).toFloat()

    val elevation
        get() = 1f - abs(azimuth).pow(9).toFloat()
}

private val newMoon = Instant.parse("2000-01-06T18:14:00Z")

internal fun moonPhase(instant: Instant): Float {
    val days = (instant.epochSecond - newMoon.epochSecond) / 86400.0
    return (days / 29.530588853).mod(1.0).toFloat()
}

internal fun skyAt(time: ZonedDateTime): DailySky {
    // Estimate day length at 35° N without collecting location. The illustrated arcs
    // are anchored to local noon and midnight, independently of moon phase.
    val hour = time.hour + time.minute / 60.0 + time.second / 3600.0
    val declination = Math.toRadians(23.44) * sin(2 * PI * (time.dayOfYear - 80) / 365.2422)
    val halfDay = 12 * acos(-tan(Math.toRadians(35.0)) * tan(declination)) / PI
    val sunrise = 12 - halfDay
    val sunset = 12 + halfDay
    val day = hour in sunrise..sunset
    val progress =
        when {
            day -> (hour - sunrise) / (2 * halfDay)
            hour < sunrise -> .5 + hour / (2 * sunrise)
            else -> (hour - sunset) / (2 * sunrise)
        }
    val aboveHorizon = min(hour - sunrise, sunset - hour)
    return DailySky(
        day,
        progress.toFloat(),
        (.5 + aboveHorizon * .65).coerceIn(0.0, 1.0).toFloat(),
        (1 - abs(aboveHorizon) / 1.15).coerceIn(0.0, 1.0).toFloat(),
        moonPhase(time.toInstant()),
        hour >= 12,
    )
}

internal fun DrawScope.drawDailySky(sky: DailySky, color: Color) {
    val midnight = lerp(color, Color(0xff08112d), .82f)
    val zenith = lerp(midnight, lerp(color, Color.Black, .45f), sky.daylight)
    val horizon = lerp(lerp(color, Color(0xff20204c), .56f), color, sky.daylight)
    val glow = if (sky.evening) Color(0xffea4930) else Color(0xffef895d)
    drawRect(
        Brush.verticalGradient(
            0f to zenith,
            .48f to lerp(lerp(zenith, horizon, .6f), Color(0xff8c324d), sky.twilight * .72f),
            .83f to lerp(horizon, glow, sky.twilight),
            1f to horizon,
        )
    )
    if (sky.daylight < 1f) {
        repeat(42) { i ->
            drawCircle(
                gold.copy(alpha = (1 - sky.daylight) * if (i % 3 == 0) .6f else .32f),
                if (i % 3 == 0) 1.dp.toPx() else .6.dp.toPx(),
                Offset(
                    size.width * ((i * 31 + 3) % 100) / 100,
                    size.height * ((i * 13 + 7) % 81) / 100,
                ),
            )
        }
    }

    // Keep the high part of the arc in the band above the verse.
    val radius = minOf(size.width * .044f, 14.dp.toPx())
    val edge = radius + 3.dp.toPx()
    val center =
        Offset(
            edge + (size.width - 2 * edge) * sky.x,
            23.dp.toPx() * sky.elevation + size.height * .8f * (1 - sky.elevation),
        )
    if (sky.twilight > .5f) {
        val opposite =
            Offset(size.width - center.x, size.height * (.80f + .5f * (1f - sky.twilight)))
        drawOrb(!sky.daytime, opposite, radius, sky.phase, zenith)
    }
    drawOrb(sky.daytime, center, radius, sky.phase, zenith)
}

private fun DrawScope.drawOrb(
    daytime: Boolean,
    center: Offset,
    radius: Float,
    phase: Float,
    zenith: Color,
) {
    val light = if (daytime) Color(0xffffe39b) else Color(0xfffdf2d8)
    val strength = if (daytime) .5f else .08f + .2f * sin(PI * phase).toFloat()
    drawCircle(
        Brush.radialGradient(listOf(light.copy(strength), light.copy(0f)), center, radius * 2.8f),
        radius * 2.8f,
        center,
    )
    if (daytime) {
        drawCircle(
            Brush.verticalGradient(
                listOf(Color(0xfffff5ca), Color(0xffffbe59)),
                center.y - radius,
                center.y + radius,
            ),
            radius,
            center,
        )
    } else {
        drawCircle(zenith, radius, center)
        // The terminator is the projection of a semicircle on the lunar sphere.
        val side = if (phase <= .5f) 1 else -1
        val terminator = cos(2 * PI * phase).toFloat()
        val path = Path()
        path.moveTo(center.x, center.y - radius)
        for (i in 0..48) {
            val angle = PI * i / 48
            path.lineTo(
                center.x + side * radius * sin(angle).toFloat(),
                center.y - radius * cos(angle).toFloat(),
            )
        }
        for (i in 48 downTo 0) {
            val angle = PI * i / 48
            path.lineTo(
                center.x + side * radius * sin(angle).toFloat() * terminator,
                center.y - radius * cos(angle).toFloat(),
            )
        }
        path.close()
        drawPath(path, light)
    }
}
