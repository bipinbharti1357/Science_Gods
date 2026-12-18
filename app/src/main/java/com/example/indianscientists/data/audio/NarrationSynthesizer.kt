package com.example.indianscientists.data.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.indianscientists.domain.model.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The device has no text-to-speech engine, or no voice for [language]. */
class VoiceMissingException(val language: AppLanguage) : IOException("No voice installed for ${language.code}")

/** Turns a story into an audio file with the device's text-to-speech engine. */
@Singleton
class NarrationSynthesizer @Inject constructor(@ApplicationContext private val context: Context) {

    private val mutex = Mutex()
    private var engine: TextToSpeech? = null

    suspend fun synthesize(script: String, language: AppLanguage, target: File) {
        mutex.withLock {
            if (target.length() > 0) return
            val tts = engine ?: connect(language).also { engine = it }
            if (tts.setLanguage(language.locale) < TextToSpeech.LANG_AVAILABLE) {
                // Reconnect next time, so a voice the user installs meanwhile is found.
                tts.shutdown()
                engine = null
                throw VoiceMissingException(language)
            }
            // Otherwise the engine uses the phone's own text-to-speech settings, which can be several times normal
            // speed and would be baked into the file. The player has its own speed control.
            tts.setSpeechRate(1f)
            tts.setPitch(1f)
            val partial = File(target.path + ".part")
            try {
                speakToFile(tts, script, partial)
                if (partial.length() <= WAV_HEADER_BYTES) throw IOException("The speech engine produced no audio")
                if (!partial.renameTo(target)) throw IOException("Could not save ${target.name}")
            } finally {
                partial.delete()
            }
        }
    }

    private suspend fun connect(language: AppLanguage): TextToSpeech {
        val status = CompletableDeferred<Int>()
        val tts = withContext(Dispatchers.Main) { TextToSpeech(context) { status.complete(it) } }
        if (withTimeoutOrNull(CONNECT_TIMEOUT_MS) { status.await() } != TextToSpeech.SUCCESS) {
            tts.shutdown()
            throw VoiceMissingException(language)
        }
        return tts
    }

    private suspend fun speakToFile(tts: TextToSpeech, script: String, file: File) {
        val id = UUID.randomUUID().toString()
        val finished = CompletableDeferred<Unit>()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) = Unit
            override fun onDone(utteranceId: String) {
                if (utteranceId == id) finished.complete(Unit)
            }

            @Deprecated("Required by the base class")
            override fun onError(utteranceId: String) = fail(utteranceId, TextToSpeech.ERROR)
            override fun onError(utteranceId: String, errorCode: Int) = fail(utteranceId, errorCode)
            private fun fail(utteranceId: String, code: Int) {
                if (utteranceId == id) finished.completeExceptionally(IOException("Speech synthesis failed ($code)"))
            }
        })
        var completed = false
        try {
            if (tts.synthesizeToFile(script, Bundle(), file, id) != TextToSpeech.SUCCESS) {
                throw IOException("The speech engine refused the request")
            }
            withTimeoutOrNull(SYNTHESIS_TIMEOUT_MS) { finished.await() } ?: throw IOException("Speech synthesis timed out")
            completed = true
        } finally {
            if (!completed) tts.stop()
        }
    }

    private companion object {
        const val WAV_HEADER_BYTES = 44L
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val SYNTHESIS_TIMEOUT_MS = 180_000L
    }
}
