package com.example.indianscientists.data.audio

import android.net.Uri
import com.example.indianscientists.data.ConnectivityObserver
import com.example.indianscientists.domain.NarrationScript
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds something playable for a story, in this order:
 * 1. the downloaded file
 * 2. the recording on the server, when online
 * 3. narration made on the device, which also works offline
 */
@Singleton
class AudioResolver @Inject constructor(
    private val scientists: ScientistRepository,
    private val downloads: DownloadRepository,
    private val synthesizer: NarrationSynthesizer,
    private val files: AudioFiles,
    private val connectivity: ConnectivityObserver,
) {
    private val _missingVoice = MutableStateFlow<AppLanguage?>(null)

    /** Set when the last story failed because the device has no voice for its language. */
    val missingVoice: StateFlow<AppLanguage?> = _missingVoice.asStateFlow()

    suspend fun resolve(scientistId: String, language: AppLanguage): Uri {
        downloads.localFile(scientistId, language)?.let { return Uri.fromFile(it) }
        val scientist = scientists.get(scientistId) ?: throw IOException("Unknown scientist $scientistId")
        val url = scientist.audioUrls[language]
        if (url != null && connectivity.isOnline()) return Uri.parse(url)

        val script = NarrationScript.build(scientist, language)
        return Uri.fromFile(narrate(scientistId, language, script))
    }

    private suspend fun narrate(scientistId: String, language: AppLanguage, script: String): File {
        val file = files.narration(scientistId, language, script)
        try {
            synthesizer.synthesize(script, language, file)
            _missingVoice.value = null
        } catch (e: VoiceMissingException) {
            _missingVoice.value = e.language
            throw e
        }
        file.setLastModified(System.currentTimeMillis())
        files.trimNarrationCache()
        return file
    }
}
