package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun ReaderModel.Fortune() {
    val haptic = LocalHapticFeedback.current
    val opening = remember { Animatable(0f) }
    var busy by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    fun draw() {
        if (busy) return
        busy = true
        val pool = ghazals.filter { it.ref !in fortunes.take(8) }.shuffled()
        val selected = pool[(abs(drag) * pool.size).toInt().mod(pool.size)]
        scope.launch {
            if (settings.motion) {
                opening.animateTo(1f, tween(1600, easing = LinearEasing))
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            if (page.tab == Tab.Fortune) {
                record(selected.ref, true)
                read(selected.ref, 0)
            }
        }
    }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp, 6.dp, 18.dp, 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))) {
            Garden()
            Column(
                Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 52.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(tr("نیت کنید", "Make a wish"), 27, gold, true, font = Naskh)
                Label(
                    tr(
                        "روی دیوان دست بکشید یا آن را لمس کنید",
                        "Swipe across the book or tap to open",
                    ),
                    14,
                    Color.White,
                    center = true,
                )
                Box(
                    Modifier.widthIn(max = 410.dp)
                        .fillMaxWidth()
                        .aspectRatio(1.28f)
                        .clickable(enabled = !busy) { draw() }
                        .pointerInput(busy) {
                            if (!busy)
                                detectHorizontalDragGestures(
                                    onDragStart = { drag = 0f },
                                    onDragEnd = { draw() },
                                    onDragCancel = { drag = 0f },
                                ) { _, x ->
                                    drag = (drag + x / size.width).coerceIn(-1f, 1f)
                                }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val t = opening.value
                    val turn = (t * 2.4f).coerceIn(0f, 1f)
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val bookWidth = maxWidth * .395f
                        val delta = bookWidth * (turn * .5f)
                        val leaf =
                            Modifier.align(Alignment.Center)
                                .offset(x = if (settings.en) delta else -delta)
                                .width(bookWidth)
                                .aspectRatio(.735f)
                        val cover = RoundedCornerShape(6.dp, 14.dp, 14.dp, 6.dp)
                        Canvas(leaf.shadow(9.dp, cover).clip(cover)) {
                            drawRect(Color(0xfff8edce))
                            for (i in 1..12) {
                                val f = if (i % 3 == 0) .72f else .86f
                                drawLine(
                                    pine.copy(.43f),
                                    Offset(size.width * .13f, size.height * (.08f + .063f * i)),
                                    Offset(size.width * f, size.height * (.08f + .063f * i)),
                                    1.25.dp.toPx(),
                                )
                            }
                        }
                        if (turn >= .97f)
                            Box(
                                leaf
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(0f, .5f)
                                        rotationY = -178f
                                        cameraDistance = 18 * density
                                    }
                                    .background(Color(0xffead5a8), cover)
                            )
                        if (turn > .7f)
                            repeat(4) { i ->
                                val f = ((t - .32f - i * .11f) * 3.6f).coerceIn(0f, 1f)
                                if (f > 0f)
                                    Canvas(
                                        leaf
                                            .graphicsLayer {
                                                transformOrigin = TransformOrigin(0f, .5f)
                                                rotationY = -179 * f
                                                cameraDistance = 18 * density
                                            }
                                            .clip(cover)
                                    ) {
                                        drawRect(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    Color(0xffceb88b),
                                                    Color(0xfffff4d3),
                                                    Color(0xfff3e4bb),
                                                )
                                            )
                                        )
                                        for (j in 1..11) drawLine(
                                            pine.copy(.5f),
                                            Offset(
                                                size.width * .18f,
                                                size.height * (.1f + .065f * j),
                                            ),
                                            Offset(
                                                size.width * .84f,
                                                size.height * (.1f + .065f * j),
                                            ),
                                            1.dp.toPx(),
                                        )
                                    }
                            }
                        if (turn < 1f)
                            Box(
                                leaf
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(0f, .5f)
                                        rotationY = -176 * turn - abs(drag) * 28 * (1 - turn)
                                        cameraDistance = 18 * density
                                    }
                                    .shadow(6.dp, cover)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xff4d1a29),
                                                Color(0xff89384b),
                                                Color(0xff612337),
                                            )
                                        ),
                                        cover,
                                    )
                                    .border(1.dp, gold, cover)
                                    .padding(7.dp)
                                    .border(1.dp, gold.copy(.65f), RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val r = size.width * .37f
                                    for (j in 0..15) {
                                        val a = PI * j / 8
                                        drawCircle(
                                            gold.copy(.65f),
                                            r * .115f,
                                            Offset(
                                                center.x + r * cos(a).toFloat(),
                                                center.y + r * sin(a).toFloat(),
                                            ),
                                            style = Stroke(1.3f),
                                        )
                                    }
                                    drawCircle(gold, r * .87f, style = Stroke(1.6f))
                                }
                                if (turn < .5f) Label("حافظ", 22, gold, true, font = Naskh)
                            }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Button({ draw() }, Modifier.fillMaxWidth().height(56.dp), enabled = !busy) {
            Icon(Icons.Outlined.AutoAwesome, null)
            Spacer(Modifier.width(10.dp))
            Label(
                if (busy) tr("در حال ورق زدن…", "Turning pages…")
                else tr("فال بگیر", "Open the Divan"),
                17,
                cs.onPrimary,
                true,
            )
        }
        Spacer(Modifier.height(12.dp))
        Label(
            num(ghazals.size) +
                tr(" غزل حافظ همراه با خلاصهٔ ادبی گنجور", " ghazals with summaries from Ganjoor"),
            13,
            cs.onSurfaceVariant,
            center = true,
        )
        if (fortunes.isNotEmpty()) {
            TextButton({
                savedTab = 4
                root(Tab.Saved)
            }) {
                Label(tr("فال‌های پیشین", "Past fortunes"), color = cs.primary)
            }
        }
    }
}
