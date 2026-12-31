package com.harroyuz.bemanichartviewer

import android.content.Context
import android.content.ContextWrapper
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaExtractor
import android.media.MediaMuxer
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.player.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.job
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.AfterClass
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Device-only codec check. Generate tones locally, with no live URL and no game audio. */
@SdkSuppress(minSdkVersion = 29)
class AudioDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    companion object {
        private lateinit var isolated: Context

        // AudioFiles initializes once per process. Both tests must share its directory and
        // wrapped data key, even when JUnit runs the video import before the backing test.
        @BeforeClass @JvmStatic fun prepareAudioCache() {
            check(AudioFiles.keys == null) { "AudioFiles was initialized outside the test sandbox" }
            val target = InstrumentationRegistry.getInstrumentation().targetContext
            val root = Files.createTempDirectory(target.cacheDir.toPath(), "audio-device-").toFile()
            isolated = object : ContextWrapper(target) {
                override fun getFilesDir() = root
                override fun getSharedPreferences(name: String, mode: Int) =
                    super.getSharedPreferences("${root.name}-$name", mode)
            }
            AudioFiles.initialize(isolated)
        }

        @AfterClass @JvmStatic fun removeAudioCache() {
            if (!::isolated.isInitialized) return
            val root = isolated.filesDir
            root.deleteRecursively()
            for (name in listOf("audio-cache", "music-sources", "music-trim")) {
                isolated.deleteSharedPreferences("${root.name}-$name")
            }
        }
    }

    private fun clearTestAudio() {
        AudioFiles.clear()
        AudioFiles.keys!!.clear()
        AudioFiles.bgm.clear(favorite = false)
        AudioFiles.bgm.clear(favorite = true)
    }

    private fun instrument(movie: Boolean = false, audioStartUs: Long = 0L): ByteArray {
        val path = File.createTempFile("keys", if (movie) ".mp4" else ".ogg", context.cacheDir)
        val mime = if (movie) MediaFormat.MIMETYPE_AUDIO_AAC else MediaFormat.MIMETYPE_AUDIO_OPUS
        val codec = MediaCodec.createEncoderByType(mime)
        val muxer = MediaMuxer(path.absolutePath, if (movie) MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            else MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
        try {
            // One synthetic solid-blue frame (H.264 baseline, SPS/PPS/IDR), deliberately track zero.
            fun frame(value: String) = ByteBuffer.wrap(android.util.Base64.decode(value, android.util.Base64.DEFAULT))
            val video = if (movie) muxer.addTrack(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 32, 32).apply {
                setByteBuffer("csd-0", frame("AAAAAWdCwAraJbARAAADAAEAAAMAAg8SJqA="))
                setByteBuffer("csd-1", frame("AAAAAWjOD8g="))
            }) else -1
            val format = MediaFormat.createAudioFormat(mime, 48000, 2)
            if (movie) format.setInteger(MediaFormat.KEY_AAC_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            format.setInteger(MediaFormat.KEY_BIT_RATE, 96000)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var cursor = 0
            var track = -1
            var eos = false
            var finished = false
            val deadline = System.nanoTime() + 10_000_000_000L
            while (!finished) {
                check(System.nanoTime() < deadline)
                if (!eos) {
                    val index = codec.dequeueInputBuffer(2000)
                    if (index >= 0) {
                        val input = checkNotNull(codec.getInputBuffer(index)).order(ByteOrder.LITTLE_ENDIAN)
                        input.clear()
                        val n = minOf(input.remaining() / 4, 960, 96000 - cursor)
                        repeat(n) { i ->
                            // Left channel only. The backing tone occupies the right channel.
                            input.putShort((sin(2 * PI * 350 * (cursor + i) / 48000) * 9000).toInt().toShort())
                            input.putShort(0)
                        }
                        eos = n == 0
                        codec.queueInputBuffer(index, 0, n * 4, audioStartUs + cursor * 1_000_000L / 48000,
                            if (eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        cursor += n
                    }
                }
                val out = codec.dequeueOutputBuffer(info, 2000)
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    if (movie) {
                        val blue = frame("AAAAAWWIhAV///8EUUAATN/HAAGHKOAAInMnXXg=")
                        val sample = MediaCodec.BufferInfo()
                        sample.set(0, blue.remaining(), 0, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        muxer.writeSampleData(video, blue, sample)
                    }
                } else if (out >= 0) {
                    if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(out)), info)
                    }
                    finished = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(out, false)
                }
            }
            muxer.stop()
            return path.readBytes()
        } finally {
            codec.release()
            muxer.release()
            path.delete()
        }
    }

    @Test fun recordingIsReducedToOneSeekableAudioTrackBeforeCaching() = runBlocking {
        val movie = instrument(movie = true)
        assertFalse(AudioImport.onlyAudio(movie))
        val source = MediaExtractor()
        val staging = File(context.cacheDir, "movie-remux").apply { mkdirs() }
        val audio = try {
            source.setDataSource(AudioBuffer(movie))
            assertEquals(2, source.trackCount)
            assertTrue(source.getTrackFormat(0).getString(MediaFormat.KEY_MIME)!!.startsWith("video/"))
            AudioImport.extract(source, {}, staging)
        } finally {
            source.release()
            assertTrue(staging.list().orEmpty().isEmpty())
            staging.delete()
        }
        assertTrue(AudioImport.onlyAudio(audio))
        assertTrue(audio.size < movie.size)
        val output = MediaExtractor()
        try {
            output.setDataSource(AudioBuffer(audio))
            assertEquals(1, output.trackCount)
            val track = output.getTrackFormat(0)
            assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, track.getString(MediaFormat.KEY_MIME))
            assertTrue(track.getLong(MediaFormat.KEY_DURATION) in 1_850_000L..2_150_000L)
            output.selectTrack(0)
            output.seekTo(1_000_000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            assertTrue(output.sampleTime in 900_000L..1_100_000L)
        } finally { output.release() }
    }

    private fun rangeServer(bytes: ByteArray, requests: MutableList<Long>) =
        OkHttpClient.Builder().addInterceptor { chain ->
            val start = checkNotNull(chain.request().header("Range")).substringAfter('=').substringBefore('-').toLong()
            requests.add(start)
            val part = bytes.copyOfRange(start.toInt(), bytes.size)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(206).message("Partial")
                .header("Content-Range", "bytes $start-${bytes.size - 1}/${bytes.size}")
                .body(part.toResponseBody("video/mp4".toMediaType())).build()
        }.build()

    @Test fun directMp4ReturnsJustAudioAndNoMovieOrTemporaryFile() = runBlocking {
        val requests = mutableListOf<Long>()
        val movie = instrument(movie = true)
        val client = rangeServer(movie, requests)
        val dir = File(context.cacheDir, "network-remux").apply { mkdirs() }
        try {
            val result = AudioImport.remote("https://example.invalid/demo.mp4", {}, client, dir)
            assertTrue(requests.isNotEmpty())
            assertTrue(AudioImport.onlyAudio(result))
            assertTrue(result.size < movie.size)
            assertTrue(dir.list().orEmpty().isEmpty())
        } finally { dir.delete() }
    }

    @Test fun remoteExtractorReadsBoundedWindowsAndCanSeekBackwards() = runBlocking {
        val requests = mutableListOf<Long>()
        val input = ByteArray(800_000).also { java.util.Random(7L).nextBytes(it) }
        val client = rangeServer(input, requests)
        val request = Request.Builder().url("https://example.invalid/demo.mp4").header("Range", "bytes=0-").build()
        val first = client.newCall(request).execute()
        SeekableResponse(first, coroutineContext.job, input.size.toLong(), client).use { reader ->
            for (position in listOf(0, 100, 640000, 640050, 12, 799996)) {
                val buffer = ByteArray(64)
                val n = reader.readAt(position.toLong(), buffer, 8, 40)
                assertEquals(minOf(40, input.size - position), n)
                assertArrayEquals(input.copyOfRange(position, position + n), buffer.copyOfRange(8, 8 + n))
            }
            assertEquals(-1, reader.readAt(input.size.toLong(), ByteArray(1), 0, 1))
        }
        assertEquals(listOf(0L, 640000L, 12L, 799996L), requests)
    }

    private fun backing(): ByteArray {
        val pcm = PcmWriter(44100)
        repeat(44100) { i -> pcm.append(0, (sin(2 * PI * 660 * i / 44100) * 8000).toInt()) }
        val wave = pcm.wave()
        return ByteArray(wave.length).also { wave.read(0, it, 0, it.size) }
    }

    @Test fun inspectingDocumentDoesNotConsumeTheBeginningOfTheAudio() = runBlocking {
        val directory = checkNotNull(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS))
        for ((ext, bytes) in listOf(".wav" to backing(), ".ogg" to instrument())) {
            val file = File.createTempFile("score-audio", ext, directory)
            try {
                file.writeBytes(bytes)
                val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                val copied = AudioImport.document(uri, {}, context.contentResolver)
                assertArrayEquals(bytes, copied)
                assertTrue(AudioImport.onlyAudio(copied))
            } finally {
                file.delete()
            }
        }
        Unit
    }

    @Test fun localVideoStoresOnlyEncryptedAudioAndKeepsTrackTimeOffset() = runBlocking {
        val directory = checkNotNull(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS))
        val path = File.createTempFile("synthetic-local-video", ".mp4", directory)
        try {
            val movie = instrument(movie = true, audioStartUs = 250_000L)
            path.writeBytes(movie)
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", path)
            val cue = Music.Link(uri.toString(), false, chartScope = "GTDR-999999-DRUM-adv")
            val owner = "GTDR-999999"
            val cached = AudioImport.open(cue, owner, {})
            assertTrue(AudioImport.onlyAudio(cached))
            assertTrue(cached.size < movie.size)
            assertArrayEquals(cached, AudioFiles.bgm.get(cue.url))
            assertEquals(cached.size + 28L, AudioFiles.bgm.entries().single().bytes)
            // An audio stream delayed from video zero must not shift after the remux.
            fun firstAudioTime(bytes: ByteArray): Long {
                val media = MediaExtractor()
                return try {
                    media.setDataSource(AudioBuffer(bytes))
                    media.selectTrack((0 until media.trackCount).first {
                        media.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
                    })
                    media.sampleTime
                } finally { media.release() }
            }
            val sourceFirst = firstAudioTime(movie)
            val cachedFirst = firstAudioTime(cached)
            val expected = kotlin.math.round((sourceFirst - cachedFirst) / 1000.0).toInt()
            assertEquals(expected, AudioImport.localVideoAudioOffsetMs(cue, owner))
            // Simulate offline/restarted playback with the original video absent and no hot memory.
            assertTrue(path.delete())
            AudioFiles.clear()
            assertArrayEquals(cached, AudioImport.open(cue, owner, {}, localOnly = true))
        } finally {
            path.delete()
            clearTestAudio()
        }
        Unit
    }

    @Test fun encryptedBackingAndCurrentOpusPartShareOneClock() = runBlocking {
        val id = "999999"
        val url = "https://example.invalid/test.wav"
        val owner = "GTDR-$id"
        try {
            val keys = instrument()
            assertTrue(AudioFiles.keys!!.put(id, Style.DRUM, keys))
            assertFalse(AudioFiles.keys!!.available(Music.Instrument(id, Style.BASS, 725)))
            val raw = backing()
            assertTrue(AudioFiles.bgm.put(url, owner, raw))
            val prefs = isolated.getSharedPreferences("audio-cache", 0)
            val restored = BgmCache(File(isolated.filesDir, "bgm-cache-v1"), { AudioKey(prefs).value })
            assertTrue("Missing encrypted backing in the test directory", restored.has(url))
            assertEquals(raw.size + 28L, restored.entries().single().bytes)
            assertArrayEquals(raw, restored.get(url))
            val cue = Music.Link(url, true, 725, id, instrument = Style.DRUM, adjustmentMs = 500)
            // A neighboring part cannot substitute for a missing current instrument.
            val missingPart = runCatching {
                cue.copy(instrument = Style.BASS).openAudio(owner, null, { intArrayOf() }, localOnly = true) {}
            }
            assertTrue(missingPart.isFailure)
            val options = listOf(cue, Music.Ensemble(id, 725), Music.Instrument(id, Style.DRUM, 725))
            val transport = Transport(isolated, 0.0, 120.0, options, 4.2, owner)
            transport.enableCached()
            assertTrue(transport.enabled && transport.localOnly)
            assertFalse(transport.playing)
            assertEquals(4.2, transport.position, .0001)
            assertEquals(cue, transport.music)
            transport.toggleMusic()
            transport.enableCached()
            assertFalse(transport.enabled)
            val manual = Transport(isolated, 0.0, 120.0, options, songKey = owner)
            manual.sourceDialog()
            manual.enableCached()
            assertFalse(manual.enabled)
            var fetched = false
            val miss = runCatching {
                AudioFiles.read("https://example.invalid/missing", owner, localOnly = true, load = {
                    fetched = true
                    raw
                }, valid = { true })
            }
            assertTrue(miss.isFailure)
            assertFalse(fetched)
            val mix = cue.openAudio(owner, null, { intArrayOf() }, localOnly = true) {}
            assertEquals(725, mix.originMs)
            fun average(ms: Int, channel: Int): Int {
                val bytes = ByteArray(4800 * 4)
                val value = mix.data.readAt(44L + ms * 48 * 4, bytes, 0, bytes.size)
                assertEquals(bytes.size, value)
                val samples = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                return (0 until 4800).sumOf { abs(samples[it * 2 + channel].toInt()) } / 4800
            }
            assertTrue(average(200, 0) > 1000)
            assertTrue(average(200, 1) < 150)
            assertTrue(average(800, 0) > 1000)
            assertTrue(average(800, 1) > 1000)
            assertTrue(average(1700, 0) > 1000)
            assertTrue(average(1700, 1) < 150)
            mix.data.close()
        } finally {
            clearTestAudio()
        }
        Unit
    }
}
