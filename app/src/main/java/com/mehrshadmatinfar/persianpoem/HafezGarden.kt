package com.mehrshadmatinfar.persianpoem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable
internal fun BoxScope.HafezGarden(sky: DailySky, width: Dp, sceneHeight: Dp) {
    val wind = rememberBreeze()
    val dusk = lerp(Color(0xff11243d), Color(0xff103637), sky.daylight)
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val h = sceneHeight.toPx()
        inset(0f, 0f, 0f, size.height - h) { drawOrbit(sky, fortune = true) }
        repeat(3) { row ->
            val ridge =
                Path().apply {
                    moveTo(0f, size.height)
                    for (i in 0..96) {
                        val x = i / 96f
                        lineTo(
                            w * x,
                            h *
                                (.63f +
                                    row * .092f +
                                    .055f * sin(x * 11f - row * 3) +
                                    .033f * cos(x * 21f + row)),
                        )
                    }
                    lineTo(w, size.height)
                    close()
                }
            drawPath(ridge, lerp(dusk, nightBlue, .25f * row).copy(.62f + row * .18f))
        }
        gardenFloor(h, dusk)
        val ground = Offset(w * .5f, h * .86f)
        scale(1f, .14f, ground) {
            val spread = width.toPx() * .67f
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.Black.copy(.55f), Color.Transparent),
                    ground,
                    spread,
                ),
                spread,
                ground,
            )
        }
        val r = width.toPx() * .69f
        val light = Offset(w * .5f, h * .5f)
        drawCircle(Brush.radialGradient(listOf(gold.copy(.42f), gold.copy(0f)), light, r), r, light)
    }
    Box(Modifier.fillMaxWidth().height(sceneHeight)) {
        Image(
            painterResource(R.drawable.hafezieh),
            null,
            Modifier.align(Alignment.Center)
                .width(width)
                .height(width * 1.08f)
                .offset(y = width * .045f),
            contentScale = ContentScale.FillBounds,
            alpha = .87f,
        )
        Canvas(Modifier.matchParentSize()) {
            for (i in 0..2) {
                drawCircle(
                    gold.copy(listOf(.64f, .35f, .13f)[i]),
                    width.toPx() * (.37f + i * .091f),
                    style = Stroke(1.35.dp.toPx()),
                )
            }
        }
    }
    Spacer(
        Modifier.matchParentSize().graphicsLayer().drawWithCache {
            val crown =
                Path().apply {
                    moveTo(0f, 0f)
                    cubicTo(-.33f, .06f, -.5f, .14f, -.48f, .23f)
                    lineTo(-.62f, .195f)
                    cubicTo(-.8f, .27f, -.72f, .42f, -.73f, .45f)
                    lineTo(-.86f, .4f)
                    cubicTo(-1.22f, .62f, -1.05f, .97f, 0f, 1f)
                    cubicTo(1.04f, .99f, 1.14f, .63f, .83f, .48f)
                    lineTo(.78f, .52f)
                    cubicTo(.72f, .41f, .84f, .3f, .59f, .24f)
                    lineTo(.54f, .28f)
                    cubicTo(.42f, .11f, .27f, .04f, 0f, 0f)
                }
            val foliage =
                Path().apply {
                    moveTo(0f, 0f)
                    cubicTo(-.21f, .31f, -.18f, .33f, .14f, .45f)
                    lineTo(.17f, .36f)
                    cubicTo(.68f, .53f, .11f, .69f, .18f, .86f)
                    lineTo(-.55f, .52f)
                    cubicTo(-.52f, .78f, -.22f, .85f, .09f, .99f)
                    cubicTo(.98f, .95f, 1.1f, .72f, .7f, .54f)
                    lineTo(.59f, .58f)
                    cubicTo(.61f, .28f, .42f, .16f, 0f, 0f)
                }
            val rim =
                Path().apply {
                    moveTo(0f, 0f)
                    quadraticTo(.43f, .12f, .43f, .27f)
                    lineTo(.27f, .23f)
                    lineTo(.22f, .33f)
                    close()
                }
            onDrawBehind {
                val w = size.width
                val h = sceneHeight.toPx()
                for (side in listOf(-1, 1)) for (i in 2 downTo 0) {
                    val x = w * (.5f + side * (.433f - i * .074f))
                    val y = cypressBase(h, size.height, i)
                    val base = Offset(x, y)
                    val length = y - h * (.14f + .23f * i)
                    val radius = minOf(w * .044f, h * .077f) * (1f - .28f * i)
                    val sway =
                        wind?.let {
                            1.15f * sin(it.value + i * .8f + side) + .32f * sin(2 * it.value + side)
                        } ?: 0f
                    rotate(sway, base) {
                        drawLine(
                            Color(0xff201f29),
                            base,
                            Offset(x, y - length * .29f),
                            radius * .23f,
                        )
                        withTransform({
                            translate(x, y - length)
                            scale(-side * radius, length * .9f, Offset.Zero)
                        }) {
                            drawPath(crown, Color(0xff091627))
                            drawPath(foliage, lerp(dusk, Color(0xff40765b), .14f))
                            drawPath(rim, gold.copy(.16f))
                        }
                    }
                }
            }
        }
    )
    Canvas(Modifier.matchParentSize()) { gardenLeaves(dusk) }
}

