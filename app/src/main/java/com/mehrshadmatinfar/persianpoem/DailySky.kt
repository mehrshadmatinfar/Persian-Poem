package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.*
import kotlin.random.Random
import kotlinx.coroutines.delay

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

internal val Settings.skyMotion
    get() = motion && gardenMotion

@Composable
internal fun rememberSky(): DailySky {
    val model = LocalReader.current
    val time = model.clock
    val current = remember(time) { skyAt(time) }
    if (!model.settings.skyMotion) return current
    return key(current.daytime) {
        val position by animateFloatAsState(current.progress, tween(900), label = "Sky position")
        current.copy(progress = position)
    }
}

@Composable
internal fun rememberBreeze(): State<Float>? =
    if (LocalReader.current.settings.skyMotion) {
        rememberInfiniteTransition(label = "Breeze")
            .animateFloat(
                initialValue = 0f,
                targetValue = 2f * PI.toFloat(),
                animationSpec = infiniteRepeatable(tween(5600, easing = LinearEasing)),
                label = "Cypresses",
            )
    } else null

internal val nightBlue = Color(0xff0a1023)

@Composable
internal fun BoxScope.SkyBackdrop(sky: DailySky, fortune: Boolean = false) {
    val settings = LocalReader.current.settings
    val color = tones[settings.accent]
    val midnight = if (fortune) nightBlue else lerp(color, Color(0xff08112d), .82f)
    val zenith = lerp(midnight, lerp(color, nightBlue, if (fortune) .78f else .45f), sky.daylight)
    val nightHorizon =
        if (fortune) lerp(Color(0xff233e62), color, .14f) else lerp(color, Color(0xff20204c), .56f)
    val horizon = lerp(nightHorizon, color, sky.daylight)
    val glow = if (sky.evening) Color(0xffea4930) else Color(0xffef895d)
    Canvas(Modifier.matchParentSize()) {
        drawRect(
            Brush.verticalGradient(
                0f to zenith,
                .48f to lerp(lerp(zenith, horizon, .50f), Color(0xff853347), sky.twilight * .72f),
                (if (fortune) .66f else .79f) to lerp(horizon, glow, sky.twilight),
                1f to if (fortune) nightBlue else horizon,
            )
        )
        if (!fortune) drawOrbit(sky)
    }
    if (sky.daylight < 1f) {
        val moving = settings.skyMotion
        val twinkle =
            if (moving)
                rememberInfiniteTransition(label = "Starlight")
                    .animateFloat(
                        0f,
                        2 * PI.toFloat(),
                        infiniteRepeatable(tween(8100, easing = LinearEasing)),
                        label = "Stars",
                    )
            else null
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            val t = twinkle?.value ?: 0f
            repeat(if (fortune) 94 else 42) { i ->
                val shimmer = sin(t * (1 + i % 3) + i * 7.3f)
                val star =
                    Offset(
                        size.width * ((i * 31 + 3) % 100) / 100,
                        size.height * ((i * 13 + 7) % 81) / 100,
                    )
                val intensity = if (i % 3 == 0) .55f else .28f
                val ink =
                    Color(0xffffe8be)
                        .copy(alpha = (1 - sky.daylight) * intensity * (1 + .56f * shimmer))
                if (i % 13 == 0) sparkle(star, (2f + shimmer).dp.toPx(), ink)
                else drawCircle(ink, if (i % 3 == 0) 1.dp.toPx() else .6.dp.toPx(), star)
            }
        }
        if (moving && !sky.daytime) ShootingStar()
    }
}

@Composable
private fun BoxScope.ShootingStar() {
    val progress = remember { Animatable(1f) }
    var start by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(22000, 54000))
            start = Offset(.50f + Random.nextFloat() * .46f, .04f + Random.nextFloat() * .19f)
            progress.snapTo(0f)
            progress.animateTo(1f, tween(850, easing = LinearEasing))
        }
    }
    Canvas(Modifier.matchParentSize().graphicsLayer()) {
        drawMeteor(progress.value, start)
    }
}

internal fun DrawScope.drawMeteor(progress: Float, start: Offset) {
    if (progress <= 0f || progress >= 1f) return
    val travel = Offset(-size.width * .42f, min(size.height * .25f, size.width * .2f))
    val head = Offset(size.width * start.x, size.height * start.y) + travel * progress
    val tail = head - travel * .35f
    val ink = Color(0xffffedd0).copy(alpha = sin(PI * progress).toFloat().coerceIn(0f, 1f))
    drawLine(Brush.linearGradient(listOf(ink.copy(0f), ink), tail, head), tail, head, 1.dp.toPx())
    drawCircle(ink, 1.4.dp.toPx(), head)
}

internal fun DrawScope.drawOrbit(sky: DailySky, fortune: Boolean = false) {
    val radius =
        if (fortune) minOf(size.width * .046f, 20.dp.toPx())
        else minOf(size.width * .044f, 14.dp.toPx())
    val edge = if (fortune) size.width * .175f else radius + 3.dp.toPx()
    val horizon = size.height * if (fortune) .67f else .8f
    val top = if (fortune) radius + 5.dp.toPx() else 23.dp.toPx()
    val center =
        Offset(
            edge + (size.width - 2 * edge) * sky.x,
            top * sky.elevation + horizon * (1 - sky.elevation),
        )
    if (sky.twilight > .5f) {
        val opposite =
            Offset(size.width - center.x, horizon + size.height * .5f * (1 - sky.twilight))
        drawOrb(!sky.daytime, opposite, radius, sky.phase)
    }
    drawOrb(sky.daytime, center, radius, sky.phase)
}

private fun DrawScope.drawOrb(
    daytime: Boolean,
    center: Offset,
    radius: Float,
    phase: Float,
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
        drawCircle(nightBlue.copy(.34f), radius, center)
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
