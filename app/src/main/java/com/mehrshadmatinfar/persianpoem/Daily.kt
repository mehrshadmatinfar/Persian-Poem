package com.mehrshadmatinfar.persianpoem

import android.Manifest
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import android.view.LayoutInflater
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.time.*
import java.util.Locale
import kotlinx.coroutines.*

fun Library.daily(date: LocalDate = LocalDate.now()): Poem {
    val today = date.toEpochDay().let { if (it < 0) -it else it }
    val p = poets[(today % 5).toInt()]
    val n = count(p)
    val start = ((today * 757 + 31) % n).toInt()
    // Keep long prose and section headings out of the small widget.
    repeat(12) { i ->
        val v = at(p, 1 + (start + i) % n)
        if (v.verses.first().length in 16..104 && '\n' in v.verses.first()) return v
    }
    return at(p, 1 + start)
}

object Daily {
    const val OPEN = "persianpoem.open"
    const val NOTIFY = "persianpoem.notify"
    const val RANDOM = "persianpoem.random."

    fun slots(c: Context) =
        prefs(c)
            .getString("times", "720")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 0..1439 }
            .distinct()
            .sorted()
            .take(24)

    fun random(c: Context, library: Library): Poem {
        val p = prefs(c)
        val recent = p.getString("recentRandom", "").orEmpty().split("|").take(30)
        val installed = library.poets.filter(library::installed)
        val today = library.daily().ref
        repeat(36) {
            val author = installed.random()
            val item = library.at(author, (1..library.count(author)).random())
            if (item.ref !in recent && item.ref != today && item.verses.first().length in 12..175) {
                p.edit()
                    .putString(
                        "recentRandom",
                        (listOf(item.ref) + recent).take(30).joinToString("|"),
                    )
                    .apply()
                return item
            }
        }
        return library.daily(LocalDate.now().plusDays((1L..6000L).random()))
    }

    const val UPDATE = "persianpoem.update"
    const val NEXT = "persianpoem.next"
    const val CHANNEL = "verse_day"

    fun prefs(c: Context) = c.getSharedPreferences("daily", Context.MODE_PRIVATE)

    private fun alarm(c: Context) = c.getSystemService(AlarmManager::class.java)

    fun exact(c: Context) = Build.VERSION.SDK_INT < 31 || alarm(c).canScheduleExactAlarms()

    fun allowed(c: Context) =
        Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    fun next(now: ZonedDateTime, min: Int): ZonedDateTime {
        val time = LocalTime.of(min / 60, min % 60)
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today.isAfter(now)) today
        else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    fun intent(c: Context, action: String) =
        PendingIntent.getBroadcast(
            c,
            0,
            Intent(c, DailyReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun open(c: Context, ref: String, request: Int): PendingIntent =
        PendingIntent.getActivity(
            c,
            request,
            Intent(c, MainActivity::class.java)
                .setAction(OPEN)
                .putExtra("poem", ref)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun widgetIds(c: Context) =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, VerseWidget::class.java))

    fun schedule(c: Context, widgetOnly: Boolean = false) {
        val am = alarm(c)
        val prefs = prefs(c)
        val notice = intent(c, NOTIFY)
        val widget = intent(c, UPDATE)
        val now = ZonedDateTime.now()
        if (widgetIds(c).isNotEmpty())
            am.set(AlarmManager.RTC, next(now, 0).toInstant().toEpochMilli(), widget)
        else am.cancel(widget)
        if (widgetOnly) return
        val state = c.getSharedPreferences("scheduled", Context.MODE_PRIVATE)
        val previous = state.getStringSet("alarms", emptySet()).orEmpty()
        val times =
            if (allowed(c) && prefs.getBoolean("randomEnabled", false)) slots(c) else emptyList()
        val active = times.map { it.toString() }.toSet()
        (previous - active).forEach { am.cancel(intent(c, RANDOM + it)) }
        state.edit().putStringSet("alarms", active).apply()
        if (prefs.getBoolean("enabled", false) && allowed(c))
            arm(c, notice, prefs.getInt("minute", 540))
        else am.cancel(notice)
        for (min in times) arm(c, intent(c, RANDOM + min), min)
    }

    private fun arm(c: Context, notice: PendingIntent, minute: Int) {
        val am = alarm(c)
        val whenMs = next(ZonedDateTime.now(), minute).toInstant().toEpochMilli()
        if (exact(c))
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, notice)
                return
            } catch (_: SecurityException) {}
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, notice)
    }

    fun notify(c: Context, poem: Poem, name: String, slot: Int? = null) {
        val channel = if (slot == null) CHANNEL else "random_poem"
        val id = if (slot == null) 38 else 1000 + slot
        if (!allowed(c)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                channel,
                if (slot == null) "شعر روز · Daily poem" else "شعر تصادفی · Random poem",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        )
        val text = poem.verses.first().take(350)
        val note =
            Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_daily)
                .setContentTitle((if (slot == null) "شعر روز" else "شعر تصادفی") + "  ·  " + name)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(poem.body.take(1200)))
                .setContentIntent(open(c, poem.ref, id))
                .setAutoCancel(true)
                .build()
        nm.notify(id, note)
    }

    fun display(c: Context, v: Poem, name: String, random: Boolean = false) {
        val view = RemoteViews(c.packageName, R.layout.poem_widget)
        view.setTextViewText(
            R.id.widget_title,
            (if (random) "بیت تصادفی" else "بیت روز") + "  ·  " + name,
        )
        view.setTextViewText(R.id.widget_verse, v.verses.first().take(260))
        view.setOnClickPendingIntent(R.id.widget_root, open(c, v.ref, 1))
        view.setOnClickPendingIntent(R.id.next_verse, intent(c, NEXT))
        AppWidgetManager.getInstance(c).updateAppWidget(widgetIds(c), view)
    }

    fun handle(c: Context, action: String?, receiver: BroadcastReceiver) {
        val slot = action?.takeIf { it.startsWith(RANDOM) }?.removePrefix(RANDOM)?.toIntOrNull()
        val send =
            when {
                slot != null -> prefs(c).getBoolean("randomEnabled", false) && slot in slots(c)
                action == NOTIFY -> prefs(c).getBoolean("enabled", false)
                else -> false
            }
        if (action == NOTIFY || slot != null) {
            if (!send || !allowed(c)) return
            arm(c, intent(c, requireNotNull(action)), slot ?: prefs(c).getInt("minute", 540))
        } else schedule(c, widgetOnly = action == NEXT || action == UPDATE)
        if (!send && widgetIds(c).isEmpty()) return
        val pending = receiver.goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val library = Library(c)
                library.initialize(false)
                val v =
                    if (slot != null) random(c, library)
                    else if (action == NEXT)
                        library.daily(LocalDate.now().plusDays((1L..6000L).random()))
                    else library.daily()
                val name = library.byKey.getValue(v.key).name
                if (send) notify(c, v, name, slot)
                if (slot == null && widgetIds(c).isNotEmpty()) display(c, v, name, action == NEXT)
            } catch (_: Exception) {
                /* Storage can be unavailable during boot. Future alarms stay scheduled. */
            } finally {
                pending?.finish()
            }
        }
    }
}

