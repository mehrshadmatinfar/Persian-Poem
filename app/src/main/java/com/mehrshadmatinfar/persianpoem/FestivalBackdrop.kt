package com.mehrshadmatinfar.persianpoem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp

internal val Festival.hasScene
    get() = this == Festival.Nowruz || this == Festival.Fire

@Composable
internal fun BoxScope.FestivalBackdrop(festival: Festival) {
    val spring = festival == Festival.Nowruz
    val sky =
        if (spring) listOf(Color(0xff103f34), Color(0xff176044), Color(0xff317957))
        else listOf(Color(0xff321625), Color(0xff63211f), Color(0xffaa3815))
    Canvas(Modifier.matchParentSize()) {
        drawRect(Brush.verticalGradient(sky))
        val w = size.width
        val h = size.height
        repeat(47) { i ->
            val point = Offset(w * ((i * 43) % 99) / 100, h * ((i * 17) % 92) / 100)
            drawCircle(gold.copy(.38f), (if (i % 5 == 0) 1.15.dp else .58.dp).toPx(), point)
        }
        if (spring) {
            for (edge in listOf(0f, w)) {
                repeat(6) { i ->
                    val flower =
                        Offset(
                            edge + (if (edge == 0f) 1 else -1) * (8 + i * 13 % 25).dp.toPx(),
                            (8 + i * 8).dp.toPx(),
                        )
                    val r = (2 + i % 3).dp.toPx()
                    repeat(5) { petal ->
                        rotate(petal * 72f, flower) {
                            drawCircle(
                                Color(0xffffd6cd).copy(.82f),
                                r,
                                flower - Offset(0f, r * 1.3f),
                            )
                        }
                    }
                    drawCircle(gold, r * .8f, flower)
                }
            }
        }
        val scale = minOf(w / 350f, 1.12.dp.toPx())
        val baseline = h - 10.dp.toPx()
        withTransform({
            translate(w / 2, baseline)
            scale(scale, scale, Offset.Zero)
        }) {
            drawOval(Color(0x410b1617), Offset(-162f, -9f), Size(324f, 16f))
            if (spring) haftSin()
            else {
                for (i in -2..2) {
                    val factor =
                        when (kotlin.math.abs(i)) {
                            0 -> 1f
                            1 -> .72f
                            else -> .48f
                        }
                    withTransform({
                        translate(61f * i, 0f)
                        scale(factor, factor, Offset.Zero)
                    }) {
                        bonfire()
                    }
                }
            }
        }
    }
}

private fun DrawScope.bonfire() {
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0x99ff8420), Color.Transparent),
            Offset(0f, -24f),
            55f,
        ),
        55f,
        Offset(0f, -24f),
    )
    for (angle in listOf(-14f, 14f)) {
        rotate(angle, Offset(0f, -6f)) {
            drawLine(Color(0xff431d22), Offset(-24f, -6f), Offset(24f, -6f), 7f, StrokeCap.Round)
            drawLine(Color(0xffd37138), Offset(-22f, -8f), Offset(22f, -8f), 1.5f)
        }
    }
    val shape =
        Path().apply {
            moveTo(0f, -7f)
            cubicTo(-24f, -7f, -30f, -23f, -18f, -44f)
            quadraticTo(-19f, -34f, -12f, -32f)
            cubicTo(-15f, -46f, 5f, -51f, 0f, -68f)
            cubicTo(19f, -54f, 7f, -40f, 16f, -36f)
            quadraticTo(21f, -40f, 19f, -48f)
            cubicTo(32f, -29f, 24f, -7f, 0f, -7f)
        }
    for ((ratio, color) in listOf(1f to 0xffff6421, .72f to 0xffffb025, .44f to 0xffffedab)) {
        scale(ratio, ratio, Offset(0f, -7f)) { drawPath(shape, Color(color)) }
    }
    repeat(8) { i ->
        val start = Offset(-32f + i * 17 % 65, -38f - i * 13 % 34)
        drawLine(gold, start, start + Offset(1.6f, -3f), 1.8f, StrokeCap.Round)
    }
}