private fun DrawScope.gardenFloor(stage: Float, dusk: Color) {
    val bottom = size.height
    val w = size.width
    drawRect(
        Brush.verticalGradient(
            listOf(dusk.copy(0f), lerp(dusk, nightBlue, .35f), nightBlue),
            stage * .75f,
            bottom,
        )
    )
    val glow = Offset(w * .5f, stage * .89f)
    val radius = minOf(w * .48f, stage * .6f)
    scale(1f, .52f, glow) {
        drawCircle(
            Brush.radialGradient(listOf(gold.copy(.13f), gold.copy(0f)), glow, radius),
            radius,
            glow,
        )
    }
    for (side in listOf(-1, 1)) {
        for (i in 0..2) {
            val foot =
                Offset(
                    w * (.5f + side * (.433f - i * .074f)),
                    cypressBase(stage, bottom, i),
                )
            val spread = minOf(w * .12f, (56 - i * 10).dp.toPx())
            scale(1f, .22f, foot) {
                val shade =
                    Brush.radialGradient(
                        listOf(Color.Black.copy(.42f), Color.Transparent),
                        foot,
                        spread,
                    )
                drawCircle(shade, spread, foot)
            }
        }
    }
}

private fun cypressBase(stage: Float, bottom: Float, index: Int) =
    stage * (.90f - .015f * index) + (bottom - stage) * (.55f - index * .23f)

private fun DrawScope.gardenLeaves(dusk: Color) {
    val leaf =
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(-.21f, -.41f, -.04f, -.7f, .17f, -1f)
            cubicTo(.26f, -.65f, .2f, -.31f, 0f, 0f)
        }
    val shade = lerp(dusk, Color(0xff396759), .22f)
    val reach = minOf(size.width * .19f, 96.dp.toPx())
    for (side in listOf(-1, 1)) {
        val corner = Offset(if (side < 0) 0f else size.width, size.height)
        for (i in 0..14) {
            val distance = i * .079f
            val base = corner - Offset(side * reach * distance, -reach * .05f)
            val length = reach * (1.1f - .68f * distance) * (.48f + .43f * cos(i * 5.2f + side))
            for (j in 0..2) {
                val angle = -side * (j * 33f - 18f + i * 1.4f)
                val height = length * (1f - j * .19f)
                withTransform({
                    translate(base.x, base.y)
                    rotate(angle, Offset.Zero)
                    scale(-side * height * .64f, height, Offset.Zero)
                }) {
                    drawPath(leaf, lerp(shade, nightBlue, .13f + j * .24f))
                }
            }
        }
    }
}

@Composable
internal fun DivanCover() {
    val context = LocalContext.current
    val lettering =
        remember(context) {
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                typeface = context.resources.getFont(R.font.nastaliq)
                color = gold.toArgb()
                textSize = 120f
            }
        }
    Image(
        painterResource(R.drawable.divan_cover),
        null,
        Modifier.fillMaxSize(),
        contentScale = ContentScale.FillBounds,
    )
    Canvas(Modifier.fillMaxSize()) {
        val bounds = android.graphics.Rect()
        lettering.getTextBounds("حافظ", 0, 4, bounds)
        val factor = size.width * .42f / bounds.width().coerceAtLeast(1)
        withTransform({
            translate(size.width * .523f, center.y)
            scale(factor, factor, Offset.Zero)
        }) {
            drawContext.canvas.nativeCanvas.drawText(
                "حافظ",
                -bounds.exactCenterX(),
                -bounds.exactCenterY(),
                lettering,
            )
        }
    }
}
