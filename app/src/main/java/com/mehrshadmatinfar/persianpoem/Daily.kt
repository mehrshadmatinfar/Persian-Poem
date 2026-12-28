package com.mehrshadmatinfar.persianpoem

import android.Manifest
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
        if (!prefs.getBoolean("enabled", false) || !allowed(c)) {
            am.cancel(notice)
            return
        }
        val whenMs = next(now, prefs.getInt("minute", 540)).toInstant().toEpochMilli()
        if (exact(c)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, notice)
                return
            } catch (_: SecurityException) {}
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, notice)
    }

    fun notify(c: Context, poem: Poem, name: String) {
        if (!allowed(c)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                "بیت روز · Daily verse",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        )
        val text = poem.verses.first().take(350)
        val note =
            Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_daily)
                .setContentTitle("بیت روز  ·  $name")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(c, poem.ref, 2))
                .setAutoCancel(true)
                .build()
        nm.notify(38, note)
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
        schedule(c, widgetOnly = action == NEXT || action == UPDATE)
        val send = action == NOTIFY && prefs(c).getBoolean("enabled", false)
        if (!send && widgetIds(c).isEmpty()) return
        val pending = receiver.goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val library = Library(c)
                library.initialize(false)
                val v =
                    if (action == NEXT)
                        library.daily(LocalDate.now().plusDays((1L..6000L).random()))
                    else library.daily()
                val name = library.byKey.getValue(v.key).name
                if (send) notify(c, v, name)
                if (widgetIds(c).isNotEmpty()) display(c, v, name, action == NEXT)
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
    var exact by remember { mutableStateOf(Daily.exact(c)) }
    fun enable(on: Boolean) {
        enabled = on
        prefs.edit().putBoolean("enabled", on).putInt("minute", minute).apply()
        Daily.schedule(c)
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
            enable(yes)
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
        Toggle(tr("اعلان بیت روز", "Daily verse notification"), enabled) { on ->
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
        if (enabled && !exact && Build.VERSION.SDK_INT >= 31) {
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
