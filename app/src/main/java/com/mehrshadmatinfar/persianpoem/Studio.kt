package com.mehrshadmatinfar.persianpoem

import android.content.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import java.io.*
import kotlin.math.*
import kotlinx.coroutines.*

private val dimensions =
    listOf(1080 to 1080, 1080 to 1350, 1080 to 1920, 1920 to 1080, 1080 to 1440, 1440 to 1080)

private fun Design.ext() =
    when (document) {
        1 -> "svg"
        2 -> "pdf"
        else -> if (jpeg) "jpg" else "png"
    }

private val falColors =
    listOf(
        listOf("#FAF3E2", "#FFFDF5", "#433A2B"),
        listOf("#072F32", "#105047", "#F9EBCA"),
        listOf("#132444", "#243658", "#FAEBCE"),
        listOf("#FAEFEF", "#FFF8F5", "#65263F"),
        listOf("#380E23", "#871D38", "#FFF1D2"),
        listOf("#101936", "#125766", "#FFE6AD"),
        listOf("#FFFDF6", "#F8E8DB", "#4C1D2D"),
    )

fun falDesign(index: Int = 5): Design {
    val paper = Paper.entries.getOrNull(index - falColors.size)
    val colors = if (paper == null) falColors[index] else listOf("#FFF9EF", "#FAF2DF", "#221916")
    return Design(
        width = 1440,
        height = 2560,
        bg = colors[0],
        end = colors[1],
        ink = colors[2],
        fortune = true,
        paper = paper,
        mode = if (paper == null) 1 else 0,
        font = if (paper == null) 0 else 1,
        frame = paper == null && index != 3 && index != 6,
        ornament =
            when (index) {
                4 -> Ornament.Pomegranate
                5 -> Ornament.Hafez
                else -> Ornament.None
            },
        spacing = if (paper == null) 1.04f else 1f,
        author = false,
    )
}

@Composable
private fun ReaderModel.FortunePresets(design: Design, choose: (Design) -> Unit) {
    val context = LocalContext.current
    val names =
        if (settings.en)
            listOf(
                "Ivory",
                "Jade",
                "Indigo",
                "Rose",
                "Pomegranate",
                "Hafez",
                "Parchment",
                "Watercolor",
                "Hafezieh",
                "Tilework",
            )
        else
            listOf(
                "عاجی",
                "یشم",
                "لاجورد",
                "گلبرگ",
                "انار",
                "حافظ",
                "کاغذی",
                "انار آبرنگی",
                "باغ حافظیه",
                "کاشی‌کاری",
            )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        listOf(5, 7, 8, 9, 0, 1, 2, 3, 4, 6).forEach { i ->
            val preset = remember(i) { falDesign(i) }
            val shape = RoundedCornerShape(12.dp)
            val selected = design.fortune && design.paper == preset.paper && design.bg == preset.bg
            Box(
                Modifier.widthIn(min = 78.dp)
                    .heightIn(min = 64.dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(preset.bg, preset.end).map { Color(it.toColorInt()) }
                        )
                    )
                    .border(
                        if (selected) 2.dp else 1.dp,
                        if (selected) cs.primary else cs.outlineVariant,
                        shape,
                    )
                    .clickable { choose(preset) },
                contentAlignment = Alignment.Center,
            ) {
                preset.paper?.let { paper ->
                    val art =
                        remember(paper) {
                            BitmapFactory.decodeResource(
                                    context.resources,
                                    paper.artwork,
                                    BitmapFactory.Options().apply { inSampleSize = 8 },
                                )
                                .asImageBitmap()
                        }
                    Image(
                        art,
                        null,
                        Modifier.matchParentSize().padding(2.dp).clip(shape),
                        contentScale = ContentScale.FillBounds,
                    )
                }
                Label(
                    names[i],
                    13,
                    Color(preset.ink.toColorInt()),
                    true,
                    Modifier.padding(8.dp),
                )
            }
        }
    }
}

private fun Design.mime() =
    when (document) {
        1 -> "image/svg+xml"
        2 -> "application/pdf"
        else -> if (jpeg) "image/jpeg" else "image/png"
    }

