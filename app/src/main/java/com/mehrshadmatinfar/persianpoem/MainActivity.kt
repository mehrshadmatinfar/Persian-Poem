package com.mehrshadmatinfar.persianpoem

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    val model by
        viewModels<ReaderModel> {
            ViewModelProvider.AndroidViewModelFactory(application)
        }

    private var requested by mutableStateOf<String?>(null)

    private fun receive(i: android.content.Intent) {
        if (i.action == Daily.OPEN) requested = i.getStringExtra("poem")
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onResume() {
        super.onResume()
        model.refreshDay()
        Daily.schedule(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(requested, model.ready) {
                val ref = requested
                if (ref != null && model.ready) {
                    if (
                        ref.matches(Regex("[a-z0-9_-]+:[0-9]+")) &&
                            withContext(Dispatchers.IO) { model.library.poem(ref) } != null
                    ) {
                        model.root(Tab.Home)
                        model.read(ref, 0)
                    }
                    requested = null
                }
            }
            ObserveCivilDate(model)
            val s = model.settings
            val dark = if (s.theme == 0) isSystemInDarkTheme() else s.theme in 2..3
            val palette =
                when {
                    dark ->
                        darkColorScheme(
                            primary = Color(0xff89decb),
                            onPrimary = Color(0xff003830),
                            secondaryContainer = Color(0xff224f46),
                            onSecondaryContainer = Color(0xffb6f3de),
                            background = if (s.theme == 3) Color.Black else Color(0xff101b19),
                            surface = if (s.theme == 3) Color.Black else Color(0xff101b19),
                            surfaceContainer = Color(0xff192a26),
                            surfaceContainerHigh = Color(0xff223732),
                            surfaceVariant = Color(0xff29403a),
                            onSurface = Color(0xffebf3ec),
                            onSurfaceVariant = Color(0xffabc4b9),
                            onBackground = Color(0xffebf3ec),
                            outlineVariant = Color(0xff354540),
                        )
                    else ->
                        lightColorScheme(
                            primary = Color(0xff08675b),
                            onPrimary = Color.White,
                            secondaryContainer = Color(0xffccece1),
                            onSecondaryContainer = Color(0xff064940),
                            background = if (s.theme == 4) Color(0xfff8edd7) else Color(0xfff7f8f4),
                            surface = if (s.theme == 4) Color(0xfff8edd7) else Color(0xfff7f8f4),
                            surfaceContainer = if (s.theme == 4) Color(0xfffff6e5) else Color.White,
                            surfaceContainerHigh = Color(0xffe3f0e9),
                            surfaceVariant = Color(0xffe3eee8),
                            onSurface = Color(0xff132d29),
                            onBackground = Color(0xff132d29),
                            onSurfaceVariant = Color(0xff536961),
                            outlineVariant = Color(0xffdce6df),
                        )
                }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    val lightBars = !dark && model.page.tab != Tab.Fortune
                    isAppearanceLightNavigationBars = lightBars
                    isAppearanceLightStatusBars = lightBars
                }
                window.decorView.keepScreenOn = s.keep && model.page.tab == Tab.Reader
            }
            MaterialTheme(colorScheme = palette.tinted(s, dark)) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides
                        if (s.en) LayoutDirection.Ltr else LayoutDirection.Rtl,
                    LocalTextStyle provides
                        TextStyle(fontFamily = Vazir, fontSize = 15.sp, lineHeight = 25.sp),
                    LocalReader provides model,
                ) {
                    App(model)
                }
            }
        }
    }
}

val LocalReader = staticCompositionLocalOf<ReaderModel> { error("No reader") }
val Vazir = FontFamily(Font(R.font.vazir))
val Naskh = FontFamily(Font(R.font.naskh))
val Nastaliq = FontFamily(Font(R.font.nastaliq))

fun readerFont(i: Int) =
    when (i) {
        0 -> Naskh
        2 -> Nastaliq
        else -> Vazir
    }

val cs
    @Composable get() = MaterialTheme.colorScheme
val soft = RoundedCornerShape(24.dp)
val gold = Color(0xffffdb92)
val pine = Color(0xff094b43)
val ruby = Color(0xffcb5160)

