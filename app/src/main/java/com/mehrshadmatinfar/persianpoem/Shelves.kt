package com.mehrshadmatinfar.persianpoem

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*

// A miniature landscape drawn at screen resolution.
@Composable
fun BoxScope.Garden(daily: Boolean = false) {
    val model = LocalReader.current
    val festival = model.festival
    val settings = model.settings
    val moving = daily && settings.motion && settings.gardenMotion
    val sky =
        if (daily) {
            val time = model.clock
            val current = remember(time) { skyAt(time) }
            if (moving)
                key(current.daytime) {
                    val position by
                        animateFloatAsState(current.progress, tween(900), label = "Sky position")
                    current.copy(progress = position)
                }
            else current
        } else null
    val accent = settings.accent
    val base = tones[accent]
    fun tone(orig: Color, b: Float) =
        if (accent == 0) orig else lerp(base, if (b < 0) Color.Black else Color.White, abs(b))
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        if (sky != null) drawDailySky(sky, base)
        else {
            drawRect(
                Brush.verticalGradient(
                    listOf(tone(Color(0xff073e3a), -.53f), tone(Color(0xff126658), -.07f))
                )
            )
            drawCircle(gold, w * .048f, Offset(.15f * w, .74f * h))
            for (i in 1..29) {
                drawCircle(
                    gold.copy(alpha = .32f),
                    if (i % 3 == 0) 1.1.dp.toPx() else .6.dp.toPx(),
                    Offset(w * ((i * 31) % 100) / 100, h * ((i * 13) % 87) / 100),
                )
            }
        }
        for (i in 0..2) {
            val path =
                Path().apply {
                    moveTo(0f, h)
                    for (j in 0..90) {
                        val x = j / 90f
                        lineTo(
                            w * x,
                            h *
                                (.86f + i * .05f -
                                    .054f * cos(x * 10 + i * 2) -
                                    .025f * sin(x * 17 - i * 1.2f)),
                        )
                    }
                    lineTo(w, h)
                    close()
                }
            drawPath(
                path,
                listOf(
                    tone(Color(0xff428778), .25f),
                    tone(Color(0xff215e57), -.13f),
                    tone(Color(0xff093e39), -.42f),
                )[i],
            )
        }
    }
    val wind =
        if (moving) {
            rememberInfiniteTransition(label = "Breeze")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 2f * PI.toFloat(),
                    animationSpec = infiniteRepeatable(tween(5600, easing = LinearEasing)),
                    label = "Cypresses",
                )
        } else null
    Spacer(
        Modifier.matchParentSize().graphicsLayer().drawWithCache {
            val h = size.height
            val baseY = h * .97f
            val r = size.width * .028f
            val trees = listOf(.04f to .54f, .085f to .69f, .93f to .61f, .967f to .49f)
            val silhouettes = trees.map { (x, y) ->
                val center = x * size.width
                val top = y * h
                Path().apply {
                    moveTo(center, baseY)
                    cubicTo(center - r, baseY, center - r, top + h * .2f, center, top)
                    cubicTo(center + r, top + h * .2f, center + r, baseY, center, baseY)
                }
            }
            val shade = tone(Color(0xff063732), -.58f)
            onDrawBehind {
                trees.forEachIndexed { index, (x, y) ->
                    val basePoint = Offset(x * size.width, baseY)
                    val angle =
                        wind?.let {
                            1.4f * sin(it.value + x * 4) + .35f * sin(2 * it.value + y * 8)
                        } ?: 0f
                    rotate(angle, basePoint) {
                        drawPath(silhouettes[index], shade)
                        drawLine(
                            gold.copy(alpha = .5f),
                            Offset(basePoint.x, (y + .12f) * h),
                            basePoint,
                            1.5f,
                        )
                    }
                }
            }
        }
    )
    when {
        festival.hasScene -> FestivalBackdrop(festival)
        festival == Festival.Azar -> PomegranateBackdrop()
    }
}

