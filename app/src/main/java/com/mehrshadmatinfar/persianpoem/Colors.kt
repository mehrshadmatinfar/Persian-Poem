package com.mehrshadmatinfar.persianpoem

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

val tones =
    listOf(0xff08675b, 0xff335987, 0xff654582, 0xff963a56, 0xff98501f, 0xff51662b, 0xff4e5966).map {
        Color(it)
    }

internal fun ColorScheme.tinted(s: Settings, dark: Boolean, festival: Festival): ColorScheme {
    val tone = when (festival) {
        Festival.Nowruz -> Color(0xff28703e)
        Festival.Fire -> Color(0xffa13717)
        else -> if (s.accent == 0) return this else tones[s.accent]
    }
    fun light(t: Float) = lerp(tone, Color.White, t)
    fun shade(t: Float) = lerp(tone, Color.Black, t)
    val base =
        when (s.theme) {
            3 -> Color.Black
            4 -> background
            else -> if (dark) shade(.83f) else light(.955f)
        }
    val panel =
        when (s.theme) {
            4 -> surfaceContainer
            else -> if (dark) shade(.71f) else Color.White
        }
    val ink = if (dark) light(.9f) else shade(.72f)
    val brand = if (dark) light(.65f) else tone
    val pill = if (dark) shade(.38f) else light(.82f)
    return copy(
        primary = brand,
        onPrimary = if (dark) shade(.68f) else Color.White,
        primaryContainer = pill,
        onPrimaryContainer = ink,
        secondary = brand,
        secondaryContainer = pill,
        onSecondaryContainer = ink,
        background = base,
        surface = base,
        onBackground = ink,
        onSurface = ink,
        surfaceContainer = panel,
        surfaceContainerHigh = if (dark) shade(.58f) else light(.9f),
        surfaceVariant = if (dark) shade(.5f) else light(.88f),
        onSurfaceVariant = if (dark) light(.68f) else shade(.38f),
        outlineVariant = if (dark) shade(.22f) else light(.72f),
        surfaceTint = brand,
    )
}

@Composable
fun ReaderModel.ColorChoices() {
    val labels =
        if (settings.en) listOf("Jade", "Indigo", "Iris", "Rose", "Copper", "Olive", "Slate")
        else listOf("یشمی", "لاجوردی", "بنفش", "اناری", "مسی", "زیتونی", "خاکستری")
    Label(tr("رنگ برنامه", "App color") + "  ·  " + labels[settings.accent], 14)
    if (festival.hasScene) {
        Label(
            if (festival == Festival.Nowruz)
                tr("رنگ انتخابی پس از سیزدهم فروردین بازمی‌گردد.", "Your color returns after Nowruz on 14 Farvardin.")
            else tr("رنگ انتخابی پس از چهارشنبه‌سوری بازمی‌گردد.", "Your color returns after Chaharshanbe Suri."),
            13,
            cs.onSurfaceVariant,
        )
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        tones.forEachIndexed { i, t ->
            Box(
                Modifier.size(46.dp)
                    .clip(CircleShape)
                    .clickable { change(settings.copy(accent = i)) }
                    .semantics {
                        contentDescription = labels[i]
                        selected = settings.accent == i
                    }
                    .padding(5.dp)
                    .background(t, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (settings.accent == i) Icon(Icons.Outlined.Check, null, tint = Color.White)
            }
        }
    }
}
