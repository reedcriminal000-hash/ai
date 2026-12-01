package com.jeetan.malara

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

val GVOICES = listOf(
    "Kore" to "Kore: ladki, saaf aur pakki", "Aoede" to "Aoede: ladki, halki aur meethi",
    "Leda" to "Leda: ladki, jawan", "Zephyr" to "Zephyr: ladki, chamakdaar",
    "Puck" to "Puck: ladka, khushmizaaj", "Charon" to "Charon: ladka, samajhdaar",
    "Orus" to "Orus: ladka, pakka", "Fenrir" to "Fenrir: ladka, josheela"
)

fun cleanForSpeech(t: String): String = t
    .replace(Regex("\\n\\nSources:[\\s\\S]*$"), "")
    .replace(Regex("```[\\s\\S]*?```"), " code ")
    .replace(Regex("https?://\\S+"), " link ")
    .replace(Regex("[*#`_>]"), "")
    .replace(Regex("\\s+"), " ").trim()

// chhote tukde, taaki pehli awaaz jaldi shuru ho
fun chunks(t: String): List<String> {
    val out = ArrayList<String>()
    var cur = ""
    val found = Regex("[^.!?।\\n]+[.!?।]*\\s*").findAll(t).map { it.value }.toList()
    (if (found.isEmpty()) listOf(t) else found).forEach { p ->
        if (cur.isNotEmpty() && (cur + p).length > 350) { out.add(cur); cur = "" }
        cur += p
    }
    if (cur.isNotEmpty()) out.add(cur)
    return out.take(5)
}

class Speaker(ctx: Context, private val api: Api, private val keyOf: () -> String) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingPhone: (() -> Unit)? = null
    private var job: Job? = null
    private var track: AudioTrack? = null
    private var ttsOff = false

    init {
        tts = TextToSpeech(ctx) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) { pendingPhone?.invoke(); pendingPhone = null }
        }
    }

    fun phoneVoices(): List<Pair<String, String>> {
        val vs = try { tts?.voices?.toList() } catch (e: Exception) { null } ?: return emptyList()
        fun rank(l: Locale): Int {
            val t = l.toLanguageTag()
            return if (t.startsWith("hi", true)) 0 else if (t.startsWith("en-IN", true)) 1 else if (t.startsWith("en", true)) 2 else 3
        }
        return vs.sortedWith(compareBy({ rank(it.locale) }, { it.name }))
            .map { it.name to (it.name + " (" + it.locale.toLanguageTag() + ")") }
    }

    fun stop() {
        job?.cancel(); job = null
        try { track?.stop() } catch (e: Exception) { }
        try { track?.release() } catch (e: Exception) { }
        track = null
        try { tts?.stop() } catch (e: Exception) { }
    }

    fun speak(scope: CoroutineScope, text: String, voice: String, rate: Float, pitch: Float, toast: (String) -> Unit) {
        stop()
        val clean = cleanForSpeech(text)
        if (clean.isEmpty()) return
        job = scope.launch {
            if (voice.startsWith("g:") && !ttsOff) {
                var played = false
                try {
                    val parts = chunks(clean)
                    val v = voice.substring(2)
                    coroutineScope {
                        var next = async { api.ttsFetch(parts[0], v, keyOf()) }
                        for (i in parts.indices) {
                            val pcm = next.await()
                            if (i + 1 < parts.size) {
                                val j = i + 1
                                next = async { api.ttsFetch(parts[j], v, keyOf()) }
                            }
                            played = true
                            playPcm(pcm, rate)
                        }
                    }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (played) return@launch
                    ttsOff = true
                    toast("Natural awaaz abhi nahi chali, phone ki awaaz use ho rahi hai")
                }
            }
            phoneSpeak(clean, voice, rate, pitch)
        }
    }

    private suspend fun playPcm(pcm: ByteArray, rate: Float) {
        val frames = pcm.size / 2
        if (frames == 0) return
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track = t
        try {
            t.write(pcm, 0, pcm.size)
            try { t.playbackParams = PlaybackParams().setSpeed(rate) } catch (e: Exception) { }
            t.play()
            while (t.playState == AudioTrack.PLAYSTATE_PLAYING && t.playbackHeadPosition < frames) delay(40)
        } finally {
            try { t.stop() } catch (e: Exception) { }
            try { t.release() } catch (e: Exception) { }
            if (track === t) track = null
        }
    }

    private fun phoneSpeak(text: String, voice: String, rate: Float, pitch: Float) {
        val go = {
            val t = tts
            if (t != null) {
                val v = try { t.voices?.firstOrNull { it.name == voice } } catch (e: Exception) { null }
                if (v != null) t.voice = v else t.language = Locale("hi", "IN")
                t.setSpeechRate(rate)
                t.setPitch(pitch)
                text.chunked(3500).forEachIndexed { i, s ->
                    t.speak(s, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "jm$i")
                }
            }
        }
        if (ttsReady) go() else pendingPhone = go
    }
}