@Composable
fun Seal(text: String, idx: Int = 0) {
    val colors = listOf(0xffcbeae0, 0xfff4e3c8, 0xffe3e1f4, 0xfff4dcda, 0xffd5e6f4)
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val path = Path()
            for (i in 0..120) {
                val a = i * PI / 60
                val r = size.width * (.467 + .031 * cos(a * 10))
                val x = center.x + (r * cos(a)).toFloat()
                val y = center.y + (r * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, Color(colors[idx.mod(5)]))
            drawCircle(pine.copy(.2f), size.width * .36f, style = Stroke(1.dp.toPx()))
        }
        Label(text.take(1), 23, pine, true, font = Naskh)
    }
}

@Composable
fun ReaderModel.Home() {
    val verse = day
    val latest = recent.filter { r -> installed.any { it.key == r.substringBefore(':') } }.take(3)
    Feed {
        if (verse != null)
            item {
                Box(Modifier.fillMaxWidth().clip(soft).clickable { read(verse.ref, 0) }) {
                    Garden(daily = true)
                    Column(
                        Modifier.fillMaxWidth()
                            .padding(32.dp, 43.dp, 32.dp, if (festival.hasScene) 88.dp else 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Label(tr("✦   بیت روز   ✦", "✦   Verse of the day   ✦"), 13, gold, true)
                        Spacer(Modifier.height(13.dp))
                        Label(
                            verse.verses.first().take(210),
                            22,
                            Color.White,
                            center = true,
                            font = Naskh,
                            lines = 4,
                        )
                        Spacer(Modifier.height(12.dp))
                        Label("—   " + library.byKey.getValue(verse.key).name + "   —", 14, gold)
                    }
                }
            }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(tr("فال حافظ", "Hafez"), tr("شعر تصادفی", "Random poem")).forEachIndexed {
                    i,
                    t ->
                    Row(
                        Modifier.weight(1f)
                            .heightIn(min = 66.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (i == 0) cs.secondaryContainer else cs.surfaceContainer)
                            .clickable { if (i == 0) root(Tab.Fortune) else random() }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            if (i == 0) Icons.Outlined.AutoAwesome else Icons.Outlined.Shuffle,
                            null,
                            tint = cs.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Label(t, 14, cs.primary, true)
                    }
                }
            }
        }
        item { Section(tr("شاعران", "Poets"), tr("همهٔ شاعران", "View all")) { root(Tab.Library) } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(installed.sortedByDescending { it.key in favPoets }) { p ->
                    Column(
                        Modifier.widthIn(min = 62.dp)
                            .clip(soft)
                            .clickable { open(Tab.Poet, p.key) }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Portrait(p)
                        Spacer(Modifier.height(5.dp))
                        Label(p.name, 13, lines = 1)
                    }
                }
            }
        }
        if (latest.isNotEmpty()) {
            item {
                Section(tr("ادامهٔ مطالعه", "Continue reading"), tr("تاریخچه", "History")) {
                    savedTab = 3
                    root(Tab.Saved)
                }
            }
            item { SavedItems(latest) }
        } else {
            item { Section(tr("پیشنهاد برای مطالعه", "Reading picks")) }
            item { SavedItems(listOf("hafez:2132", "ferdousi:1321", "khayyam:1119")) }
        }
    }
}

@Composable
fun ReaderModel.Portrait(p: Poet) {
    val image =
        remember(p.key) {
            library.portrait(p)?.let {
                android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap()
            }
        }
    if (image == null) Seal(p.name, library.poets.indexOf(p))
    else
        Image(
            image,
            null,
            Modifier.size(50.dp).clip(CircleShape).background(cs.secondaryContainer),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )
}

@Composable
fun ReaderModel.SourceChips() {
    ChoiceRow(
        if (settings.en) listOf("Auto", "Ganjoor", "GitHub", "File")
        else listOf("خودکار", "گنجور", "گیت‌هاب", "فایل"),
        source.ordinal,
    ) {
        choose(Source.entries[it])
    }
    Label(
        when (source) {
            Source.Auto ->
                tr(
                    "ابتدا گنجور، سپس بستهٔ جایگزین در صورت وجود",
                    "Ganjoor first, with fallback packs when available",
                )
            Source.Ganjoor ->
                tr("مجموعه‌های رسمی گنجور رومیزی", "Official Desktop Ganjoor collections")
            Source.Mirror ->
                tr(
                    "بسته‌های آمادهٔ مخزن برنامه، شامل گزیده‌ها",
                    "App repository packs, including selections",
                )
            Source.File ->
                tr(
                    "فایل تک‌شاعری GDB، ZIP گنجور یا بستهٔ برنامه",
                    "Single-poet Ganjoor ZIP, GDB or an app pack",
                )
        },
        13,
        cs.onSurfaceVariant,
    )
}

