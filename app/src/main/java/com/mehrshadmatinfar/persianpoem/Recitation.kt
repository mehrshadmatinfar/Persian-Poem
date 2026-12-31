package com.mehrshadmatinfar.persianpoem

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

// Keep utterances short enough for local engines to start playback promptly.
internal fun speechParts(text: String, limit: Int): Sequence<String> = sequence {
    require(limit >= 2)
    for (line in text.lineSequence()) {
        val trimmed = line.trim()
        var start = 0
        while (start < trimmed.length) {
            var end = minOf(start + limit, trimmed.length)
            if (end < trimmed.length) {
                val space = trimmed.lastIndexOf(' ', end)
                if (space > start) end = space else if (trimmed[end - 1].isHighSurrogate()) end--
            }
            trimmed.substring(start, end).trim().takeIf { it.isNotBlank() }?.let { yield(it) }
            start = end
            while (start < trimmed.length && trimmed[start].isWhitespace()) start++
        }
    }
}

internal fun persianVoice(voices: Collection<Voice>): Voice? =
    voices
        .filter {
            it.locale.language in setOf("fa", "fas", "per") &&
                !it.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }
        .maxByOrNull { it.quality }

private class Recitation(private val context: Context) {
    var playing by mutableStateOf(false)
        private set

    var unavailable by mutableStateOf(false)
    private var engine: TextToSpeech? = null
    private val main = Handler(Looper.getMainLooper())
    private var session = 0
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    private val focus =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ if (it < 0) stop() }, main)
            .build()

    fun stop() {
        session++
        if (!playing) return
        playing = false
        engine?.stop()
        engine?.shutdown()
        engine = null
        audio.abandonAudioFocusRequest(focus)
    }

    private fun failed() {
        stop()
        unavailable = true
    }

    fun play(text: String) {
        val id = ++session
        playing = true
        // Some devices invoke onInit before the constructor returns.
        engine =
            TextToSpeech(context) { status ->
                main.post {
                    if (session != id) return@post
                    val tts = engine ?: return@post failed()
                    val voice =
                        if (status == TextToSpeech.SUCCESS) persianVoice(tts.voices.orEmpty())
                        else null
                    if (
                        voice == null ||
                            tts.setVoice(voice) != TextToSpeech.SUCCESS ||
                            audio.requestAudioFocus(focus) !=
                                AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    ) {
                        failed()
                        return@post
                    }
                    tts.setAudioAttributes(attributes)
                    tts.setSpeechRate(.9f)
                    val parts =
                        speechParts(text, minOf(320, TextToSpeech.getMaxSpeechInputLength()))
                            .iterator()
                    var part = 0
                    fun next() {
                        if (session != id) return
                        if (!parts.hasNext()) return stop()
                        val result =
                            tts.speak(parts.next(), TextToSpeech.QUEUE_ADD, null, "$id-${part++}")
                        if (result == TextToSpeech.ERROR) failed()
                    }
                    tts.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String) = Unit

                            override fun onDone(utteranceId: String) {
                                main.post { next() }
                            }

                            @Deprecated("Required by UtteranceProgressListener")
                            override fun onError(utteranceId: String) {
                                main.post { if (session == id) failed() }
                            }
                        }
                    )
                    next()
                }
            }
    }
}

@Composable
internal fun ReaderModel.RecitationAction(poem: Poem, selected: Int) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val speech = remember(poem.ref) { Recitation(context.applicationContext) }
    DisposableEffect(lifecycle, speech) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) speech.stop()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            speech.stop()
        }
    }
    LaunchedEffect(page) { if (page.key != poem.ref) speech.stop() }
    val playing = speech.playing
    val title =
        when {
            playing -> tr("توقف خوانش", "Stop reading")
            selected >= 0 -> tr("خوانش بیت", "Read verse aloud")
            else -> tr("خوانش شعر", "Read poem aloud")
        }
    Action(
        if (playing) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
        title,
    ) {
        if (playing) speech.stop() else speech.play(poem.verses.getOrNull(selected) ?: poem.body)
    }
    if (speech.unavailable) {
        fun open(intent: Intent) {
            speech.unavailable = false
            runCatching { context.startActivity(intent) }
                .onFailure {
                    toast(
                        tr(
                            "تنظیمات تبدیل متن به گفتار را در گوشی باز کنید.",
                            "Open text-to-speech in device settings.",
                        )
                    )
                }
        }
        AlertDialog(
            onDismissRequest = { speech.unavailable = false },
            title = { Label(tr("خوانش فارسی", "Persian narration"), 18, bold = true) },
            text = {
                Column {
                    Label(
                        tr(
                            "پخش صدا ممکن نشد. در تنظیمات تبدیل متن به گفتار اندروید، یک موتور با صدای فارسی آفلاین انتخاب کنید. اگر صدای فارسی ندارید، موتور Sherpa-ONNX با مدل فارسی گنجی ادبی یکی از گزینه‌هاست.",
                            "Playback failed. Select an engine with an offline Persian voice in Android text-to-speech settings. Sherpa-ONNX with the Persian Ganji Adabi voice is one option.",
                        )
                    )
                    TextButton({
                        open(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(
                                    "https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html"
                                ),
                            )
                        )
                    }) {
                        Label(tr("راهنمای موتور گفتار", "Speech engine guide"), 14, cs.primary)
                    }
                }
            },
            confirmButton = {
                TextButton({ open(Intent("com.android.settings.TTS_SETTINGS")) }) {
                    Label(tr("تنظیمات گفتار", "Speech settings"), color = cs.primary)
                }
            },
            dismissButton = {
                TextButton({ speech.unavailable = false }) { Label(tr("بستن", "Close")) }
            },
        )
    }
}
