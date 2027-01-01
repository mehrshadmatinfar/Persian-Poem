package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(label, 15, mod = Modifier.weight(1f))
        Switch(on, set)
    }
}

@Composable
fun ReaderModel.ReadingControls() {
    val s = settings
    ChoiceRow(
        listOf(tr("نسخ", "Naskh"), tr("وزیرمتن", "Vazirmatn"), tr("نستعلیق", "Nastaliq")),
        s.font,
    ) {
        change(s.copy(font = it))
    }
    Label(
        "به نام خداوند جان و خرد",
        s.size,
        cs.primary,
        mod = Modifier.fillMaxWidth(),
        center = true,
        font = readerFont(s.font),
    )
    Label(tr("اندازهٔ قلم  ·  ", "Text size  ·  ") + num(s.size), 14)
    Slider(
        s.size.toFloat(),
        { change(s.copy(size = it.toInt())) },
        valueRange = 14f..34f,
        steps = 19,
    )
    Label(tr("فاصلهٔ ابیات  ·  ", "Verse spacing  ·  ") + num(s.gap), 14)
    Slider(s.gap.toFloat(), { change(s.copy(gap = it.toInt())) }, valueRange = 4f..36f, steps = 15)
    Toggle(tr("شمارهٔ ابیات", "Verse numbers"), s.numbers) { change(s.copy(numbers = it)) }
    Toggle(tr("مصرع‌ها کنار هم", "Side by side"), s.paired) { change(s.copy(paired = it)) }
    Toggle(tr("روشن ماندن صفحه هنگام مطالعه", "Keep screen awake"), s.keep) {
        change(s.copy(keep = it))
    }
}

@Composable
fun ReaderModel.Options() {
    var confirm by remember { mutableStateOf(false) }
    val s = settings
    Feed {
        item { Section(tr("ظاهر برنامه", "Appearance")) }
        item {
            Column(
                Modifier.fillMaxWidth().clip(soft).background(cs.surfaceContainer).padding(16.dp)
            ) {
                ChoiceRow(
                    if (s.en) listOf("System", "Light", "Dark", "Black", "Sepia")
                    else listOf("سیستم", "روشن", "تاریک", "مشکی", "کاغذی"),
                    s.theme,
                ) {
                    change(s.copy(theme = it))
                }
                ColorChoices()
                ChoiceRow(listOf("فارسی", "English"), if (s.en) 1 else 0) {
                    change(s.copy(en = it == 1))
                }
                Toggle(tr("پویانمایی‌های برنامه", "App animations"), s.motion) {
                    change(s.copy(motion = it))
                }
                if (s.motion)
                    Toggle(
                        tr(
                            "حرکت آسمان و سروها در خانه و فال",
                            "Animate the sky and trees on Home and Hafez",
                        ),
                        s.gardenMotion,
                    ) {
                        change(s.copy(gardenMotion = it))
                    }
            }
        }
        item { Section(tr("مطالعه", "Reading")) }
        item {
            Column(
                Modifier.fillMaxWidth().clip(soft).background(cs.surfaceContainer).padding(16.dp)
            ) {
                ReadingControls()
            }
        }
        item { Section(tr("تفسیر فال حافظ", "Hafez commentary")) }
        item {
            Column(
                Modifier.fillMaxWidth().clip(soft).background(cs.surfaceContainer).padding(16.dp)
            ) {
                CommentaryChoices()
            }
        }
        item { Section(tr("بیت روز و ویجت", "Daily verse & widget")) }
        item { key(restored) { DailyChoices() } }
        item { key(restored) { DailySettings() } }
        item { Section(tr("مدیریت", "Manage")) }
        item { BackupSettings() }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                Label(tr("منبع دانلود", "Download source"), bold = true)
                SourceChips()
            }
        }
        item {
            RowButton(tr("مدیریت دانلودها", "Manage downloads"), icon = Icons.Outlined.Download) {
                open(Tab.Downloads)
            }
        }
        item {
            RowButton(tr("پاک کردن تاریخچه", "Clear history"), icon = Icons.Outlined.History) {
                confirm = true
            }
        }
        item {
            RowButton(
                tr("درباره و مجوزها", "About & licenses"),
                "Persian Poem · ${BuildConfig.VERSION_NAME}",
                Icons.Outlined.Info,
            ) {
                open(Tab.Credits)
            }
        }
    }
    if (confirm)
        Confirm(
            tr("تاریخچهٔ مطالعه و فال‌ها حذف شود؟", "Clear reading and fortune history?"),
            { confirm = false },
        ) {
            clearHistory()
            confirm = false
        }
}

