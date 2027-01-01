package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.core.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.*

@Composable
internal fun TabIcon(tab: Tab, icon: ImageVector, selected: Boolean, motion: Boolean) {
    val progress = remember { Animatable(1f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected, motion) {
        val play = selected && !wasSelected && motion
        wasSelected = selected
        progress.snapTo(if (play) 0f else 1f)
        if (play) progress.animateTo(1f, tween(340, easing = LinearEasing))
    }
    val tint = LocalContentColor.current
    Icon(
        icon,
        null,
        Modifier.graphicsLayer {
                val t = progress.value
                val lift = sin(PI * t).toFloat()
                val swing = sin(2 * PI * t).toFloat() * (1f - t)
                when (tab) {
                    Tab.Search -> {
                        transformOrigin = TransformOrigin(.4f, .4f)
                        rotationZ = -25f * swing
                    }
                    Tab.Fortune -> {
                        rotationZ = 11f * swing
                        scaleX = 1 + .11f * lift
                        scaleY = scaleX
                    }
                    Tab.Library -> rotationZ = 4f * swing
                    else -> translationY = -size.height * .09f * lift
                }
            }
            .drawWithContent {
                drawContent()
                val t = progress.value
                if (t <= 0f || t >= 1f) return@drawWithContent
                val lift = sin(PI * t).toFloat()
                val w = size.width
                val h = size.height
                when (tab) {
                    Tab.Library -> {
                        val spine = w * .5f
                        val edge = spine + w * .39f * cos(PI * t).toFloat()
                        val top = h * (.23f - .22f * lift)
                        val page =
                            Path().apply {
                                moveTo(spine, h * .32f)
                                quadraticTo((edge + spine) / 2, top - h * .04f, edge, top)
                                lineTo(edge, top + h * .49f)
                                quadraticTo((edge + spine) / 2, top + h * .49f, spine, h * .86f)
                                close()
                            }
                        drawPath(page, tint, alpha = lift * .86f)
                    }
                    Tab.Fortune -> {
                        sparkle(
                            Offset(w * (.25f - .12f * t), h * (.27f - .2f * t)),
                            w * .125f * lift,
                            tint,
                        )
                        sparkle(
                            Offset(w * (.72f + .18f * t), h * (.64f + .16f * t)),
                            w * .085f * lift,
                            tint,
                        )
                    }
                    else -> Unit
                }
            },
    )
}

internal fun DrawScope.sparkle(at: Offset, r: Float, color: Color) {
    val star =
        Path().apply {
            moveTo(at.x, at.y - r)
            for (i in 1..8) {
                val radius = if (i % 2 == 0) r else .32f * r
                lineTo(
                    at.x + radius * sin(i * PI / 4).toFloat(),
                    at.y - radius * cos(i * PI / 4).toFloat(),
                )
            }
            close()
        }
    drawPath(star, color)
}
