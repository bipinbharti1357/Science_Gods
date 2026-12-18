package com.example.indianscientists.playback

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.indianscientists.domain.model.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One mantra to be heard. [key] tells the screen which card is playing. [recording] is an https URL or an
 * asset:///… path; without one, or when it cannot be played, [hindiText] is read aloud instead. [title], [subtitle]
 * and [artworkUri] are shown in the notification and on the lock screen, in the app's language.
 */
data class SpokenMantra(
    val key: String,
    val hindiText: String,
    val recording: String? = null,
    val title: String = hindiText.lineSequence().first(),
    val subtitle: String? = null,
    val artworkUri: String? = null,
)

/** The screen a queue of mantras was started from, so the mini player can open it again. */
sealed interface MantraOrigin {
    data class CollectionPart(val partId: String) : MantraOrigin
    data object Children : MantraOrigin
    data class God(val id: String) : MantraOrigin
}

data class MantraVoiceState(
    /** What [MantraVoice.play] was last given, from its start index. Empty when stopped. */
    val queue: List<SpokenMantra> = emptyList(),
    /** The mantra in [queue] that is playing, or paused, or played last. */
    val index: Int = 0,
    val isPlaying: Boolean = false,
    /** The whole queue has been heard. */
    val ended: Boolean = false,
    /** Set when a mantra had to be read aloud and the phone has no Hindi voice. */
    val voiceMissing: Boolean = false,
    val origin: MantraOrigin? = null,
) {
    /** The mantra being heard, or null when silent. */
    val speakingKey: String? get() = if (isPlaying) queue.getOrNull(index)?.key else null
}

/**
 * Plays mantras one after another, each [play]'s `repeat` times, with a pause between them. A mantra with a recording
 * plays it through [MantraRecordings]. Otherwise, or if the recording fails, the phone's text-to-speech reads it,
 * slowly: always from the Devanagari text with a Hindi voice, whatever the app language, because that voice pronounces
 * Sanskrit far better than a Gujarati or English one reading another script, and it is installed on more phones.
 *
 * This is separate from [MediaPlaybackService], whose player and screens are built around scientists' stories.
 * A mantra pauses any story, and a story stops any mantra. [MantraPlaybackService] shows the notification and
 * lock-screen controls; it is started here and stops itself when the queue is cleared.
 */