@Composable
fun ReaderModel.Credits() {
    val ctx = LocalContext.current
    var license by rememberSaveable { mutableStateOf("") }
    Feed {
        item { Section("Persian Poem   ·   ${BuildConfig.VERSION_NAME}") }
        item {
            Label(
                tr(
                    "برنامه‌نویس مهرشاد متین فر • رایگان و بدون تبلیغات\nهمهٔ اطلاعات روی همین دستگاه ذخیره می‌شوند. اینترنت فقط برای دریافت آثار و فهرست آن‌ها استفاده می‌شود.",
                    "Mehrshad Matinfar • Always free and ad-free. Your reading data stays on this device. Only requested poetry and catalog downloads need the internet.",
                )
            )
        }
        item {
            Label(
                tr(
                    "اشعار، زندگی‌نامه‌ها و خلاصه‌ها از گنجور آمده‌اند. گزینش آثار، گروه‌بندی مصرع‌ها و ایجاد نمایهٔ جست‌وجو در این پروژه انجام شده است. خلاصه‌ها تفسیر ادبی‌اند و جنبهٔ پیش‌گویی ندارند.",
                    "Poetry, biographies and summaries from Ganjoor. We selected works, grouped lines and indexed the text. Summaries are literary commentary.",
                )
            )
        }
        item {
            Label(
                "ganjoor.net  ·  ganjoor/ganjoor-data @ 2cdd834\ngithub.com/mehrshadmatinfar/Persian-Poem\nGPL-3.0-only",
                13,
                cs.primary,
            )
        }
        item {
            Label(
                tr(
                    "تعبیرهای سنتی از پایگاه فال حافظِ محمود اسکندری، با تطبیق متن غزل‌ها و حذف دو مدخل خالی",
                    "Traditional readings from Mahmoud Eskandari’s Hafez Faal, matched by poem text with two empty entries omitted.",
                ) + "\ngithub.com/mahmoud-eskandari/HafezFaalDatabase · GPL-3.0",
                13,
                cs.onSurfaceVariant,
            )
        }
        item {
            RowButton(
                tr("تلگرام برنامه‌نویس", "Developer on Telegram"),
                "@mehrshadmatinfar",
                Icons.AutoMirrored.Outlined.Send,
            ) {
                runCatching {
                    ctx.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://t.me/mehrshadmatinfar"),
                        )
                    )
                }
            }
        }
        item {
            RowButton("GitHub", "mehrshadmatinfar/Persian-Poem", Icons.Outlined.Code) {
                runCatching {
                    ctx.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(
                                "https://github.com/mehrshadmatinfar/Persian-Poem"
                            ),
                        )
                    )
                }
            }
        }
        items(
            listOf(
                "Ganjoor-LICENSE.txt",
                "HafezFaal-LICENSE.txt",
                "Vazirmatn-OFL.txt",
                "Naskh-OFL.txt",
                "Nastaliq-OFL.txt",
            )
        ) { name ->
            RowButton(
                name.substringBefore('-'),
                when (name.substringBefore('-')) {
                    "Ganjoor" -> "CC BY-NC-SA 4.0"
                    "HafezFaal" -> "GPL-3.0"
                    else -> "SIL OFL 1.1"
                },
            ) {
                license = name
            }
        }
    }
    if (license.isNotEmpty())
        AlertDialog(
            { license = "" },
            text = {
                val text =
                    remember(license) {
                        ctx.assets.open(license).bufferedReader().use { it.readText() }
                    }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Label(text, 13, mod = Modifier.verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = { TextButton({ license = "" }) { Label(tr("بستن", "Close")) } },
        )
}

@Composable
internal fun ReaderModel.CommentaryChoices() {
    ChoiceRow(
        listOf(tr("تفسیر گنجور", "Ganjoor"), tr("تعبیر سنتی", "Traditional")),
        if (settings.traditional) 1 else 0,
    ) {
        change(settings.copy(traditional = it == 1))
    }
    Label(
        if (settings.traditional)
            tr(
                "تعبیرهای پایگاه فال حافظِ محمود اسکندری برای ۴۹۳ غزل در دسترس است. برای غزل‌های ۴۵۲ و ۴۶۰ تفسیر گنجور نمایش داده می‌شود.",
                "Mahmoud Eskandari’s Hafez Faal covers 493 ghazals. Ghazals 452 and 460 use Ganjoor.",
            )
        else
            tr(
                "خلاصهٔ ادبی گنجور برای هر ۴۹۵ غزل در دسترس است.",
                "Literary summaries from Ganjoor cover all 495 ghazals.",
            ),
        13,
        cs.onSurfaceVariant,
    )
}

@Composable
internal fun ReaderModel.CommentaryDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Label(tr("تفسیر فال حافظ", "Hafez commentary"), 19, bold = true) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CommentaryChoices()
            }
        },
        confirmButton = {
            TextButton(onClose) { Label(tr("بستن", "Close"), color = cs.primary) }
        },
    )
}