@Composable
fun ReaderModel.Shelves(downloads: Boolean) {
    var remove by remember { mutableStateOf<Poet?>(null) }
    var pending by remember { mutableStateOf<List<Poet>?>(null) }
    var century by rememberSaveable { mutableIntStateOf(0) }
    var localOnly by rememberSaveable { mutableStateOf(false) }
    val picker =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        ) {
            it?.let(::fromDevice)
        }
    val centuries =
        listOf(0) + library.poets.map { it.century }.filter { it > 0 }.distinct().sorted()
    val generation = changes
    val results =
        remember(
            poetQuery,
            century,
            localOnly,
            source,
            installed.toList(),
            favPoets.toList(),
            generation,
            library.poets.size,
        ) {
            val q = normal(poetQuery)
            library.poets
                .filter { p ->
                    (!localOnly || p in installed) &&
                        (century == 0 || p.century == century) &&
                        (q.isEmpty() || normal(p.name + p.full + p.key).contains(q)) &&
                        (!downloads ||
                            when (source) {
                                Source.Mirror -> p.sha.isNotBlank()
                                Source.Ganjoor -> p.archive > 0
                                else -> true
                            })
                }
                .sortedByDescending {
                    (if (it in installed) 2 else 0) + (if (it.key in favPoets) 1 else 0)
                }
        }
    val toGet = results.filter {
        it !in installed ||
            ((source == Source.Auto || source == Source.Ganjoor) &&
                it.archive > 0 &&
                it.works > library.count(it) &&
                !library.overrideFile(it).exists())
    }
    val state = rememberLazyListState()
    LaunchedEffect(century, poetQuery, source, localOnly) { state.scrollToItem(0) }
    Feed(state) {
        if (downloads)
            item {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(soft)
                        .background(cs.surfaceContainer)
                        .padding(14.dp)
                ) {
                    Label(tr("منبع دریافت", "Source"), 16, bold = true)
                    SourceChips()
                    if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (source == Source.File) {
                        Button(
                            { picker.launch(arrayOf("*/*")) },
                            enabled = !importing && progress.isEmpty(),
                        ) {
                            Label(tr("انتخاب فایل", "Choose file"), color = cs.onPrimary)
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (queue != null)
                                Button({ queue?.cancel() }) {
                                    Label(tr("توقف همه", "Pause all"), color = cs.onPrimary)
                                }
                            else
                                Button(
                                    { pending = toGet },
                                    enabled =
                                        toGet.isNotEmpty() && progress.isEmpty() && !importing,
                                ) {
                                    Label(
                                        tr("دریافت همه", "Get all") + " (" + num(toGet.size) + ")",
                                        13,
                                        cs.onPrimary,
                                    )
                                }
                            TextButton({ refreshDirectory() }, enabled = !importing) {
                                Label(tr("تازه‌سازی فهرست", "Refresh list"), 13, cs.primary)
                            }
                        }
                    }
                }
            }
        item {
            Field(poetQuery, tr("جست‌وجوی شاعر", "Find a poet")) { poetQuery = it }
            ChoiceRow(
                centuries.map {
                    if (it == 0) tr("همهٔ قرن‌ها", "All centuries")
                    else tr("قرن ", "Century ") + num(it)
                },
                centuries.indexOf(century),
            ) {
                century = centuries[it]
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(
                    num(results.size) +
                        tr(" شاعر", " poets") +
                        "  ·  " +
                        num(installed.sumOf { library.count(it) }) +
                        tr(" اثر آفلاین", " offline works"),
                    13,
                    cs.primary,
                    mod = Modifier.weight(1f),
                )
                FilterChip(
                    localOnly,
                    { localOnly = !localOnly },
                    { Label(tr("روی گوشی", "On device"), 13) },
                )
            }
        }
        if (status.isNotEmpty()) item { Label(status, 13, cs.primary) }
        if (results.isEmpty()) item { Empty(tr("شاعری پیدا نشد", "No poet found")) }
        items(results, key = { it.key }) { p ->
            val has = p in installed
            val percent = progress[p.key]
            val size = if (source == Source.Mirror || p.archive == 0) p.bytes else p.archive
            val count =
                if (has) library.count(p) else if (source == Source.Mirror) p.count else p.works
            val allowed =
                source != Source.File &&
                    (source != Source.Mirror || p.sha.isNotEmpty()) &&
                    (source != Source.Ganjoor || p.archive > 0)
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cs.surfaceContainer)
                    .clickable(enabled = has) { open(Tab.Poet, p.key) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Portrait(p)
                Column(Modifier.weight(1f)) {
                    Label(p.name, 16, bold = true, lines = 1)
                    Label(
                        listOfNotNull(
                                if (p.century > 0) tr("قرن ", "C. ") + num(p.century) else null,
                                if (count > 0) num(count) + tr(" اثر", " works") else null,
                                if (has) tr("آفلاین", "Offline")
                                else if (size > 1) num((size + 1023) / 1024) + " KB" else null,
                            )
                            .joinToString(" · "),
                        12,
                        cs.onSurfaceVariant,
                    )
                    if (percent != null) {
                        LinearProgressIndicator(
                            progress = { percent },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Label(num((percent * 100).toInt()) + "%", 12)
                    } else if (
                        allowed &&
                            remember(generation, progress.size) {
                                library.partial(p).exists() ||
                                    java.io.File(library.dir, p.key + ".mirror.part").exists()
                            }
                    )
                        Label(tr("ادامهٔ دریافت", "Resume download"), 12, cs.primary)
                }
                if (percent != null)
                    Action(Icons.Outlined.Pause, tr("توقف", "Pause")) { jobs[p.key]?.cancel() }
                else if (!has) {
                    if (allowed)
                        Action(Icons.Outlined.Download, tr("دریافت ", "Download ") + p.name) {
                            download(p)
                        }
                    else if (!downloads)
                        Action(Icons.Outlined.FolderOpen, tr("انتخاب منبع", "Change source")) {
                            open(Tab.Downloads)
                        }
                } else if (downloads) {
                    if (allowed)
                        Action(Icons.Outlined.Refresh, tr("به‌روزرسانی ", "Update ") + p.name) {
                            download(p)
                        }
                    if (!p.bundled)
                        Action(Icons.Outlined.DeleteOutline, tr("حذف", "Remove"), cs.error) {
                            remove = p
                        }
                } else Heart(p.key in favPoets) { toggle("favPoets", p.key) }
            }
        }
    }
    pending?.let { list ->
        val mb =
            list.sumOf {
                if (source == Source.Mirror || it.archive == 0) it.bytes else it.archive
            } / 1048576 + 1
        AlertDialog(
            { pending = null },
            title = { Label(tr("دریافت گروهی", "Batch download"), 18, bold = true) },
            text = {
                Label(
                    num(list.size) +
                        tr(" مجموعه، حدود ", " volumes, about ") +
                        num(mb) +
                        tr(
                            " مگابایت دانلود. برای نوشتن داده‌ها فضای بیشتری لازم است. تا پایان، برنامه را باز نگه دارید.",
                            " MB to download. Allow extra storage and keep the app open.",
                        )
                )
            },
            confirmButton = {
                TextButton({
                    pending = null
                    downloadAll(list)
                }) {
                    Label(tr("دریافت", "Download"), color = cs.primary)
                }
            },
            dismissButton = { TextButton({ pending = null }) { Label(tr("انصراف", "Cancel")) } },
        )
    }
    remove?.let { poet ->
        Confirm(
            tr("حذف مجموعهٔ ", "Remove ") +
                poet.name +
                tr("؟ یادداشت‌ها و نشان‌ها حفظ می‌شوند.", "? Notes and bookmarks will be kept."),
            { remove = null },
        ) {
            remove(poet)
            remove = null
        }
    }
}

