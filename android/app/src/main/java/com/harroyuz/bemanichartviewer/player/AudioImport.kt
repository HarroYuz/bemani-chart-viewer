package com.harroyuz.bemanichartviewer.player

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.system.Os
import android.system.OsConstants
import android.os.Build
import androidx.core.net.toUri
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.AudioFiles.MAX
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Community
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import okio.buffer
import okio.source
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** A user-supplied document or direct media resource, never a hosting site's watch page. */
internal object AudioImport {
    suspend fun open(cue: Music.Link, owner: String, progress: (Int) -> Unit, localOnly: Boolean = false): ByteArray {
        val item = Community.itemNumber(cue.url)
        if (item != null) {
            return AudioFiles.community(Music.CommunityTrack(item), owner, progress, localOnly) { require(onlyAudio(it)) }
        }
        return AudioFiles.read(cue.url, owner, progress = progress, localOnly = localOnly, load = {
            if (cue.url.startsWith("content://")) document(cue.url.toUri(), progress)
            else remote(cue.url, progress)
        }, valid = ::onlyAudio)
    }

    private inline fun <T> inspect(block: (MediaExtractor) -> T): T {
        val extractor = MediaExtractor()
        return try { block(extractor) } finally { extractor.release() }
    }

    /** Recheck v0.2 cache entries too. A MIME type or file extension is insufficient. */
    internal fun onlyAudio(bytes: ByteArray) = runCatching { duration(bytes) }.isSuccess

    internal fun duration(bytes: ByteArray): Long? = inspect {
        it.setDataSource(AudioBuffer(bytes))
        require(it.trackCount == 1)
        val format = it.getTrackFormat(0)
        require(format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true)
        if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000L else null
    }

    internal suspend fun document(
        uri: Uri, progress: (Int) -> Unit, resolver: android.content.ContentResolver = AudioFiles.resolver,
    ): ByteArray {
        require(uri.scheme == "content" && !uri.authority.isNullOrEmpty())
        return inspect { media ->
            resolver.openAssetFileDescriptor(uri, "r")!!.use { file ->
                media.setDataSource(file)
                if (isSimpleAudio(media) && file.length <= MAX) {
                    // MediaExtractor can advance the shared descriptor while sniffing the tracks.
                    // Reset before createInputStream applies any asset start offset.
                    val length = file.length
                    val rewound = runCatching { Os.lseek(file.fileDescriptor, 0, OsConstants.SEEK_SET) == 0L }
                        .getOrDefault(false)
                    val stream = if (rewound) file.createInputStream() else checkNotNull(resolver.openInputStream(uri))
                    stream.source().buffer().use { it.readSmall(length, progress) }
                } else extract(media, progress)
            }
        }
    }

    /**
     * A local video may contain delayed audio, while the remux starts at the first audio sample.
     * Return the timeline delta using the original document and the actual audio cache (including
     * caches from older versions). This deliberately refuses URLs and never guesses zero when
     * the original document is inaccessible. No media other than the selected audio is cached.
     */
    suspend fun localVideoAudioOffsetMs(cue: Music.Link, owner: String): Int = withContext(Dispatchers.IO) {
        require(cue.url.startsWith("content://") && !cue.backing) { "仅支持本地视频的音频校时" }
        val sourceTime = inspect { media ->
            AudioFiles.resolver.openAssetFileDescriptor(cue.url.toUri(), "r")!!.use { file ->
                media.setDataSource(file)
                require((0 until media.trackCount).any { index ->
                    media.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
                }) { "文件没有视频轨" }
                media.selectTrack(remuxAudioTrack(media))
                media.sampleTime.also { require(it != -1L) { "无法获取原音轨起点" } }
            }
        }
        val cached = open(cue, owner, {})
        val audioTime = inspect { media ->
            media.setDataSource(AudioBuffer(cached))
            require(isSimpleAudio(media))
            media.selectTrack(0)
            media.sampleTime.also { require(it != -1L) { "无法获取缓存音轨起点" } }
        }
        val delta = sourceTime - audioTime
        require(delta in -300_000_000L..300_000_000L) { "音轨时间差异常" }
        kotlin.math.round(delta / 1000.0).toInt()
    }

    private fun isSimpleAudio(media: MediaExtractor): Boolean {
        if (media.trackCount != 1) return false
        val mime = media.getTrackFormat(0).getString(MediaFormat.KEY_MIME)
        return mime != null && mime.startsWith("audio/")
    }

