package com.mehrshadmatinfar.persianpoem

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlinx.coroutines.*

@Composable
fun ReaderModel.Read(page: Page) {
    val ref = page.key
    val traditional = settings.traditional
    val poem by
        produceState<Poem?>(null, ref, traditional) {
            value = withContext(Dispatchers.IO) { library.poem(ref, traditional) }
        }
    if (poem == null) {
        Busy()
        return
    }
    val p = poem!!
    val poet = library.byKey.getValue(p.key)
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var studio by rememberSaveable { mutableStateOf(false) }
    if (studio) Studio(p, selected) { studio = false }
    var shareText by rememberSaveable { mutableStateOf(false) }
    if (shareText) TextSharing(p, selected) { shareText = false }
    var tools by rememberSaveable { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    var full by rememberSaveable { mutableStateOf(false) }
    val target = if (selected < 0) ref else "$ref:$selected"
    val verses = p.verses
    val q = normal(page.query)
    val hit =
        remember(ref, q) { if (q.isEmpty()) -1 else verses.indexOfFirst { normal(it).contains(q) } }
    val initial =
        (when {
                hit >= 0 -> hit
                page.line >= 0 -> page.line
                q.isNotBlank() -> 0
                else -> position(ref)
            })
            .coerceIn(0, verses.lastIndex)
    val state = rememberLazyListState(if (initial == 0) 0 else initial + 1)
    LaunchedEffect(ref) { record(ref) }
    DisposableEffect(ref) {
        onDispose { position(ref, (state.firstVisibleItemIndex - 1).coerceIn(0, verses.lastIndex)) }
    }
    val scope = rememberCoroutineScope()
    fun turn(offset: Int) {
        val next = p.seq + offset
        if (next !in 1..library.count(poet)) return
        scope.launch {
            val nextRef = withContext(Dispatchers.IO) { library.at(poet, next).ref }
            if (this@Read.page == page) read(nextRef, 0, replace = true)
        }
    }
    BackHandler(this.page == page && (selected != -1 || full)) {
        if (selected != -1) selected = -1 else full = false
    }
    if (!full)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 5.dp)) {
            val compact = maxWidth < 288.dp + with(LocalDensity.current) { 84.sp.toDp() }
            val actions =
                @Composable {
                    RecitationAction(p, selected)
                    Action(Icons.Outlined.Image, tr("تصویر شعر", "Verse card")) { studio = true }
                    Heart(ref in hearts) { toggle("hearts", ref) }
                    Action(Icons.Outlined.TextFields, tr("تنظیم مطالعه", "Reading options")) {
                        tools = true
                    }
                    Action(Icons.Outlined.Fullscreen, tr("تمام صفحه", "Fullscreen")) { full = true }
                }
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Action(Icons.AutoMirrored.Outlined.ArrowBack, tr("بازگشت", "Back")) { back() }
                    Column(Modifier.weight(1f)) {
                        Label(poet.name, 17, bold = true, lines = 1)
                        Label(p.title, 12, cs.onSurfaceVariant, lines = 1)
                    }
                    if (!compact) actions()
                }
                if (compact)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        actions()
                    }
            }
        }
    val s = settings
    val font = readerFont(s.font)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).pointerInput(ref, selected, s.en) {
                var sum = 0f
                detectHorizontalDragGestures(
                    onDragStart = { sum = 0f },
                    onDragEnd = {
                        if (abs(sum) > 80.dp.toPx() && selected < 0)
                            turn(if ((sum > 0) != s.en) 1 else -1)
                    },
                ) { _, delta ->
                    sum += delta
                }
            },
            state,
            contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(10.dp, 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Label(p.book, 13, cs.primary, center = true)
                    Label(p.title, 20, bold = true, center = true)
                    if (p.meter.isNotBlank()) Label(p.meter, 12, cs.onSurfaceVariant, center = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ shareText = true }) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                            Label(tr("  اشتراک متن", "  Share text"), 14, cs.primary)
                        }
                        if (p.key == "hafez" && p.summary.isNotBlank())
                            TextButton({
                                selected = -1
                                studio = true
                            }) {
                                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                                Label(tr("  تصویر فال", "  Fortune card"), 14, cs.primary)
                            }
                    }
                }
            }
            itemsIndexed(verses) { i, verse ->
                val id = "$ref:$i"
                val hitHere = q.isNotBlank() && normal(verse).contains(q)
                val showNote = revision.let { note(id) }
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                selected == i -> cs.secondaryContainer
                                hitHere -> Color(0x4cecb142)
                                else -> Color.Transparent
                            }
                        )
                        .clickable { selected = if (selected == i) -1 else i }
                        .padding(horizontal = 6.dp, vertical = (s.gap / 2).dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (s.numbers || id in hearts || id in pins) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (s.numbers) Label(num(i + 1), 11, cs.onSurfaceVariant)
                            if (id in hearts)
                                Icon(Icons.Filled.Favorite, null, Modifier.size(13.dp), ruby)
                            if (id in pins)
                                Icon(Icons.Filled.Bookmark, null, Modifier.size(13.dp), cs.primary)
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        val lines = verse.lines()
                        if (s.paired && lines.size == 2)
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                for (line in lines) Label(
                                    line,
                                    s.size,
                                    mod = Modifier.weight(1f),
                                    center = true,
                                    font = font,
                                )
                            }
                        else Label(verse, s.size, center = true, font = font)
                    }
                    if (showNote.isNotBlank())
                        Label(showNote, 14, cs.primary, mod = Modifier.padding(8.dp))
                }
            }
            if (p.summary.isNotBlank())
                item {
                    Column(
                        Modifier.fillMaxWidth()
                            .padding(top = 18.dp)
                            .clip(soft)
                            .background(cs.surfaceContainer)
                            .padding(18.dp)
                    ) {
                        Label(
                            if (p.traditional) tr("تعبیر سنتی فال", "Traditional interpretation")
                            else tr("دربارهٔ غزل", "About this ghazal"),
                            16,
                            cs.primary,
                            true,
                        )
                        Spacer(Modifier.height(8.dp))
                        Label(p.summary, 16)
                        Label(
                            if (p.traditional)
                                tr(
                                    "پایگاه فال حافظ · محمود اسکندری",
                                    "Hafez Faal · Mahmoud Eskandari",
                                )
                            else tr("خلاصه از گنجور", "Summary from Ganjoor"),
                            12,
                            cs.onSurfaceVariant,
                        )
                    }
                }
            item {
                TextButton({ info = true }) {
                    Label(tr("مشخصات و منبع", "Source details"), color = cs.primary)
                }
            }
        }
        if (full) {
            TextButton({ full = false }, Modifier.align(Alignment.CenterHorizontally)) {
                Label(tr("خروج از تمام‌صفحه", "Exit fullscreen"), color = cs.primary)
            }
        } else {
            Surface(color = cs.surfaceContainer) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (selected >= 0) {
                        Action(Icons.Outlined.Close, tr("بستن", "Close")) { selected = -1 }
                        Action(Icons.Outlined.Share, tr("اشتراک متن بیت", "Share verse text")) {
                            shareText = true
                        }
                        Heart(target in hearts) { toggle("hearts", target) }
                        Action(Icons.Outlined.Image, tr("تصویر بیت", "Verse image")) {
                            studio = true
                        }
                    } else {
                        IconButton({ turn(-1) }, enabled = p.seq > 1) {
                            Icon(
                                if (s.en) Icons.Outlined.ChevronLeft
                                else Icons.Outlined.ChevronRight,
                                tr("قبلی", "Previous"),
                            )
                        }
                        Action(Icons.Outlined.Shuffle, tr("تصادفی", "Random")) {
                            random(poet, true)
                        }
                        Action(Icons.Outlined.Share, tr("اشتراک متن شعر", "Share poem text")) {
                            shareText = true
                        }
                    }
                    Action(
                        if (target in pins) Icons.Filled.Bookmark
                        else Icons.Outlined.BookmarkBorder,
                        tr("نشانک", "Bookmark"),
                    ) {
                        toggle("pins", target)
                    }
                    Action(Icons.Outlined.EditNote, tr("یادداشت", "Note")) { writing = true }
                    if (selected == -1)
                        IconButton({ turn(1) }, enabled = p.seq < library.count(poet)) {
                            Icon(
                                if (s.en) Icons.Outlined.ChevronRight
                                else Icons.Outlined.ChevronLeft,
                                tr("بعدی", "Next"),
                            )
                        }
                }
            }
        }
    }
    if (tools)
        AlertDialog(
            { tools = false },
            title = { Label(tr("تنظیم مطالعه", "Reading options"), 18, bold = true) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { ReadingControls() } },
            confirmButton = {
                TextButton({ tools = false }) { Label(tr("انجام شد", "Done"), color = cs.primary) }
            },
        )
    if (writing) {
        var text by rememberSaveable(target) { mutableStateOf(note(target)) }
        AlertDialog(
            { writing = false },
            title = {
                Label(tr("یادداشت بیت ", "Verse note ") + num(selected + 1), 17, bold = true)
            },
            text = {
                Column {
                    Label(verses[selected], 15, lines = 2)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        text,
                        { text = it.take(4000) },
                        Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                    )
                }
            },
            confirmButton = {
                TextButton({
                    updateNote(target, text)
                    writing = false
                    selected = -1
                }) {
                    Label(tr("ذخیره", "Save"), color = cs.primary)
                }
            },
            dismissButton = { TextButton({ writing = false }) { Label(tr("انصراف", "Cancel")) } },
        )
    }
    if (info)
        AlertDialog(
            { info = false },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (p.key == "hafez" && p.url.startsWith("/hafez/ghazal/")) {
                        Label(tr("تفسیر فال حافظ", "Hafez commentary"), 17, bold = true)
                        CommentaryChoices()
                        HorizontalDivider(Modifier.padding(vertical = 14.dp))
                    }
                    SelectionContainer {
                        Column {
                            Label(poet.name + " · " + p.book, 17, bold = true)
                            Label(p.title)
                            if (p.url.startsWith("/")) {
                                Label("ganjoor.net" + p.url, 13, cs.primary)
                                Label("CC BY-NC-SA 4.0", 13)
                            } else
                                Label(
                                    tr("مجموعهٔ گنجور رومیزی", "Desktop Ganjoor collection"),
                                    13,
                                    cs.primary,
                                )
                            if (p.traditional)
                                Label(
                                    "HafezFaalDatabase · Mahmoud Eskandari · GPL-3.0",
                                    13,
                                    cs.primary,
                                )
                            Label(
                                tr(
                                    "برای افزودن یادداشت، نشانک یا علاقه‌مندی به یک بیت، آن را لمس کنید. با کشیدن انگشت به چپ یا راست بین شعرها حرکت کنید.",
                                    "Tap a verse to add notes, bookmarks or favorites. Swipe horizontally to turn pages.",
                                ),
                                14,
                                cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton({ info = false }) { Label(tr("بستن", "Close")) } },
        )
}
