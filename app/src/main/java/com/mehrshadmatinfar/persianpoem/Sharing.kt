package com.mehrshadmatinfar.persianpoem

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

fun textOf(p: Poem, verse: Int?, name: String?) = buildString {
    append(if (verse == null) p.body else p.verses[verse])
    if (!name.isNullOrBlank()) append("\n\n— ").append(name)
}

@Composable
fun ReaderModel.TextSharing(poem: Poem, selection: Int, close: () -> Unit) {
    val c = LocalContext.current
    var whole by remember { mutableStateOf(selection < 0) }
    var author by remember { mutableStateOf(true) }
    var number by remember { mutableIntStateOf(selection.coerceAtLeast(0)) }
    val text =
        textOf(
            poem,
            if (whole) null else number,
            if (author) library.byKey.getValue(poem.key).name else null,
        )
    AlertDialog(
        onDismissRequest = close,
        title = { Label(tr("اشتراک متن", "Share text"), 19, bold = true) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChoiceRow(
                    listOf(tr("کل شعر", "Whole poem"), tr("همین بیت", "One verse")),
                    if (whole) 0 else 1,
                ) {
                    whole = it == 0
                }
                if (!whole)
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        TextButton({ number-- }, enabled = number > 0) { Text(tr("قبلی", "Prev")) }
                        Label(tr("بیت ", "Verse ") + num(number + 1))
                        TextButton({ number++ }, enabled = number < poem.verses.lastIndex) {
                            Text(tr("بعدی", "Next"))
                        }
                    }
                Toggle(tr("افزودن نام شاعر", "Include poet"), author) { author = it }
                Surface(shape = soft, color = cs.surface) {
                    Label(
                        text.take(1200) + if (text.length > 1200) "…" else "",
                        17,
                        font = Naskh,
                        mod = Modifier.padding(14.dp),
                        lines = 9,
                    )
                }
            }
        },
        confirmButton = {
            Button({
                runCatching {
                        val send =
                            Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, text)
                        c.startActivity(Intent.createChooser(send, tr("اشتراک متن", "Share text")))
                        close()
                    }
                    .onFailure { toast(tr("ارسال متن ممکن نشد.", "Unable to share this text.")) }
            }) {
                Label(tr("ارسال", "Share"), color = cs.onPrimary)
            }
        },
        dismissButton = { TextButton(close) { Label(tr("انصراف", "Cancel")) } },
    )
}
