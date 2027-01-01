package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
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
    val divanLabel = tr("دیوان حافظ", "Divan of Hafez")
    val holdGesture =
        Modifier.semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = divanLabel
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
    val sky = rememberSky()
    var info by remember { mutableStateOf(false) }
    if (info) CommentaryDialog { info = false }
    BoxWithConstraints(Modifier.fillMaxSize().background(nightBlue)) {
        val compact = maxHeight < 680.dp
        val sceneHeight =
            minOf(maxWidth * .88f, maxHeight * if (compact) .435f else .485f)
                .coerceIn(215.dp, 510.dp)
        val pavilion = minOf(maxWidth * .58f, sceneHeight * .74f)
        val height = maxHeight
        Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height)) {
            SkyBackdrop(sky, fortune = true)
            Column(
                Modifier.fillMaxWidth().heightIn(min = height),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = if (compact) 2.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (stack.size > 1)
                        Action(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            tr("بازگشت", "Back"),
                            Color.White,
                        ) {
                            back()
                        }
                    else Spacer(Modifier.width(8.dp))
                    Label(tr("فال حافظ", "Hafez"), 23, Color.White, true, Modifier.weight(1f))
                    Action(
                        Icons.Outlined.Info,
                        tr("دربارهٔ فال و تفسیر", "About Hafez readings"),
                        Color(0xffd5e0f0),
                    ) {
                        info = true
                    }
                }
                Column(
                    Modifier.widthIn(max = 490.dp).padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Label(tr("نیت کنید", "Make a wish"), if (compact) 23 else 27, gold, true)
                    Label(
                        tr(
                            "دیوان را نگه دارید و برای انتخاب فال رها کنید",
                            "Hold the book and release to choose a ghazal",
                        ),
                        if (compact) 13 else 14,
                        Color.White,
                        center = true,
                    )
                    Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
                    Label(
                        "ای حافظ شیرازی\nتو محرم هر رازی\nتو را به خدا و به شاخ نباتت قسم می‌دهم که هرچه\nصلاح و مصلحت می‌بینی برایم آشکار و آرزوی مرا\nبرآورده سازی",
                        if (compact) 15 else 16,
                        Color(0xfffff1d8),
                        center = true,
                    )
                }
                Box(Modifier.fillMaxWidth()) {
                    HafezGarden(sky, pavilion, sceneHeight)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.fillMaxWidth().height(sceneHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Divan(pavilion * .505f, phase, holding, holdGesture)
                            if (festival.hasScene) FestivalBackdrop(festival)
                            else if (festival == Festival.Azar) PomegranateBackdrop()
                            pick?.let { poem ->
                                Box(
                                    Modifier.align(Alignment.BottomCenter)
                                        .clip(CircleShape)
                                        .background(nightBlue.copy(.94f))
                                        .padding(horizontal = 24.dp, vertical = 3.dp)
                                ) {
                                    Label(
                                        tr("غزل شمارهٔ ", "Ghazal ") +
                                            num(
                                                poem.url.substringAfterLast("sh").toIntOrNull() ?: 1
                                            ),
                                        18,
                                        gold,
                                        true,
                                    )
                                }
                            }
                        }
                        FortuneHistory(compact)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderModel.FortuneHistory(compact: Boolean) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = if (compact) 7.dp else 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(
            num(ghazals.size) +
                if (settings.traditional)
                    tr(
                        " غزل حافظ با تعبیر سنتی یا تفسیر گنجور",
                        " ghazals with traditional or Ganjoor commentary",
                    )
                else tr(" غزل حافظ همراه با تفسیر ادبی گنجور", " ghazals with Ganjoor commentary"),
            if (compact) 13 else 14,
            Color(0xffe0e7f2),
            center = true,
        )
        Spacer(Modifier.height(if (compact) 2.dp else 9.dp))
        FilledTonalButton(
            onClick = {
                savedTab = 4
                root(Tab.Saved)
            },
            colors =
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color(0xff243952),
                    contentColor = Color(0xffe0edff),
                ),
        ) {
            Icon(Icons.Outlined.History, null, Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Label(tr("فال‌های پیشین", "Past fortunes"), 15, LocalContentColor.current, true)
        }
    }
}

@Composable
private fun ReaderModel.Divan(
    bookWidth: Dp,
    phase: Float,
    holding: Boolean,
    holdGesture: Modifier,
) {
    val turn = (phase * 2.4f).coerceIn(0f, 1f)
    Box(Modifier.width(bookWidth * 2.1f).height(bookWidth * 1.48f).then(holdGesture)) {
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
                val f = if (holding) (((phase - .42f) / .55f + i * .25f) + 1f) % 1f else 1f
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
                    .shadow(7.dp, RoundedCornerShape(5.dp), clip = false),
                contentAlignment = Alignment.Center,
            ) {
                DivanCover()
            }
    }
}
