package com.example.indianscientists

import com.example.indianscientists.data.download.DownloadRejectedException
import com.example.indianscientists.data.download.HttpFileDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class HttpFileDownloaderTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val downloader = HttpFileDownloader(OkHttpClient())
    private val audio = Random(1).nextBytes(1_000_000)
    private lateinit var partial: File

    @Before fun start() {
        server.start()
        partial = File(folder.root, "story.mp3.part")
    }

    @After fun stop() = server.shutdown()

    private fun body(bytes: ByteArray) = Buffer().write(bytes)
    private val url get() = server.url("/story.mp3").toString()

    @Test
    fun `downloads a whole file and reports progress`() = runBlocking {
        server.enqueue(MockResponse().setHeader("ETag", "\"v1\"").setBody(body(audio)))
        val reports = mutableListOf<Triple<Long, Long, String?>>()
        downloader.download(url, partial, null) { done, total, tag -> reports += Triple(done, total, tag) }
        assertArrayEquals(audio, partial.readBytes())
        assertEquals(Triple(0L, 1_000_000L, "\"v1\""), reports.first())
        assertEquals(1_000_000L, reports.last().first)
        assertTrue(reports.size > 3)
    }

    @Test
    fun `resumes after the connection drops`() = runBlocking {
        server.enqueue(MockResponse().setHeader("ETag", "\"v1\"").setBody(body(audio)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        var etag: String? = null
        runCatching { downloader.download(url, partial, null) { _, _, tag -> etag = tag } }.also { assertTrue(it.exceptionOrNull() is IOException) }
        val saved = partial.length().toInt()
        assertTrue(saved in 1 until audio.size)
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", "\"v1\"").setBody(body(audio.copyOfRange(saved, audio.size))))
        downloader.download(url, partial, etag) { _, _, _ -> }
        val request = server.takeRequest()
        assertEquals("bytes=$saved-", request.getHeader("Range"))
        assertEquals("\"v1\"", request.getHeader("If-Range"))
        assertArrayEquals(audio, partial.readBytes())
    }

    @Test
    fun `starts over when the recording was replaced`() = runBlocking {
        partial.writeBytes(ByteArray(500) { 9 })
        server.enqueue(MockResponse().setHeader("ETag", "\"v2\"").setBody(body(audio)))
        downloader.download(url, partial, "\"v1\"") { _, _, _ -> }
        assertArrayEquals(audio, partial.readBytes())
    }

    @Test
    fun `does not resume without a version to compare`() = runBlocking {
        partial.writeBytes(ByteArray(500))
        server.enqueue(MockResponse().setBody(body(audio)))
        downloader.download(url, partial, null) { _, _, _ -> }
        assertNull(server.takeRequest().getHeader("Range"))
        assertArrayEquals(audio, partial.readBytes())
    }

    @Test
    fun `missing file is reported as permanent`() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertThrows(DownloadRejectedException::class.java) { runBlocking { downloader.download(url, partial, null) { _, _, _ -> } } }
    }

    @Test
    fun `pausing stops a stalled download at once and keeps what arrived`() = runBlocking {
        server.enqueue(MockResponse().setHeader("ETag", "\"v1\"").setBody(body(audio)).throttleBody(200_000, 3, TimeUnit.SECONDS))
        val job = async(Dispatchers.IO) { downloader.download(url, partial, null) { _, _, _ -> } }
        while (partial.length() == 0L) delay(20)
        val started = System.nanoTime()
        job.cancelAndJoin()
        assertTrue((System.nanoTime() - started) / 1_000_000 < 1_500)
        assertTrue(partial.length() in 1L until audio.size.toLong())
    }
}