@Composable
fun ReaderModel.Heart(on: Boolean, action: () -> Unit) =
    Action(
        if (on) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        tr(
            if (on) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
            if (on) "Unfavorite" else "Favorite",
        ),
        if (on) ruby else cs.primary,
        action,
    )

@Composable
fun ReaderModel.Confirm(title: String, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        close,
        text = { Label(title) },
        confirmButton = { TextButton(confirm) { Label(tr("حذف", "Remove"), color = cs.error) } },
        dismissButton = { TextButton(close) { Label(tr("انصراف", "Cancel")) } },
    )
}

@Composable
fun ReaderModel.Author(p: Poet) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val books by
        produceState<List<Pair<String, Int>>?>(null, p.key) {
            value = withContext(Dispatchers.IO) { library.books(p.key) }
        }
    Feed {
        item {
            Column(
                Modifier.fillMaxWidth().clip(soft).background(cs.surfaceContainer).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Portrait(p)
                    Spacer(Modifier.width(14.dp))
                    Label(p.full, 17, bold = true, mod = Modifier.weight(1f))
                    Heart(p.key in favPoets) { toggle("favPoets", p.key) }
                }
                Spacer(Modifier.height(8.dp))
                Label(p.bio, 14, cs.onSurfaceVariant, lines = if (expanded) Int.MAX_VALUE else 3)
                TextButton({ expanded = !expanded }) {
                    Label(
                        if (expanded) tr("کمتر", "Less") else tr("زندگی‌نامه", "Biography"),
                        14,
                        cs.primary,
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ random(p) }) {
                    Icon(Icons.Outlined.Shuffle, null)
                    Spacer(Modifier.width(6.dp))
                    Label(tr("شعر تصادفی", "Random poem"), color = cs.onPrimary)
                }
                if (p.key == "hafez")
                    OutlinedButton({ open(Tab.Fortune) }) {
                        Label(tr("فال حافظ", "Hafez"), color = cs.primary)
                    }
            }
        }
        item { Section(tr("آثار", "Works") + "  ·  " + num(library.count(p))) }
        if (books == null) item { Busy() }
        items(books.orEmpty()) { (name, count) ->
            RowButton(name, num(count) + tr(" اثر", " works"), Icons.Outlined.Book) {
                open(Tab.Book, p.key, name)
            }
        }
    }
}

