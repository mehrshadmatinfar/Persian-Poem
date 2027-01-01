package com.mehrshadmatinfar.persianpoem

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.random.Random

internal enum class DailyMethod {
    Rotation,
    EqualPoets,
    ByVolume,
}

internal data class DailySelection(
    val keys: Set<String> = emptySet(),
    val method: DailyMethod = DailyMethod.Rotation,
) {
    fun save(prefs: SharedPreferences) {
        prefs
            .edit()
            .putString("poets", keys.sorted().joinToString("|"))
            .putString("method", method.name)
            .apply()
    }

    companion object {
        fun read(prefs: SharedPreferences) =
            DailySelection(
                prefs
                    .getString("poets", "")
                    .orEmpty()
                    .split('|')
                    .filter { it.isNotBlank() }
                    .toSet(),
                DailyMethod.entries.find { it.name == prefs.getString("method", null) }
                    ?: DailyMethod.Rotation,
            )
    }
}

fun Library.daily(date: LocalDate = LocalDate.now()): Poem {
    val selection = DailySelection.read(Daily.prefs(ctx))
    val pool =
        poets
            .filter {
                (selection.keys.isEmpty() || it.key in selection.keys) &&
                    installed(it) &&
                    count(it) > 0
            }
            .ifEmpty { poets.filter { it.bundled } }
    // Use catalog order and a date seed so independent widget and alert processes agree.
    val epoch = date.toEpochDay()
    val random = Random(epoch)
    val poet =
        when (selection.method) {
            DailyMethod.Rotation -> pool[epoch.mod(pool.size)]
            DailyMethod.EqualPoets -> pool.random(random)
            DailyMethod.ByVolume -> {
                var ticket = random.nextLong(pool.sumOf { count(it).toLong() })
                pool.first {
                    ticket -= count(it)
                    ticket < 0
                }
            }
        }
    val total = count(poet)
    val start = random.nextInt(total)
    val first = at(poet, start + 1)
    // Skip prose and headings when a short opening couplet is available.
    repeat(minOf(total, 12)) { i ->
        val poem = if (i == 0) first else at(poet, (start + i) % total + 1)
        val verse = poem.verses.first()
        if (verse.length in 16..104 && '\n' in verse) return poem
    }
    return first
}

@Composable
internal fun ReaderModel.DailyChoices() {
    val choice = dailySelection
    val selected = installed.filter { it.key in choice.keys }
    var editing by rememberSaveable { mutableStateOf(false) }
    val names =
        when {
            choice.keys.isEmpty() -> tr("همهٔ شاعران روی گوشی", "All installed poets")
            selected.isEmpty() ->
                tr(
                    "تا نصب دوباره، از شاعران پیش‌فرض انتخاب می‌شود.",
                    "Using bundled poets until the selection is installed again.",
                )
            else -> selected.joinToString("، ") { it.name }
        }
    Column(
        Modifier.fillMaxWidth().clip(soft).background(cs.surfaceContainer).padding(bottom = 16.dp)
    ) {
        RowButton(tr("شاعران بیت روز", "Daily poets"), names, Icons.Outlined.PeopleOutline) {
            editing = true
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            HorizontalDivider(Modifier.padding(bottom = 12.dp))
            Label(tr("شیوهٔ انتخاب", "Selection method"), bold = true)
            ChoiceRow(
                listOf(
                    tr("نوبتی", "Rotation"),
                    tr("شانس برابر", "Equal odds"),
                    tr("بر پایهٔ تعداد آثار", "By volume"),
                ),
                choice.method.ordinal,
            ) {
                chooseDaily(choice.copy(method = DailyMethod.entries[it]))
            }
            Label(
                when (choice.method) {
                    DailyMethod.Rotation ->
                        tr(
                            "هر روز نوبت یکی از شاعران است و شعری از او به‌تصادف انتخاب می‌شود.",
                            "Poets take turns, with a random poem from each.",
                        )
                    DailyMethod.EqualPoets ->
                        tr(
                            "هر شاعر شانس یکسانی دارد و ممکن است چند روز پیاپی انتخاب شود.",
                            "Each poet has the same chance, including on consecutive days.",
                        )
                    DailyMethod.ByVolume ->
                        tr(
                            "شاعری که آثار بیشتری روی گوشی دارد، شانس بیشتری دارد.",
                            "Poets with more works on this device are more likely to appear.",
                        )
                },
                13,
                cs.onSurfaceVariant,
            )
            Label(
                tr(
                    "بیت روز در خانه، ویجت و اعلان روزانه یکسان است.",
                    "Home, the widget and the daily alert share the same verse.",
                ),
                13,
                cs.onSurfaceVariant,
            )
        }
    }
    if (editing) {
        var all by rememberSaveable { mutableStateOf(choice.keys.isEmpty()) }
        var keys by rememberSaveable { mutableStateOf(ArrayList(choice.keys)) }
        var query by rememberSaveable { mutableStateOf("") }
        val matches = installed.filter { normal(it.name + it.full).contains(normal(query)) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Label(tr("شاعران بیت روز", "Daily poets"), 18, bold = true) },
            text = {
                Column {
                    Toggle(tr("همه، شامل آثار تازه", "All, including new poets"), all) {
                        all = it
                        keys = arrayListOf()
                    }
                    if (installed.size > 8)
                        Field(query, tr("جست‌وجوی شاعر", "Find a poet")) { query = it }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        if (matches.isEmpty()) item { Empty(tr("شاعری پیدا نشد", "No poet found")) }
                        items(matches, key = { it.key }) { poet ->
                            val checked = all || poet.key in keys
                            Row(
                                Modifier.fillMaxWidth()
                                    .toggleable(checked, role = Role.Checkbox) { add ->
                                        val before = if (all) installed.map { it.key } else keys
                                        keys =
                                            ArrayList(
                                                if (add) before + poet.key else before - poet.key
                                            )
                                        all = false
                                    }
                                    .heightIn(min = 50.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked, null)
                                Label(poet.name, mod = Modifier.padding(horizontal = 12.dp), lines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    {
                        chooseDaily(choice.copy(keys = if (all) emptySet() else keys.toSet()))
                        editing = false
                    },
                    enabled = all || installed.any { it.key in keys },
                ) {
                    Label(tr("ذخیره", "Save"), color = cs.primary)
                }
            },
            dismissButton = { TextButton({ editing = false }) { Label(tr("انصراف", "Cancel")) } },
        )
    }
}