class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Daily.handle(context, intent.action, this)
    }
}

class VerseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Daily.handle(context, Daily.UPDATE, this)
    }

    override fun onDisabled(context: Context) {
        Daily.schedule(context, widgetOnly = true)
    }
}

@Composable
fun ReaderModel.DailySettings() {
    val c = LocalContext.current
    val prefs = Daily.prefs(c)
    var minute by remember { mutableIntStateOf(prefs.getInt("minute", 540)) }
    var enabled by remember {
        mutableStateOf(prefs.getBoolean("enabled", false) && Daily.allowed(c))
    }
    var randomOn by remember {
        mutableStateOf(prefs.getBoolean("randomEnabled", false) && Daily.allowed(c))
    }
    var times by remember { mutableStateOf(Daily.slots(c)) }
    var askingRandom by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    fun saveRandom(on: Boolean) {
        randomOn = on && times.isNotEmpty()
        prefs
            .edit()
            .putBoolean("randomEnabled", randomOn)
            .putString("times", times.joinToString(","))
            .apply()
        Daily.schedule(c)
    }
    fun editTime(min: Int?) {
        val initial = min ?: ((times.lastOrNull() ?: 480) + 120) % 1440
        TimePickerDialog(
                c,
                { _, h, m ->
                    val n = h * 60 + m
                    if (n in times && min != n)
                        toast(tr("این ساعت قبلاً اضافه شده است", "Time already added"))
                    else {
                        times = (times.filter { it != min } + n).distinct().sorted()
                        saveRandom(randomOn)
                    }
                },
                initial / 60,
                initial % 60,
                true,
            )
            .show()
    }
    var exact by remember { mutableStateOf(Daily.exact(c)) }
    fun enable(on: Boolean) {
        enabled = on
        prefs.edit().putBoolean("enabled", on).putInt("minute", minute).apply()
        Daily.schedule(c)
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
            if (askingRandom) saveRandom(yes) else enable(yes)
            if (!yes)
                toast(tr("اعلان در تنظیمات گوشی مجاز نیست.", "Notification permission is off."))
        }
    val alarms =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            exact = Daily.exact(c)
            Daily.schedule(c)
        }
    Column(
        Modifier.fillMaxWidth()
            .clip(soft)
            .background(cs.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Toggle(tr("ارسال شعر روز", "Daily poem"), enabled) { on ->
            askingRandom = false
            if (on && !Daily.allowed(c) && Build.VERSION.SDK_INT >= 33)
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else enable(on)
        }
        val time = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({
                TimePickerDialog(
                        c,
                        { _, h, m ->
                            minute = h * 60 + m
                            enable(enabled)
                        },
                        minute / 60,
                        minute % 60,
                        true,
                    )
                    .show()
            }) {
                Label(time, 16, cs.primary, true)
            }
            TextButton(
                { day?.let { Daily.notify(c, it, library.byKey.getValue(it.key).name) } },
                enabled = enabled,
            ) {
                Label(
                    tr("ارسال آزمایشی", "Test alert"),
                    14,
                    if (enabled) cs.primary else cs.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        Toggle(tr("ارسال شعر تصادفی", "Random poems"), randomOn) { on ->
            askingRandom = true
            if (on && times.isEmpty()) times = listOf(720)
            if (on && !Daily.allowed(c) && Build.VERSION.SDK_INT >= 33)
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else saveRandom(on)
        }
        Label(
            tr(
                "هر روز در هر ساعت زیر یک شعر از کتاب‌های روی گوشی انتخاب می‌شود.",
                "Each time below sends a different poem from installed books every day.",
            ),
            13,
            cs.onSurfaceVariant,
        )
        times.forEach { min ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton({ editTime(min) }) {
                    Label(
                        String.format(Locale.US, "%02d:%02d", min / 60, min % 60),
                        16,
                        cs.primary,
                        true,
                    )
                }
                Spacer(Modifier.weight(1f))
                Action(Icons.Outlined.DeleteOutline, tr("حذف ساعت", "Remove time")) {
                    times = times - min
                    saveRandom(randomOn)
                }
            }
        }
        Row {
            if (times.size < 24)
                TextButton({ editTime(null) }) {
                    Label(tr("افزودن ساعت", "Add time"), 14, cs.primary)
                }
            val scope = rememberCoroutineScope()
            if (randomOn)
                TextButton({
                    scope.launch {
                        val poem = withContext(Dispatchers.IO) { Daily.random(c, library) }
                        Daily.notify(c, poem, library.byKey.getValue(poem.key).name, 1440)
                    }
                }) {
                    Label(tr("ارسال آزمایشی", "Test alert"), 14, cs.primary)
                }
        }
        if ((enabled || randomOn) && !exact && Build.VERSION.SDK_INT >= 31) {
            Label(
                tr(
                    "بدون اجازهٔ زمان‌بندی دقیق، اندروید ممکن است اعلان را دیرتر نمایش دهد.",
                    "Android may delay delivery without exact alarm access.",
                ),
                13,
            )
            TextButton({
                runCatching {
                        alarms.launch(
                            Intent(
                                SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + c.packageName),
                            )
                        )
                    }
                    .onFailure {
                        toast(
                            tr(
                                "مجوز را در تنظیمات گوشی فعال کنید",
                                "Enable exact alarms in Settings",
                            )
                        )
                    }
            }) {
                Label(tr("اجازهٔ زمان‌بندی دقیق", "Allow exact alarms"), 14, cs.primary)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        Label(tr("پیش‌نمایش ویجت", "Widget preview"), 16, bold = true)
        AndroidView(
            factory = { ctx -> LayoutInflater.from(ctx).inflate(R.layout.poem_widget, null) },
            modifier = Modifier.fillMaxWidth().height(170.dp).padding(vertical = 8.dp),
            update = { view ->
                day?.let { verse ->
                    view.findViewById<android.widget.TextView>(R.id.widget_title).text =
                        "بیت روز  ·  " + library.byKey.getValue(verse.key).name
                    view.findViewById<android.widget.TextView>(R.id.widget_verse).text =
                        verse.verses.first()
                }
            },
        )
        Label(
            tr(
                "برای افزودن ویجت، صفحهٔ اصلی گوشی را نگه دارید و از بخش ویجت‌ها Persian Poem را انتخاب کنید.",
                "Long-press the home screen and choose Persian Poem under Widgets.",
            ),
            13,
            cs.onSurfaceVariant,
        )
    }
}
