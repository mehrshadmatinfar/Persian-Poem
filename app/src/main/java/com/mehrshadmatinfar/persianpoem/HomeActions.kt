package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun ReaderModel.SettingsGear() {
    val origin = remember { page }
    var opening by remember { mutableStateOf(false) }
    val angle = remember { Animatable(0f) }
    LaunchedEffect(opening) {
        if (opening) {
            if (settings.motion) angle.animateTo(50f, tween(175, easing = FastOutSlowInEasing))
            if (page == origin) open(Tab.Settings)
            opening = false
            angle.snapTo(0f)
        }
    }
    IconButton(onClick = { opening = true }) {
        Icon(
            Icons.Outlined.Settings,
            tr("تنظیمات", "Settings"),
            Modifier.graphicsLayer { rotationZ = angle.value },
            cs.primary,
        )
    }
}

@Composable
internal fun RowScope.HomeShortcut(fortune: Boolean) {
    val model = LocalReader.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var launching by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val motion = model.settings.motion
    fun navigate() {
        if (model.page.tab == Tab.Home) {
            if (fortune) model.root(Tab.Fortune) else model.random()
        }
    }
    // Clickable owns cancellation, scrolling, keyboard input and accessibility clicks.
    // The press only animates. A completed click is the sole navigation event.
    LaunchedEffect(pressed, launching, motion) {
        when {
            launching -> {
                if (motion) progress.animateTo(1f, tween(145))
                navigate()
                progress.snapTo(0f)
                launching = false
            }
            pressed && motion ->
                progress.animateTo(
                    1f,
                    infiniteRepeatable(tween(740, easing = LinearEasing)),
                )
            else -> progress.snapTo(0f)
        }
    }
    val tint = cs.primary
    Row(
        Modifier.weight(1f)
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (fortune) cs.secondaryContainer else cs.surfaceContainer)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
            ) {
                if (!launching) {
                    if (pressed || !motion) navigate() else launching = true
                }
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (fortune) Icons.Outlined.AutoAwesome else Icons.Outlined.Shuffle,
            null,
            Modifier.graphicsLayer {
                    val t = progress.value
                    val pulse = sin(PI * t).toFloat()
                    scaleX = 1f + .14f * pulse
                    scaleY = scaleX
                    rotationZ = (if (fortune) 14f else -12f) * sin(2 * PI * t).toFloat()
                    if (!fortune) translationX = size.width * .16f * sin(2 * PI * t).toFloat()
                }
                .drawWithContent {
                    drawContent()
                    val t = progress.value
                    if (fortune && t > 0 && t < 1) {
                        val r = size.width * sin(PI * t).toFloat()
                        sparkle(
                            Offset(size.width * .13f, size.height * (.34f - .35f * t)),
                            r * .14f,
                            tint,
                        )
                        sparkle(
                            Offset(size.width * .9f, size.height * (.5f + .32f * t)),
                            r * .1f,
                            tint,
                        )
                    }
                },
            tint,
        )
        Spacer(Modifier.width(8.dp))
        Label(
            if (fortune) model.tr("فال حافظ", "Hafez") else model.tr("شعر تصادفی", "Random poem"),
            14,
            tint,
            true,
        )
    }
}