private fun writeImage(card: VerseCard, d: Design, page: Int, stream: OutputStream) {
    stream.use {
        if (d.document == 1) {
            card.svg(page, it)
            return
        }
        if (d.document == 2) {
            writePdf(card, d, page..page, it)
            return
        }
        val bitmap = card.bitmap(page)
        try {
            check(
                bitmap.compress(
                    if (d.jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG,
                    95,
                    it,
                )
            )
        } finally {
            bitmap.recycle()
        }
    }
}

private fun gallery(ctx: Context, card: VerseCard, d: Design, page: Int, target: Uri?) {
    val resolver = ctx.contentResolver
    if (target != null) {
        writeImage(card, d, page, requireNotNull(resolver.openOutputStream(target)))
        return
    }
    check(Build.VERSION.SDK_INT >= 29)
    val values =
        ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                "PersianPoem-" + System.currentTimeMillis() + "-" + (page + 1) + "." + d.ext(),
            )
            put(MediaStore.Images.Media.MIME_TYPE, d.mime())
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Persian Poem")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        writeImage(card, d, page, requireNotNull(resolver.openOutputStream(uri)))
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) > 0)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

fun shareCards(ctx: Context, card: VerseCard, d: Design, pages: IntRange): Intent {
    val dir = File(ctx.cacheDir, "cards").apply { mkdirs() }
    dir.listFiles()
        ?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }
        ?.forEach { it.delete() }
    val files = ArrayList<Uri>()
    for (index in (if (d.document == 2) pages.first..pages.first else pages)) {
        val f = File.createTempFile("verse-" + (index + 1) + "-", "." + d.ext(), dir)
        if (d.document == 2) f.outputStream().use { writePdf(card, d, pages, it) }
        else writeImage(card, d, index, f.outputStream())
        files.add(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f))
    }
    return Intent(if (files.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
        type = d.mime()
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (files.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, files)
        else putExtra(Intent.EXTRA_STREAM, files.first())
        clipData =
            ClipData.newUri(ctx.contentResolver, "Persian Poem", files.first()).apply {
                files.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
    }
}

@Composable
private fun Hex(title: String, value: String, set: (String) -> Unit) {
    var input by remember { mutableStateOf(value.drop(1)) }
    LaunchedEffect(value) { if (!value.equals("#" + input, true)) input = value.drop(1) }
    OutlinedTextField(
        input,
        { s ->
            input = s.filter { it in "0123456789ABCDEFabcdef" }.take(6).uppercase()
            if (input.length == 6) set("#" + input)
        },
        Modifier.fillMaxWidth(),
        label = { Label(title, 13) },
        prefix = { Text("#") },
        singleLine = true,
        isError = input.length != 6,
        leadingIcon = {
            Box(
                Modifier.size(26.dp)
                    .clip(CircleShape)
                    .background(Color(android.graphics.Color.parseColor(value)))
                    .border(1.dp, cs.outlineVariant, CircleShape)
            )
        },
    )
}

@Composable
private fun Tune(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    change: (Float) -> Unit,
) {
    Label(label, 14)
    Slider(value, change, valueRange = range)
}

@Composable
fun ReaderModel.Studio(p: Poem, selected: Int, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("studio", Context.MODE_PRIVATE) }
    val canFal = p.key == "hafez" && p.url.startsWith("/hafez/ghazal/") && p.summary.isNotBlank()
    var style by rememberSaveable {
        mutableStateOf(
            (if (canFal && selected < 0) falDesign() else Design(font = settings.font)).json()
        )
    }
    val d = remember(style) { Design.decode(style) }
    fun set(s: Design) {
        style = s.json()
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var current by rememberSaveable { mutableIntStateOf(0) }
    var all by rememberSaveable { mutableStateOf(selected < 0) }
    var chosen by rememberSaveable {
        mutableStateOf(if (selected < 0) intArrayOf() else intArrayOf(selected))
    }
    val isFal = all && canFal && d.fortune
    val verses =
        remember(all, chosen) { if (all) p.verses else chosen.sorted().map { p.verses[it] } }
    var background by remember { mutableStateOf<Bitmap?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var select by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    var multi by rememberSaveable { mutableStateOf(false) }
    var pageCount by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var card by remember { mutableStateOf<VerseCard?>(null) }
    val name = library.byKey.getValue(p.key).name
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                runCatching {
                    ctx.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                set(d.copy(photo = uri.toString(), mode = 2, paper = null))
            }
        }
    LaunchedEffect(d.photo) {
        background = null
        if (d.photo.isNotBlank()) {
            background =
                withContext(Dispatchers.IO) {
                    runCatching { photo(ctx, Uri.parse(d.photo)) }.getOrNull()
                }
            if (background == null) {
                toast(tr("تصویر را دوباره انتخاب کنید", "Select your photo again"))
                set(d.copy(mode = 0, photo = ""))
            }
        }
    }
    LaunchedEffect(d, verses, background, current, isFal, p.summary) {
        card = null
        delay(60)
        val bg = background
        val idx = current
        val result =
            withContext(Dispatchers.Default) {
                val renderer = VerseCard(ctx, d, verses, name, bg, if (isFal) p else null)
                renderer to renderer.bitmap(idx, true)
            }
        preview = result.second
        pageCount = result.first.count
        current = current.coerceAtMost(pageCount - 1)
        card = result.first
    }
    fun export(share: Boolean, target: Uri? = null) {
        val renderer = card ?: return
        val list =
            if (multi && renderer.count <= 24 && (target == null || d.document == 2))
                0 until renderer.count
            else current..current
        exporting = true
        scope.launch {
            try {
                if (share) {
                    val intent = withContext(Dispatchers.IO) { shareCards(ctx, renderer, d, list) }
                    ctx.startActivity(
                        Intent.createChooser(intent, tr("اشتراک تصویر", "Share image"))
                    )
                } else {
                    withContext(Dispatchers.IO) {
                        if (target != null && d.document == 2)
                            requireNotNull(ctx.contentResolver.openOutputStream(target)).use {
                                writePdf(renderer, d, list, it)
                            }
                        else for (index in list) gallery(ctx, renderer, d, index, target)
                    }
                    toast(tr("فایل ذخیره شد", "File saved"))
                }
            } catch (e: Exception) {
                toast(
                    tr(
                        "خروجی ذخیره نشد. فضای دستگاه را بررسی کنید.",
                        "Export failed. Check device storage.",
                    )
                )
            } finally {
                exporting = false
            }
        }
    }
    val saveAs =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(d.mime())) {
            if (it != null) export(false, it)
        }
    Dialog(
        { if (!exporting) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = cs.background) {
            Column(
                Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Action(Icons.Outlined.Close, tr("بستن", "Close")) { if (!exporting) close() }
                    IconButton(
                        { export(true) },
                        enabled = card != null && !exporting && (d.mode != 2 || background != null),
                    ) {
                        Icon(
                            Icons.Outlined.Share,
                            tr("ارسال خروجی", "Share file"),
                            tint = cs.primary,
                        )
                    }
                    Label(tr("تصویر شعر", "Verse card"), 18, bold = true, mod = Modifier.weight(1f))
                    TextButton({ select = true }) {
                        Label(
                            if (all) tr("کل شعر", "Whole poem")
                            else num(chosen.size) + tr(" بیت", " verses"),
                            14,
                            cs.primary,
                        )
                    }
                }
                Box(
                    Modifier.weight(1f)
                        .widthIn(max = 580.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(cs.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    preview?.let { bitmap ->
                        Image(
                            bitmap.asImageBitmap(),
                            tr("پیش‌نمایش", "Preview"),
                            Modifier.padding(8.dp)
                                .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val a = Design.decode(style)
                                        set(
                                            a.copy(
                                                dx =
                                                    (a.dx + pan.x / size.width * 2).coerceIn(
                                                        -.48f,
                                                        .48f,
                                                    ),
                                                dy =
                                                    (a.dy + pan.y / size.height * 1.6f).coerceIn(
                                                        -.48f,
                                                        .48f,
                                                    ),
                                                scale = (a.scale * zoom).coerceIn(.55f, 1.55f),
                                            )
                                        )
                                    }
                                },
                        )
                    } ?: CircularProgressIndicator()
                }
                if (pageCount > 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ current-- }, enabled = current > 0) {
                            Icon(
                                if (settings.en) Icons.Outlined.ChevronLeft
                                else Icons.Outlined.ChevronRight,
                                tr("قبلی", "Previous"),
                            )
                        }
                        Label(num(current + 1) + " / " + num(pageCount), 14)
                        IconButton({ current++ }, enabled = current < pageCount - 1) {
                            Icon(
                                if (settings.en) Icons.Outlined.ChevronRight
                                else Icons.Outlined.ChevronLeft,
                                tr("بعدی", "Next"),
                            )
                        }
                        if (pageCount <= 24) {
                            Checkbox(multi, { multi = it })
                            Label(tr("همهٔ صفحات", "All pages"), 13)
                        } else LaunchedEffect(pageCount) { multi = false }
                    }
                val formats =
                    if (d.mode == 3) listOf("PNG", "SVG", "PDF")
                    else listOf("PNG", "JPG", "SVG", "PDF")
                ChoiceRow(formats, formats.indexOf(d.ext().uppercase())) { i ->
                    val f = formats[i]
                    set(
                        d.copy(
                            jpeg = f == "JPG",
                            document =
                                when (f) {
                                    "SVG" -> 1
                                    "PDF" -> 2
                                    else -> 0
                                },
                        )
                    )
                }
                ChoiceRow(
                    if (settings.en) listOf("Design", "Font", "Background", "Size", "Saved")
                    else listOf("طرح", "قلم", "زمینه", "ابعاد", "ذخیره‌ها"),
                    tab,
                ) {
                    tab = it
                }
                key(tab) {
                    Column(
                        Modifier.weight(.82f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (tab) {
                            0 -> {
                                if (canFal) {
                                    Toggle(
                                        tr(
                                            "غزل و تفسیر در یک تصویر",
                                            "Ghazal and interpretation on one card",
                                        ),
                                        isFal,
                                    ) {
                                        if (it) all = true
                                        current = 0
                                        set(d.copy(fortune = it))
                                    }
                                    FortunePresets(d) { preset ->
                                        all = true
                                        current = 0
                                        set(
                                            preset.copy(
                                                document = d.document,
                                                jpeg = d.jpeg,
                                                signature = d.signature,
                                            )
                                        )
                                    }
                                }
                                Label(tr("قالب‌های آماده", "Presets"), 14, bold = true)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(palettes) { i, colors ->
                                        val gradient =
                                            colors.take(2).map {
                                                Color(android.graphics.Color.parseColor(it))
                                            }
                                        Box(
                                            Modifier.size(76.dp, 84.dp)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(Brush.linearGradient(gradient))
                                                .clickable {
                                                    set(
                                                        d.copy(
                                                            bg = colors[0],
                                                            end = colors[1],
                                                            ink = colors[2],
                                                            mode = 1,
                                                            paper = null,
                                                            frame = i % 3 != 1,
                                                            font = if (i % 3 == 1) 2 else 0,
                                                        )
                                                    )
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Label(
                                                "شعر",
                                                21,
                                                Color(android.graphics.Color.parseColor(colors[2])),
                                                font = if (i % 3 == 1) Nastaliq else Naskh,
                                            )
                                        }
                                    }
                                }
                                Label(
                                    tr(
                                        "متن را بکشید یا با دو انگشت تغییر اندازه دهید.",
                                        "Drag the text or pinch to resize.",
                                    ),
                                    13,
                                    cs.onSurfaceVariant,
                                )
                                Toggle(tr("قاب", "Frame"), d.frame) { set(d.copy(frame = it)) }
                                Toggle(tr("نام شاعر", "Author"), d.author) {
                                    set(d.copy(author = it))
                                }
                                OutlinedTextField(
                                    d.signature,
                                    { set(d.copy(signature = it.take(36))) },
                                    Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Label(tr("امضای دلخواه", "Signature"), 14) },
                                )
                                TextButton({ set(d.copy(dx = 0f, dy = 0f, scale = 1f)) }) {
                                    Label(tr("بازنشانی موقعیت", "Recenter"), color = cs.primary)
                                }
                            }
                            1 -> {
                                ChoiceRow(listOf("نسخ", "وزیرمتن", "نستعلیق"), d.font) {
                                    set(d.copy(font = it))
                                }
                                Hex(tr("رنگ قلم", "Text color"), d.ink) { set(d.copy(ink = it)) }
                                Tune(tr("اندازهٔ قلم", "Size"), d.scale, .55f..1.55f) {
                                    set(d.copy(scale = it))
                                }
                                Tune(tr("فاصلهٔ خطوط", "Line spacing"), d.spacing, 1f..1.8f) {
                                    set(d.copy(spacing = it))
                                }
                                Tune(tr("فاصلهٔ بیت‌ها", "Verse spacing"), d.gap, 0f..2f) {
                                    set(d.copy(gap = it))
                                }
                                if (!isFal)
                                    ChoiceRow(
                                        if (settings.en) listOf("Center", "Right", "Left")
                                        else listOf("وسط", "راست", "چپ"),
                                        d.align,
                                    ) {
                                        set(d.copy(align = it))
                                    }
                                Toggle(tr("سایه", "Shadow"), d.shadow) { set(d.copy(shadow = it)) }
                                Toggle(tr("ضخیم", "Bold"), d.bold) { set(d.copy(bold = it)) }
                            }
                            2 -> {
                                ChoiceRow(
                                    if (settings.en) listOf("Solid", "Gradient", "Photo", "Clear")
                                    else listOf("تک‌رنگ", "گرادیان", "عکس", "شفاف"),
                                    if (d.paper == null) d.mode else -1,
                                ) {
                                    if (it == 2) open.launch(arrayOf("image/*"))
                                    else
                                        set(
                                            d.copy(
                                                mode = it,
                                                paper = null,
                                                jpeg = it != 3 && d.jpeg,
                                            )
                                        )
                                }
                                if (d.mode != 3)
                                    Hex(tr("رنگ زمینه", "Background"), d.bg) {
                                        set(d.copy(bg = it))
                                    }
                                if (d.mode == 1) {
                                    Hex(tr("رنگ دوم", "Second color"), d.end) {
                                        set(d.copy(end = it))
                                    }
                                    Tune(tr("زاویه", "Angle"), d.angle, 0f..360f) {
                                        set(d.copy(angle = it))
                                    }
                                }
                                if (d.mode == 2)
                                    Tune(tr("شدت پوشش رنگی", "Overlay"), d.tint, 0f..1f) {
                                        set(d.copy(tint = it))
                                    }
                            }
                            3 -> {
                                ChoiceRow(
                                    listOf("1:1", "4:5", "9:16", "16:9", "3:4", "4:3"),
                                    dimensions.indexOf(d.width to d.height),
                                ) {
                                    set(
                                        d.copy(
                                            width = dimensions[it].first,
                                            height = dimensions[it].second,
                                        )
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Label(
                                        d.width.toString() + " × " + d.height + " px",
                                        15,
                                        mod = Modifier.weight(1f),
                                    )
                                    OutlinedButton({ custom = true }) {
                                        Label(tr("ابعاد دلخواه", "Custom size"))
                                    }
                                }
                            }
                            4 -> {
                                var revision by remember { mutableIntStateOf(0) }
                                Label(
                                    tr(
                                        "ذخیرهٔ طرح برای شعرهای دیگر",
                                        "Remember this style for other poems",
                                    ),
                                    14,
                                )
                                repeat(4) { i ->
                                    val saved =
                                        remember(revision, i) {
                                            prefs.getString("template$i", null)
                                        }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier.size(28.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (saved != null)
                                                        Color(
                                                            android.graphics.Color.parseColor(
                                                                Design.decode(saved).bg
                                                            )
                                                        )
                                                    else cs.surfaceVariant
                                                )
                                        )
                                        Label(
                                            tr("  طرح ", "  Style ") + num(i + 1),
                                            14,
                                            mod = Modifier.weight(1f),
                                        )
                                        if (saved != null)
                                            TextButton({ style = saved }) {
                                                Label(tr("اعمال", "Apply"), 14, cs.primary)
                                            }
                                        OutlinedButton({
                                            prefs.edit().putString("template$i", style).apply()
                                            revision++
                                            toast(tr("طرح ذخیره شد", "Style saved"))
                                        }) {
                                            Label(
                                                if (saved != null) tr("جایگزینی", "Replace")
                                                else tr("ذخیره", "Save"),
                                                14,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val ok = card != null && !exporting && (d.mode != 2 || background != null)
                    Button({ export(true) }, Modifier.weight(1f), enabled = ok) {
                        Icon(Icons.Outlined.Share, null)
                        Spacer(Modifier.width(6.dp))
                        Label(tr("اشتراک‌گذاری", "Share"), 14, cs.onPrimary)
                    }
                    OutlinedButton(
                        {
                            if (Build.VERSION.SDK_INT >= 29 && d.document == 0) export(false)
                            else saveAs.launch("PersianPoem-" + (current + 1) + "." + d.ext())
                        },
                        Modifier.weight(1f),
                        enabled = ok,
                    ) {
                        Icon(Icons.Outlined.Download, null)
                        Spacer(Modifier.width(6.dp))
                        Label(tr("ذخیره", "Save"), 14, cs.primary)
                    }
                }
            }
            if (exporting)
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(.45f)).clickable {},
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
        }
    }
    if (select) {
        val marked = remember {
            mutableStateListOf<Int>().apply { if (!all) addAll(chosen.toList()) }
        }
        AlertDialog(
            { select = false },
            title = { Label(tr("انتخاب ابیات", "Choose verses"), 18, bold = true) },
            text = {
                LazyColumn(Modifier.heightIn(max = 430.dp)) {
                    itemsIndexed(p.verses) { i, v ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (!marked.remove(i)) marked.add(i)
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(i in marked, null)
                            Label(v, 16, mod = Modifier.padding(8.dp), lines = 3, font = Naskh)
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(
                    {
                        if (marked.isNotEmpty()) {
                            chosen = marked.toIntArray()
                            all = false
                            current = 0
                            select = false
                        }
                    },
                    enabled = marked.isNotEmpty(),
                ) {
                    Label(tr("اعمال", "Apply") + " (" + num(marked.size) + ")", color = cs.primary)
                }
            },
            dismissButton = {
                TextButton({
                    all = true
                    current = 0
                    select = false
                }) {
                    Label(tr("کل شعر", "Whole poem"))
                }
            },
        )
    }
    if (custom) {
        var w by remember { mutableStateOf(d.width.toString()) }
        var h by remember { mutableStateOf(d.height.toString()) }
        val x = w.toIntOrNull() ?: 0
        val y = h.toIntOrNull() ?: 0
        val valid = x in 320..2560 && y in 320..2560 && x <= 3 * y && y <= 3 * x
        AlertDialog(
            { custom = false },
            title = { Label(tr("ابعاد دلخواه", "Custom size"), 18, bold = true) },
            text = {
                Column {
                    OutlinedTextField(
                        w,
                        { w = it.take(4) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Label(tr("عرض", "Width")) },
                    )
                    OutlinedTextField(
                        h,
                        { h = it.take(4) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Label(tr("ارتفاع", "Height")) },
                    )
                    Label(
                        tr(
                            "۳۲۰ تا ۲۵۶۰ پیکسل، حداکثر نسبت ۳ به ۱",
                            "320–2560 px, maximum ratio 3:1",
                        ),
                        13,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    {
                        set(d.copy(width = x, height = y))
                        custom = false
                    },
                    enabled = valid,
                ) {
                    Label(tr("اعمال", "Apply"))
                }
            },
        )
    }
}