@Singleton
class MantraVoice @Inject constructor(
    @ApplicationContext private val context: Context,
    private val player: PlayerController,
    private val recordings: MantraRecordings,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(MantraVoiceState())
    val state: StateFlow<MantraVoiceState> = _state.asStateFlow()

    private var job: Job? = null
    private var engine: TextToSpeech? = null

    /** How many times each mantra is heard, and how many times the current one has been so far. */
    private var repeat = 1
    private var heard = 0

    /** Utterance ID → the call waiting for it to finish. */
    private val utterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    init {
        player.state.map { it.isPlaying }.distinctUntilChanged().filter { it }
            .onEach { if (_state.value.isPlaying) stop() }
            .launchIn(scope)
    }

    /** Plays [mantras] from [startIndex] to the end, each [repeat] times. Calling it again replaces what was playing. */
    fun play(mantras: List<SpokenMantra>, origin: MantraOrigin, startIndex: Int = 0, repeat: Int = 1) {
        this.repeat = repeat.coerceAtLeast(1)
        heard = 0
        _state.update { it.copy(queue = mantras.drop(startIndex), index = 0, ended = false, origin = origin) }
        start()
    }

    /** Continues after [pause], from the start of the current mantra. After the end, starts again from the first. */
    fun resume() {
        val current = _state.value
        if (current.queue.isEmpty() || current.isPlaying) return
        if (current.ended) {
            heard = 0
            _state.update { it.copy(index = 0, ended = false) }
        }
        start()
    }

    /** Keeps the queue, so the notification and lock screen can resume it. */
    fun pause() {
        job?.cancel()
        job = null
        _state.update { it.copy(isPlaying = false) }
    }

    /** The next or previous mantra in the queue, if there is one. */
    fun next() = skipTo(_state.value.index + 1)
    fun previous() = skipTo(_state.value.index - 1)

    /** Moves to the mantra at [index] in the queue; it plays if the queue was playing. */
    fun skipTo(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        heard = 0
        _state.update { it.copy(index = index, ended = false) }
        if (current.isPlaying) start()
    }

    fun stop() {
        job?.cancel()
        job = null
        _state.update { MantraVoiceState(voiceMissing = it.voiceMissing) }
    }

    private fun start() {
        player.pause()
        context.startService(Intent(context, MantraPlaybackService::class.java))
        val previous = job
        job = scope.launch {
            // Let the previous run stop its player first, so it cannot silence this one.
            previous?.cancelAndJoin()
            _state.update { it.copy(isPlaying = true, voiceMissing = false) }
            var first = true
            while (true) {
                val current = _state.value
                val mantra = current.queue.getOrNull(current.index) ?: break
                if (!first) delay(PAUSE_MS)
                first = false
                if (!playRecording(mantra) && !speak(mantra)) {
                    _state.update { it.copy(isPlaying = false) }
                    return@launch
                }
                if (++heard < repeat) continue
                heard = 0
                if (current.index + 1 >= current.queue.size) {
                    _state.update { it.copy(isPlaying = false, ended = true) }
                    return@launch
                }
                _state.update { it.copy(index = current.index + 1) }
            }
            _state.update { it.copy(isPlaying = false) }
        }
    }

    fun dismissVoiceMissing() = _state.update { it.copy(voiceMissing = false) }

    /** False if there is no recording or it could not be played. */
    private suspend fun playRecording(mantra: SpokenMantra): Boolean {
        val uri = mantra.recording ?: return false
        return try {
            recordings.play(uri)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** False if the phone cannot read Hindi aloud, which ends the run. */
    private suspend fun speak(mantra: SpokenMantra): Boolean {
        val tts = engine() ?: return voiceMissing()
        if (tts.isLanguageAvailable(HINDI) < TextToSpeech.LANG_AVAILABLE) return voiceMissing()
        tts.language = HINDI
        tts.setSpeechRate(SPEECH_RATE)
        tts.setPitch(1f)
        val id = UUID.randomUUID().toString()
        val finished = CompletableDeferred<Boolean>().also { utterances[id] = it }
        try {
            if (tts.speak(speakable(mantra.hindiText), TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return true
            // A failed utterance moves on to the next mantra rather than ending the run.
            withTimeoutOrNull(UTTERANCE_TIMEOUT_MS) { finished.await() }
            return true
        } finally {
            utterances.remove(id)
            if (!finished.isCompleted) tts.stop()
        }
    }

    private fun voiceMissing(): Boolean {
        _state.update { it.copy(voiceMissing = true) }
        return false
    }

    private suspend fun engine(): TextToSpeech? {
        engine?.let { return it }
        val status = CompletableDeferred<Int>()
        val tts = TextToSpeech(context) { status.complete(it) }
        if (withTimeoutOrNull(CONNECT_TIMEOUT_MS) { status.await() } != TextToSpeech.SUCCESS) {
            tts.shutdown()
            return null
        }
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            // Called on a background thread by the engine.
            override fun onStart(utteranceId: String) = Unit
            override fun onDone(utteranceId: String) {
                utterances[utteranceId]?.complete(true)
            }

            @Deprecated("Required by the base class")
            override fun onError(utteranceId: String) {
                utterances[utteranceId]?.complete(false)
            }

            override fun onError(utteranceId: String, errorCode: Int) {
                utterances[utteranceId]?.complete(false)
            }
        })
        engine = tts
        return tts
    }

    companion object {
        private val HINDI = AppLanguage.HINDI.locale

        /** Slower than normal speech, so children can follow and repeat. Recordings play at their own pace. */
        private const val SPEECH_RATE = 0.75f
        private const val PAUSE_MS = 1_500L
        private const val CONNECT_TIMEOUT_MS = 10_000L
        private const val UTTERANCE_TIMEOUT_MS = 120_000L

        /** Some engines skip the Om sign or read the verse marks aloud. */
        fun speakable(text: String): String = text
            .replace("ॐ", "ओम्")
            .replace("॥", "।")
            .replace("ऽ", "")
            .lines()
            .joinToString(" ") { line -> line.trim().let { if (it.endsWith("।")) it else "$it," } }
    }
}