private fun DrawScope.haftSin() {
    val cream = Color(0xffffefcc)
    val red = Color(0xffe54443)
    val jade = Color(0xff0a4438)
    for (x in listOf(-152f, 152f)) {
        drawRoundRect(cream, Offset(x - 4, -39f), Size(8f, 35f), CornerRadius(2f))
        drawOval(gold, Offset(x - 4, -54f), Size(8f, 13f))
        drawCircle(Color.White, 2.5f, Offset(x, -45f))
    }
    // Senjed, garlic, apples, wheat sprouts, vinegar, samanu and sumac.
    for (i in -3..3) translate(
        when (i) {
            0 -> 0f
            else -> 38f * i + if (i < 0) -12f else 12f
        },
        0f,
    ) {
        val width = if (i == 0) 31f else 16f
        when (i) {
            -3 ->
                repeat(11) { j ->
                    drawCircle(
                        if (j % 2 == 0) Color(0xffb15635) else Color(0xffe5965b),
                        4f,
                        Offset(-11f + (j * 7 % 23), -14f - (j * 3 % 9)),
                    )
                }
            -2 -> {
                drawLine(cream, Offset(-3f, -32f), Offset(0f, -19f), 4f)
                for (j in -1..1) drawOval(
                    if (j == 0) Color.White else cream,
                    Offset(j * 6f - 6, -26f),
                    Size(12f, 16f),
                )
            }
            -1 -> {
                drawLine(jade, Offset(0f, -28f), Offset(1f, -39f), 2f)
                drawOval(Color(0xffb5df66), Offset(1f, -39f), Size(12f, 6f))
                for (j in listOf(-5f, 5f)) drawCircle(red, 10f, Offset(j, -22f))
                drawCircle(cream, 2f, Offset(-8f, -27f))
            }
            0 -> {
                val greens = listOf(Color(0xff63c04c), Color(0xffa3de5b), Color(0xffd4ee84))
                repeat(45) { j ->
                    val x = j - 22f
                    val y = -63f + (j * 7 % 15) + kotlin.math.abs(x) * .32f
                    val blade =
                        Path().apply {
                            moveTo(x, -12f)
                            quadraticTo(x * .74f, -33f, x * 1.45f + j % 5 - 2, y)
                        }
                    drawPath(blade, greens[j % 3], style = Stroke(2.4f, cap = StrokeCap.Round))
                }
                drawRoundRect(red, Offset(-22f, -32f), Size(44f, 7f), CornerRadius(3f))
                for (x in listOf(-9f, 9f)) drawCircle(red, 7f, Offset(x, -29f))
                drawCircle(gold, 4f, Offset(0f, -29f))
            }
            1 -> {
                drawRoundRect(cream, Offset(-5f, -45f), Size(10f, 22f), CornerRadius(2f))
                drawCircle(cream, 12f, Offset(0f, -21f))
                drawCircle(Color(0xffaf3e42), 9f, Offset(0f, -20f))
                drawRect(gold, Offset(-6f, -45f), Size(12f, 5f))
            }
            2 -> drawOval(Color(0xffbb6832), Offset(-15f, -20f), Size(30f, 13f))
            3 ->
                drawPath(
                    Path().apply {
                        moveTo(-15f, -12f)
                        lineTo(0f, -27f)
                        lineTo(15f, -12f)
                        close()
                    },
                    Color(0xff9f2929),
                )
        }
        drawRoundRect(cream, Offset(-width, -14f), Size(width * 2, 14f), CornerRadius(9f))
        drawLine(Color(0xffdcad55), Offset(-width, -12f), Offset(width, -12f), 3f, StrokeCap.Round)
        for (j in -1..1) drawCircle(jade, 1.5f, Offset(j * 6f, -6f))
    }
}