@Composable
fun ReaderModel.Book(k: String, title: String) {
    var q by rememberSaveable { mutableStateOf("") }
    val poems by
        produceState<List<Poem>?>(null, k, title) {
            value = withContext(Dispatchers.IO) { library.book(k, title) }
        }
    val list =
        remember(poems, q) {
            if (q.isBlank()) poems.orEmpty()
            else poems.orEmpty().filter { normal(it.first + it.title).contains(normal(q)) }
        }
    Feed {
        item { Field(q, tr("عنوان، شماره یا مصرع نخست", "Title, number or first line")) { q = it } }
        if (poems == null) item { Busy() }
        else if (list.isEmpty()) item { Empty(tr("نتیجه‌ای یافت نشد", "No results")) }
        else
            item {
                Section(num(list.size) + tr(" اثر", " works"), tr("شعر تصادفی", "Random poem")) {
                    read(list.random().ref)
                }
            }
        items(list, key = { it.id }) { v -> RowButton(v.first, v.title) { read(v.ref) } }
    }
}

@Composable
fun Field(q: String, hint: String, change: (String) -> Unit) {
    OutlinedTextField(
        q,
        change,
        Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(22.dp),
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
        placeholder = { Label(hint, 14, cs.onSurfaceVariant) },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (q.isNotBlank())
                Action(Icons.Outlined.Close, LocalReader.current.tr("پاک کردن", "Clear")) {
                    change("")
                }
        },
    )
}

@Composable
fun ChoiceRow(values: List<String>, index: Int, choose: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(values) { i, t ->
            FilterChip(i == index, { choose(i) }, { Label(t, 14, lines = 1) }, shape = CircleShape)
        }
    }
}

