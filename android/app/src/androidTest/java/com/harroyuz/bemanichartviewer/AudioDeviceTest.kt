package com.harroyuz.bemanichartviewer

import android.content.Context
import android.content.ContextWrapper
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.player.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Device-only codec check. Generate tones locally, with no live URL and no game audio. */
@SdkSuppress(minSdkVersion = 29)
class AudioDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun instrument(): ByteArray {
        val path = File.createTempFile("keys", ".ogg", context.cacheDir)
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
        val muxer = MediaMuxer(path.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, 48000, 2)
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
                        codec.queueInputBuffer(index, 0, n * 4, cursor * 1_000_000L / 48000,
                            if (eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        cursor += n
                    }
                }
                val out = codec.dequeueOutputBuffer(info, 2000)
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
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

    private fun backing(): ByteArray {
        val pcm = PcmWriter(44100)
        repeat(44100) { i -> pcm.append(0, (sin(2 * PI * 660 * i / 44100) * 8000).toInt()) }
        val wave = pcm.wave()
        return ByteArray(wave.length).also { wave.read(0, it, 0, it.size) }
    }

    @Test fun encryptedBackingAndThreeOpusPartsShareOneClock() = runBlocking {
        val root = File(context.cacheDir, "audio-instrumentation").apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getFilesDir() = root
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("test-$name", mode)
        }
        AudioFiles.initialize(isolated)
        val id = "999999"
        val url = "https://example.invalid/test.wav"
        val owner = "GTDR-$id"
        try {
            val keys = instrument()
            for (part in Game.GTDR.modes) assertTrue(AudioFiles.keys!!.put(id, part, keys))
            val raw = backing()
            assertTrue(AudioFiles.bgm.put(url, owner, raw))
            val prefs = isolated.getSharedPreferences("audio-cache", 0)
            val restored = BgmCache(File(root, "bgm-cache-v1"), { AudioKey(prefs).value })
            assertArrayEquals(raw, restored.get(url))
            val mix = Music.Link(url, true, 725, id, adjustmentMs = 500)
                .openAudio(owner, null, { intArrayOf() }) {}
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
            AudioFiles.clear()
            root.deleteRecursively()
            context.deleteSharedPreferences("test-audio-cache")
        }
        Unit
    }
}
