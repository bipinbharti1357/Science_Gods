package com.example.indianscientists.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject

/** The server will not serve this file, so trying again is pointless. */
class DownloadRejectedException(code: Int) : IOException("Server answered $code")

/** Downloads a file and continues from where an earlier attempt stopped. */
class HttpFileDownloader @Inject constructor(private val client: OkHttpClient) {

    /**
     * Appends to [partial] if the server still has the same version of the file, otherwise starts over.
     *
     * @param etag the version seen by the earlier attempt
     * @param onProgress receives downloaded bytes, total bytes (0 if unknown) and the current etag
     */
    suspend fun download(
        url: String,
        partial: File,
        etag: String?,
        onProgress: suspend (downloaded: Long, total: Long, etag: String?) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        // Without an etag there is no way to tell whether the rest still belongs to the same file.
        val offset = if (etag != null) partial.length() else 0L
        val request = Request.Builder().url(url)
            // Ask for the raw file: ranges and sizes do not work with transparent compression.
            .header("Accept-Encoding", "identity")
            .apply {
                if (offset > 0 && etag != null) {
                    header("Range", "bytes=$offset-")
                    header("If-Range", etag)
                }
            }
            .build()

        val call = client.newCall(request)
        // Unblocks a stalled read as soon as the user pauses.
        val cancelHook = currentCoroutineContext()[kotlinx.coroutines.Job]!!.invokeOnCompletionOrCancel { call.cancel() }
        try {
            call.execute().use { response ->
                if (response.code == 416) {
                    partial.delete()
                    throw IOException("The partial file no longer matches; starting over")
                }
                if (response.code in 400..499 && response.code != 408 && response.code != 429) {
                    throw DownloadRejectedException(response.code)
                }
                if (!response.isSuccessful) throw IOException("Server answered ${response.code}")

                val resumed = response.code == 206
                val body = checkNotNull(response.body)
                // Weak etags must not be used with If-Range.
                val currentEtag = response.header("ETag")?.takeUnless { it.startsWith("W/") }
                var downloaded = if (resumed) offset else 0L
                val total = if (body.contentLength() >= 0) downloaded + body.contentLength() else 0L
                onProgress(downloaded, total, currentEtag)

                var lastReport = downloaded
                FileOutputStream(partial, resumed).use { output ->
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (downloaded - lastReport >= REPORT_EVERY_BYTES) {
                            lastReport = downloaded
                            onProgress(downloaded, total, currentEtag)
                        }
                    }
                }
                if (total > 0 && downloaded != total) throw IOException("Connection closed early")
                onProgress(downloaded, downloaded, currentEtag)
            }
        } catch (e: IOException) {
            // A cancelled call surfaces as an IOException; report it as the cancellation it is.
            currentCoroutineContext().ensureActive()
            throw e
        } finally {
            cancelHook.dispose()
        }
    }

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    private fun kotlinx.coroutines.Job.invokeOnCompletionOrCancel(block: () -> Unit) =
        invokeOnCompletion(onCancelling = true) { if (it is CancellationException) block() }

    private companion object {
        const val REPORT_EVERY_BYTES = 128 * 1024L
    }
}
