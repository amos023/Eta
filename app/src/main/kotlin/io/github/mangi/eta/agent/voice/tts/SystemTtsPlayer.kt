package io.github.mangi.eta.agent.voice.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.mangi.eta.R
import io.github.mangi.eta.core.AppStrings
import io.github.mangi.eta.data.model.SpeechSettings
import io.github.mangi.eta.agent.voice.audio.SpeechErrorCode
import io.github.mangi.eta.agent.voice.audio.SpeechFailure
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal data class SystemTtsVoiceOption(val name: String, val label: String)

internal object SystemTtsCatalog {
    suspend fun loadVoices(context: Context): List<SystemTtsVoiceOption> = withContext(Dispatchers.Main) {
        val tts = createEngine(context.applicationContext) ?: return@withContext emptyList()
        try {
            val defaultLang = Locale.getDefault().language
            tts.voices.orEmpty()
                .filter { it.name.isNotBlank() }
                .distinctBy { it.name }
                .sortedWith(
                    compareByDescending<android.speech.tts.Voice> { it.locale?.language == defaultLang }
                        .thenByDescending { !it.isNetworkConnectionRequired }
                        .thenBy { it.name },
                )
                .map { voice ->
                    val localeText = voice.locale?.displayName.orEmpty()
                    val label = if (localeText.isBlank()) voice.name else "$localeText · ${voice.name}"
                    SystemTtsVoiceOption(voice.name, label)
                }
        } finally {
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
        }
    }

    internal suspend fun createEngine(context: Context): TextToSpeech? =
        withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine { cont ->
                val holder = AtomicReference<TextToSpeech?>()
                val engine = TextToSpeech(context) { status ->
                    val instance = holder.get()
                    if (status == TextToSpeech.SUCCESS && instance != null) {
                        if (cont.isActive) cont.resume(instance) else {
                            runCatching { instance.stop() }
                            runCatching { instance.shutdown() }
                        }
                    } else {
                        runCatching { instance?.stop() }
                        runCatching { instance?.shutdown() }
                        if (cont.isActive) cont.resume(null)
                    }
                }
                holder.set(engine)
                cont.invokeOnCancellation {
                    val instance = holder.getAndSet(null)
                    runCatching { instance?.stop() }
                    runCatching { instance?.shutdown() }
                }
            }
        }
}

internal class SystemTtsPlayer(private val context: Context) {
    @Volatile private var closed = false
    private var tts: TextToSpeech? = null
    @Volatile private var pending: CompletableDeferred<Boolean>? = null

    suspend fun speak(settings: SpeechSettings, chunks: List<String>) {
        val engine = withContext(Dispatchers.Main.immediate) {
            SystemTtsCatalog.createEngine(context.applicationContext)
        } ?: throw SpeechFailure(
            SpeechErrorCode.CONFIGURATION,
            AppStrings.get(R.string.speech_system_tts_unavailable, "系统语音引擎不可用，请在系统设置中检查文字转语音引擎"),
        )
        if (closed) {
            runCatching { engine.shutdown() }
            throw CancellationException("Speech playback stopped")
        }
        tts = engine

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                pending?.complete(true)
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                pending?.complete(false)
            }
        })

        withContext(Dispatchers.Main.immediate) {
            val lang = settings.language.trim().let { tag ->
                if (tag.isNotBlank()) Locale.forLanguageTag(tag) else Locale.getDefault()
            }
            engine.setLanguage(lang)
            engine.setSpeechRate(settings.systemTtsSpeed.coerceIn(0.5f, 2f))
            engine.setPitch(1.0f)
            if (settings.systemTtsVoice.isNotBlank()) {
                engine.voices.orEmpty().firstOrNull { it.name == settings.systemTtsVoice }?.let { voice ->
                    engine.setVoice(voice)
                }
            }
        }

        val maxLen = TextToSpeech.getMaxSpeechInputLength().takeIf { it > 0 } ?: 3800
        val utterances = chunks.flatMap { piece ->
            piece.chunked(maxLen - 100).filter { it.isNotBlank() }
        }
        for (piece in utterances) {
            if (closed) throw CancellationException("Speech playback stopped")
            val deferred = CompletableDeferred<Boolean>()
            pending = deferred
            val ok = withContext(Dispatchers.Main.immediate) {
                val res = engine.speak(piece, TextToSpeech.QUEUE_FLUSH, Bundle(), UUID.randomUUID().toString())
                if (res != TextToSpeech.SUCCESS) null else deferred
            } ?: throw SpeechFailure(
                SpeechErrorCode.AUDIO,
                AppStrings.get(R.string.speech_system_tts_failed, "系统语音朗读失败"),
            )
            val finished = withTimeout(90_000L) { ok.await() }
            if (!finished && !closed) {
                throw SpeechFailure(
                    SpeechErrorCode.AUDIO,
                    AppStrings.get(R.string.speech_system_tts_failed, "系统语音朗读失败"),
                )
            }
            if (closed) throw CancellationException("Speech playback stopped")
        }
        close()
    }

    fun close() {
        closed = true
        pending?.completeExceptionally(CancellationException("Speech playback stopped"))
        pending = null
        val current = tts
        tts = null
        runCatching { current?.stop() }
        runCatching { current?.shutdown() }
    }
}