fun ReaderModel.num(i: Int) =
    if (settings.en) i.toString()
    else i.toString().map { if (it.isDigit()) '۰' + (it - '0') else it }.joinToString("")

@Composable
fun Label(
    t: String,
    size: Int = 15,
    color: Color = cs.onSurface,
    bold: Boolean = false,
    mod: Modifier = Modifier,
    lines: Int = Int.MAX_VALUE,
    center: Boolean = false,
    font: FontFamily = Vazir,
) {
    Text(
        t,
        mod,
        color,
        size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFamily = font,
        lineHeight = (size * if (font == Nastaliq) 2.7f else 1.65f).sp,
        maxLines = lines,
        softWrap = lines != 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
}

@Composable
fun Action(icon: ImageVector, desc: String, tint: Color = cs.primary, click: () -> Unit) {
    IconButton(click) { Icon(icon, desc, tint = tint) }
}

@Composable
fun RowButton(
    title: String,
    info: String = "",
    icon: ImageVector? = null,
    trail: @Composable (() -> Unit)? = null,
    click: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.surfaceContainer)
            .clickable(onClick = click)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let { Icon(it, null, tint = cs.primary) }
        Column(Modifier.weight(1f)) {
            Label(title, 16, bold = true, lines = 2)
            if (info.isNotBlank()) Label(info, 13, cs.onSurfaceVariant, lines = 2)
        }
        if (trail != null) trail()
        else
            Icon(
                if (LocalReader.current.settings.en) Icons.Outlined.ChevronRight
                else Icons.Outlined.ChevronLeft,
                null,
                tint = cs.onSurfaceVariant,
            )
    }
}

@Composable
fun Section(title: String, action: String = "", onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, 18, bold = true, mod = Modifier.weight(1f))
        if (action.isNotEmpty()) TextButton(onClick) { Label(action, 13, cs.primary, true) }
    }
}

@Composable
fun Empty(text: String, icon: ImageVector = Icons.AutoMirrored.Outlined.MenuBook) {
    Column(
        Modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(40.dp), cs.primary)
        Spacer(Modifier.height(14.dp))
        Label(text, 15, cs.onSurfaceVariant, center = true)
    }
}

@Composable
fun Busy() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun Feed(state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state,
        PaddingValues(18.dp, 6.dp, 18.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun ReaderModel.AppHeader(page: Page, t: String, back: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back) Action(Icons.AutoMirrored.Outlined.ArrowBack, tr("بازگشت", "Back")) { back() }
        else Spacer(Modifier.width(8.dp))
        Label(t, if (back) 18 else 23, bold = true, mod = Modifier.weight(1f), lines = 1)
        when (page.tab) {
            Tab.Home,
            Tab.Saved -> SettingsGear()
            Tab.Library ->
                Action(Icons.Outlined.Download, tr("دریافت آثار", "Downloads")) {
                    open(Tab.Downloads)
                }
            Tab.Poet,
            Tab.Book ->
                Action(Icons.Outlined.Search, tr("جست‌وجو", "Search")) {
                    filter = page.key
                    query = ""
                    open(Tab.Search)
                }
            else -> Unit
        }
    }
}