    internal suspend fun remote(
        url: String, progress: (Int) -> Unit, client: Call.Factory = AudioFiles.client, staging: File = AudioFiles.tempDir,
    ): ByteArray {
        val request = Request.Builder().url(url)
            .header("Cache-Control", "no-store").header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-").build()
        val job = currentCoroutineContext().job
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful)
            val body = requireNotNull(response.body)
            val type = body.contentType()?.type
            require(type != "text" && body.contentType()?.subtype !in setOf("json", "xml", "mpegurl", "vnd.apple.mpegurl"))
            val source = body.source()
            val size = body.contentLength()
            // ISO-BMFF and WebM can carry both video and audio regardless of Content-Type.
            val header = source.peek().readByteArray(12)
            val container = header.decodeToString(4, 8) == "ftyp" ||
                header.take(4) == listOf<Byte>(0x1a, 0x45, 0xdf.toByte(), 0xa3.toByte())
            if (type == "audio" && size in 1..MAX.toLong() || !container && type != "video") {
                source.readSmall(size, progress)
            } else {
                // No temporary video file. The extractor can jump over video data using byte ranges.
                require(size > 0)
                SeekableResponse(response, job, size, client).use { input ->
                    inspect {
                        it.setDataSource(input)
                        extract(it, progress, staging)
                    }
                }
            }
        }
    }

    private suspend fun BufferedSource.readSmall(length: Long, progress: (Int) -> Unit): ByteArray {
        require(length <= MAX)
        val buf = Buffer()
        while (read(buf, 32_768) >= 0) {
            currentCoroutineContext().ensureActive()
            require(buf.size <= MAX)
            if (length > 0) progress((100 * buf.size / length).coerceAtMost(99).toInt())
        }
        require(length < 0 || buf.size == length)
        return buf.readByteArray()
    }

    private fun remuxAudioTrack(media: MediaExtractor) = (0 until media.trackCount).firstOrNull { index ->
        val mime = media.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
        mime == MediaFormat.MIMETYPE_AUDIO_AAC || Build.VERSION.SDK_INT >= 29 && mime == MediaFormat.MIMETYPE_AUDIO_OPUS
    } ?: error("视频没有支持的 AAC/Opus 音轨")

    /** Remux the original compressed samples. The unlinked staging descriptor has only an audio track. */
    internal suspend fun extract(
        media: MediaExtractor, progress: (Int) -> Unit, staging: File = AudioFiles.tempDir,
    ): ByteArray {
        val track = remuxAudioTrack(media)
        val format = media.getTrackFormat(track)
        val output = if (Build.VERSION.SDK_INT >= 29 && format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_OPUS)
            MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        media.selectTrack(track)
        val path = File.createTempFile("audio-", ".tmp", staging)
        try {
            return RandomAccessFile(path, "rw").use { file ->
                check(path.delete())
                val mux = MediaMuxer(file.fd, output)
                try {
                    val audio = mux.addTrack(format)
                    mux.start()
                    val frame = ByteBuffer.allocateDirect(256 * 1024)
                    val info = MediaCodec.BufferInfo()
                    val first = media.sampleTime
                    var total = 0L
                    var last = -1L
                    do {
                        currentCoroutineContext().ensureActive()
                        frame.clear()
                        val bytes = media.readSampleData(frame, 0)
                        if (bytes < 0) break
                        require(media.sampleTrackIndex == track && media.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0)
                        total += bytes
                        val us = media.sampleTime - first
                        require(total <= MAX && us >= last && us <= 300_000_000)
                        if (bytes > 0) {
                            info.set(0, bytes, us, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                            mux.writeSampleData(audio, frame, info)
                            last = us
                            if (duration > 0) progress((us * 100 / duration).coerceIn(0, 99).toInt())
                        }
                    } while (media.advance())
                    check(total > 0)
                    // Do not commit a partial track on network failure signalled as premature EOS.
                    if (duration > 0) check(last + 500_000 >= duration)
                    mux.stop()
                } finally {
                    mux.release()
                }
                require(file.length() in 1024..MAX.toLong())
                file.seek(0)
                ByteArray(file.length().toInt()).also { file.readFully(it) }
            }
        } finally {
            if (path.exists()) path.delete()
        }
    }
}

/** One bounded in-memory read window. Interleaved MP4 may still transfer video bytes on the wire. */
internal class SeekableResponse(
    private var response: Response, private val job: Job, private val length: Long, private val client: Call.Factory,
) : MediaDataSource() {
    private val request = response.request
    private var cursor = 0L
    private val window = ByteArray(96 * 1024)
    private var start = -1L
    private var count = 0
    private var jumps = 0
    private var closed = false

    override fun getSize() = length

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        if (closed || position !in 0 until length || !job.isActive) return -1
        if (position !in start until start + count) {
            if (position < cursor || position > cursor + window.size * 2) {
                if (++jumps > 2048) throw IOException("跳转过多")
                response.close()
                val range = request.newBuilder().header("Range", "bytes=$position-").build()
                response = client.newCall(range).execute()
                val expected = "bytes $position-${length - 1}/$length"
                if (response.code != 206 || response.header("Content-Range") != expected) {
                    throw IOException("该媒体不支持按位置读取")
                }
                cursor = position
            }
            val source = response.body!!.source()
            source.skip(position - cursor)
            start = position
            count = minOf(window.size.toLong(), length - position).toInt()
            var n = 0
            while (n < count) {
                if (!job.isActive) return -1
                val read = source.read(window, n, count - n)
                if (read < 0) throw IOException("媒体不完整")
                n += read
            }
            cursor = start + count
        }
        val index = (position - start).toInt()
        val n = minOf(count - index, size)
        window.copyInto(buffer, offset, index, index + n)
        return n
    }

    @Synchronized override fun close() {
        closed = true
        response.close()
    }
}