@Composable
fun ReaderModel.Search() {
    val pool = installed.toList()
    val key = filter
    val q = query
    var limit by remember(q, key) { mutableIntStateOf(60) }
    val target = pool.filter { key.isBlank() || it.key == key }
    var found by remember(q, key, limit) { mutableStateOf<List<Poem>?>(null) }
    LaunchedEffect(q, key, pool, limit) {
        if (normal(q).isEmpty()) return@LaunchedEffect
        delay(260)
        found =
            withContext(Dispatchers.IO) {
                val list = mutableListOf<Poem>()
                for (p in target) {
                    ensureActive()
                    list += library.search(p.key, q, limit + 1 - list.size)
                    if (list.size > limit) break
                }
                list
            }
    }
    Column(Modifier.padding(horizontal = 18.dp)) {
        Field(q, tr("واژه، عبارت یا عنوان شعر", "Word, phrase or title")) { query = it }
        ChoiceRow(
            listOf(tr("همه", "All")) + pool.map { it.name },
            pool.indexOfFirst { it.key == key } + 1,
        ) {
            filter = pool.getOrNull(it - 1)?.key.orEmpty()
        }
    }
    when {
        normal(q).isBlank() ->
            Empty(
                tr(
                    "در متن همهٔ آثار آفلاین جست‌وجو کنید. فاصله، نیم‌فاصله و اعراب نادیده گرفته می‌شوند.",
                    "Search all offline works, ignoring spacing and vowel marks.",
                ),
                Icons.Outlined.Search,
            )
        found == null -> Busy()
        found!!.isEmpty() -> Empty(tr("نتیجه‌ای پیدا نشد", "No matches"))
        else ->
            key(q, key) {
                Feed {
                    items(found!!.take(limit), key = { it.ref }) { p ->
                        RowButton(p.first, library.byKey.getValue(p.key).name + " · " + p.title) {
                            read(p.ref, query = q)
                        }
                    }
                    if (found!!.size > limit)
                        item {
                            TextButton({ limit += 60 }) {
                                Label(tr("نتایج بیشتر", "More results"), color = cs.primary)
                            }
                        }
                }
            }
    }
}

@Composable
fun ReaderModel.Saved() {
    val categories =
        listOf(
            tr("علاقه‌مندی‌ها", "Favorites"),
            tr("نشانک‌ها", "Bookmarks"),
            tr("یادداشت‌ها", "Notes"),
            tr("تاریخچه", "History"),
            tr("فال‌ها", "Fortunes"),
        )
    val refs = listOf(hearts, pins, notes, recent, fortunes)[savedTab].toList()
    Box(Modifier.padding(horizontal = 18.dp)) { ChoiceRow(categories, savedTab) { savedTab = it } }
    key(savedTab) {
        if (refs.isEmpty())
            Empty(tr("هنوز چیزی در این بخش ذخیره نشده است.", "Nothing saved here yet."))
        else Feed { items(refs.chunked(15)) { chunk -> SavedItems(chunk, savedTab == 2) } }
    }
}

@Composable
fun ReaderModel.SavedItems(refs: List<String>, showNotes: Boolean = false) {
    val result by
        produceState<Map<String, Poem>?>(null, refs, installed.toList()) {
            value = withContext(Dispatchers.IO) { library.saved(refs) }
        }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (result == null) Busy()
        else
            for (ref in refs) {
                val id = ref.split(':').take(2).joinToString(":")
                val v = result?.get(id)
                val idx = ref.split(':').getOrNull(2)?.toIntOrNull() ?: -1
                val name = library.byKey.getValue(ref.substringBefore(':')).name
                if (v != null) {
                    val extra = if (showNotes) note(ref) else v.title
                    RowButton(v.verses.getOrNull(idx) ?: v.first, name + " · " + extra) {
                        read(id, idx)
                    }
                } else
                    RowButton(
                        name,
                        tr("برای مطالعه دوباره دریافت کنید", "Download again to read"),
                        Icons.Outlined.Download,
                    ) {
                        open(Tab.Downloads)
                    }
            }
    }
}
