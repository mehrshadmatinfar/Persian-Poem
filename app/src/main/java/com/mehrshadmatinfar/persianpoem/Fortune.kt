package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun ReaderModel.Fortune() {
    val haptic = LocalHapticFeedback.current
    var holding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var phase by remember { mutableFloatStateOf(0f) }
    var pick by remember { mutableStateOf<Poem?>(null) }
    val displayed = remember { arrayOfNulls<Poem>(1) }
    val current = pick
    SideEffect { displayed[0] = current }
    val pool = remember { ghazals.filter { it.ref !in fortunes.take(8) } }
    val scope = rememberCoroutineScope()
    fun startRoll() {
        if (busy || holding) return
        phase = 0f
        pick = pool.random()
        holding = true
    }
    fun finishRoll() {
        if (busy || !holding) return
        holding = false
        busy = true
        val selected = displayed[0] ?: pick ?: return
        pick = selected
        scope.launch {
            if (settings.motion) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                phase = 1f
                delay(400)
            }
            if (page.tab == Tab.Fortune) {
                record(selected.ref, true)
                read(selected.ref, 0)
            }
        }
    }
    LaunchedEffect(holding) {
        if (holding) {
            val start = withFrameMillis { it }
            var last = start
            while (holding) {
                val now = withFrameMillis { it }
                if (!holding) break
                val time = now - start
                if (settings.motion)
                    phase =
                        if (time < 250) time / 600f else .42f + ((time - 250) % 450) / 450f * .55f
                if (now - last >= 105) {
                    pick = pool.random()
                    last = now
                }
            }
        }
    }
    val holdGesture =
        Modifier.semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    startRoll()
                    finishRoll()
                    true
                }
            }
            .pointerInput(busy) {
                if (!busy)
                    detectTapGestures(
                        onPress = {
                            if (!holding && !busy) {
                                startRoll()
                                if (tryAwaitRelease()) finishRoll()
                                else {
                                    holding = false
                                    phase = 0f
                                    pick = null
                                }
                            }
                        }
                    )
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
                        "دیوان را نگه دارید و برای انتخاب فال رها کنید",
                        "Hold the book and release to choose a ghazal",
                    ),
                    14,
                    Color.White,
                    center = true,
                )
                Label(
                    "ای حافظ شیرازی\nتو محرم هر رازی\nتو را به خدا و به شاخ نبات ات قسم می دهم که هرچه صلاح و مصلحت می بینی برایم آشکار و آرزومی مرا برآورده سازی",
                    17,
                    Color.White,
                    center = true,
                    font = Naskh,
                    mod = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                )
                Box(
                    Modifier.widthIn(max = 410.dp)
                        .fillMaxWidth()
                        .aspectRatio(1.55f)
                        .then(holdGesture),
                    contentAlignment = Alignment.Center,
                ) {
                    val t = phase
                    val turn = (t * 2.4f).coerceIn(0f, 1f)
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val bookWidth = maxWidth * .365f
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
                                val f =
                                    if (holding) (((t - .42f) / .55f + i * .25f) + 1f) % 1f else 1f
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
                                        rotationY = -176 * turn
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
                    if (pick != null)
                        Box(
                            Modifier.align(Alignment.BottomCenter)
                                .clip(CircleShape)
                                .background(pine)
                                .padding(horizontal = 24.dp, vertical = 1.dp)
                        ) {
                            Label(
                                num(pick!!.url.substringAfterLast("sh").toIntOrNull() ?: 1),
                                20,
                                gold,
                                true,
                            )
                        }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth()
                .height(58.dp)
                .clip(CircleShape)
                .background(cs.primary)
                .then(holdGesture),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.onPrimary)
                Spacer(Modifier.width(10.dp))
                Label(
                    if (pick == null) tr("فال بگیر", "Open the Divan")
                    else
                        tr("غزل شمارهٔ ", "Ghazal ") +
                            num(pick!!.url.substringAfterLast("sh").toIntOrNull() ?: 1),
                    17,
                    cs.onPrimary,
                    true,
                )
            }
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
