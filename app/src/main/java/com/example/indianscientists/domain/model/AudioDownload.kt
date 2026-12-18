package com.example.indianscientists.domain.model

enum class DownloadStatus { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED }

data class AudioDownload(
    val scientistId: String,
    val language: AppLanguage,
    val status: DownloadStatus,
    val downloadedBytes: Long,
    /** Zero while the size is unknown. */
    val totalBytes: Long,
    /** True when the story is narrated on the device, which cannot be paused part-way. */
    val isNarrated: Boolean,
    val localPath: String?,
) {
    val progress: Float? get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
    val isActive: Boolean get() = status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING
}