@Composable
fun App(m: ReaderModel) =
    with(m) {
        val p = page
        val tabs = listOf(Tab.Home, Tab.Library, Tab.Fortune, Tab.Search, Tab.Saved)
        val names =
            listOf(
                tr("خانه", "Home"),
                tr("کتابخانه", "Library"),
                tr("فال حافظ", "Hafez"),
                tr("جست‌وجو", "Search"),
                tr("نشان‌ها", "Saved"),
            )
        val icons =
            listOf(
                Icons.Outlined.Home,
                Icons.Outlined.AutoStories,
                Icons.Outlined.AutoAwesome,
                Icons.Outlined.Search,
                Icons.Outlined.Bookmarks,
            )
        val rootPage = stack.size == 1
        BackHandler(!rootPage || p.tab != Tab.Home) { back() }
        fun title(p: Page) =
            when (p.tab) {
                Tab.Home -> "شعر پارسی"
                Tab.Poet -> library.byKey.getValue(p.key).name
                Tab.Book -> p.label
                Tab.Settings -> tr("تنظیمات", "Settings")
                Tab.Credits -> tr("درباره و مجوزها", "About & licenses")
                Tab.Downloads -> tr("دریافت مجموعه‌ها", "Downloads")
                Tab.Reader -> ""
                else -> names[tabs.indexOf(p.tab)]
            }
        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val atDivan = ready && p.tab == Tab.Fortune
        val bar = if (atDivan) Color(0xff15263b) else cs.surfaceContainer
        Scaffold(
            containerColor = if (atDivan) nightBlue else cs.background,
            bottomBar = {
                if (rootPage && ready) {
                    NavigationBar(containerColor = bar, tonalElevation = 0.dp) {
                        tabs.forEachIndexed { i, t ->
                            NavigationBarItem(
                                p.tab == t,
                                { if (p.tab != t) root(t) },
                                icon = { TabIcon(t, icons[i], p.tab == t, settings.motion) },
                                colors =
                                    if (atDivan)
                                        NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.White,
                                            unselectedIconColor = Color(0xffc4d2e7),
                                            indicatorColor = Color(0xff3d5577),
                                        )
                                    else NavigationBarItemDefaults.colors(),
                                label = {
                                    Label(
                                        names[i],
                                        11,
                                        if (atDivan) {
                                            if (t == p.tab) Color.White else Color(0xffc4d2e7)
                                        } else if (t == p.tab) cs.primary else cs.onSurfaceVariant,
                                        t == p.tab,
                                        lines = 1,
                                    )
                                },
                            )
                        }
                    }
                }
            },
        ) { pad ->
            Box(
                Modifier.fillMaxSize().padding(pad).imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                    if (!ready) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Label("شعر پارسی", 25, cs.primary, true)
                                if (failed)
                                    Button({ start() }) {
                                        Label(
                                            tr(
                                                "بررسی فضای آزاد و تلاش دوباره",
                                                "Check storage and retry",
                                            ),
                                            color = cs.onPrimary,
                                        )
                                    }
                                else {
                                    Busy()
                                    Label(
                                        tr("در حال آماده‌سازی کتابخانه…", "Preparing your library…")
                                    )
                                }
                            }
                        }
                    } else {
                        val direction =
                            if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                        AnimatedContent(
                            targetState = p to stack.size,
                            modifier = Modifier.fillMaxSize(),
                            label = "Page",
                            transitionSpec = {
                                if (!settings.motion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val depth = targetState.second - initialState.second
                                    val backward =
                                        depth < 0 ||
                                            (depth == 0 &&
                                                tabs.indexOf(targetState.first.tab) <
                                                    tabs.indexOf(initialState.first.tab))
                                    val sign = if (backward) -direction else direction
                                    val enter =
                                        fadeIn(tween(145, 25)) +
                                            slideInHorizontally(
                                                tween(185, easing = LinearOutSlowInEasing)
                                            ) {
                                                sign * it / if (depth == 0) 22 else 14
                                            }
                                    val exit =
                                        fadeOut(tween(95)) +
                                            slideOutHorizontally(tween(125)) { -sign * it / 32 }
                                    (enter togetherWith exit).using(null)
                                }
                            },
                        ) { (route, depth) ->
                            Column(Modifier.fillMaxSize()) {
                                if (route.tab == Tab.Reader) {
                                    Read(route)
                                } else {
                                    if (route.tab != Tab.Fortune)
                                        AppHeader(route, title(route), depth > 1)
                                    val id = "${route.tab}|${route.key}|${route.label}"
                                    holder.SaveableStateProvider(id) {
                                        when (route.tab) {
                                            Tab.Home -> Home()
                                            Tab.Library,
                                            Tab.Downloads -> Shelves(route.tab == Tab.Downloads)
                                            Tab.Poet -> Author(library.byKey.getValue(route.key))
                                            Tab.Book -> Book(route.key, route.label)
                                            Tab.Reader -> Unit
                                            Tab.Fortune -> Fortune()
                                            Tab.Search -> Search()
                                            Tab.Saved -> Saved()
                                            Tab.Settings -> Options()
                                            Tab.Credits -> Credits()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
