package com.harroyuz.bemanichartviewer.player

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.AudioFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.abs

/**
 * Interleaved 48 kHz stereo in one-second blocks. Each part starts at sample zero.
 * Mix into the same blocks, so decoding another part does not allocate another whole song.
 */
internal class BandMix(focus: Style? = null) {
    // Either three equal thirds, or 50% foreground + 25% for each other instrument.
    // The focused part gains ~3.5 dB versus the equal mix and ~6 dB versus each
    // background stem. The weights sum to one so even full-scale in-phase PCM
    // cannot clip; no extra PCM buffers or destructive limiting are needed.
    private val foreground = focus?.let {
        Game.GTDR.modes.indexOf(it).also { index -> require(index >= 0) }
    }

    private val blocks = ArrayList<ByteArray>()
    private var samples = 0
    private var parts = 0
    private var cursor = 0
    private var lastBlock = -1
    private lateinit var output: ShortBuffer

    fun add(input: ShortBuffer) {
        require(parts < 3 && input.remaining() % 2 == 0)
        while (input.hasRemaining()) {
            val index = cursor / BLOCK
            require(index < 180) { "合奏音轨超长" }
            if (index != lastBlock) {
                if (index == blocks.size) blocks.add(ByteArray(BLOCK * 2))
                output = ByteBuffer.wrap(blocks[index]).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                lastBlock = index
            }
            val start = cursor % BLOCK
            val finish = minOf(BLOCK, start + input.remaining())
            for (i in start until finish) {
                val value = input.get().toInt()
                val weighted = if (foreground == null) value / 3
                    else value / (if (parts == foreground) 2 else 4)
                output.put(i, (output.get(i) + weighted).toShort())
            }
            cursor += finish - start
        }
    }

    fun finishPart() {
        require(cursor > 0 && (parts == 0 || abs(cursor - samples) <= BLOCK / 10)) { "乐器分轨时长不一致" }
        samples = maxOf(cursor, samples)
        cursor = 0
        parts++
    }

    fun wav(): Wave {
        require(parts == 3 && cursor == 0)
        return Wave(samples * 2, blocks)
    }

    private companion object { const val BLOCK = 48_000 * 2 }
}

/** A seekable WAVE stream. Only the 44-byte header is created in addition to the PCM data. */
internal class Wave(private val size: Int, private val blocks: List<ByteArray>, val rate: Int = 48_000) {
    private val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray())
        putInt(size + 36)
        put("WAVEfmt ".toByteArray())
        putInt(16)
        putShort(1)
        putShort(2)
        putInt(rate)
        putInt(rate * 4)
        putShort(4)
        putShort(16)
        put("data".toByteArray())
        putInt(size)
    }.array()
    internal fun block(index: Int) = blocks.getOrNull(index)
    val frames get() = size / 4
    val length get() = size + header.size
    fun sample(frame: Int, channel: Int): Int {
        if (frame !in 0 until frames) return 0
        val block = blocks[frame / rate]
        val i = frame % rate * 4 + channel * 2
        return (block[i].toInt() and 255) or (block[i + 1].toInt() shl 8)
    }

    fun read(position: Long, buffer: ByteArray, offset: Int, count: Int): Int {
        if (count == 0) return 0
        if (position < 0 || position >= length) return -1
        var pos = position.toInt()
        val total = minOf(count, length - pos)
        var done = 0
        while (done < total) {
            val index = pos - header.size
            val src = if (index < 0) header else blocks[index / blocks.first().size]
            val start = if (index < 0) pos else index % blocks.first().size
            val n = minOf(src.size - start, total - done)
            src.copyInto(buffer, offset + done, start, start + n)
            pos += n
            done += n
        }
        return done
    }
}

internal class WaveSource(private val wave: Wave) : MediaDataSource() {
    override fun getSize() = wave.length.toLong()
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int) =
        wave.read(position, buffer, offset, size)
    override fun close() = Unit
}

/** Decode each part once, then feed a single seekable PCM stream to Android. */
private suspend fun ensemble(id: String, localOnly: Boolean, focus: Style?): Wave = withContext(Dispatchers.Default) {
    val mix = BandMix(focus)
    val requests = Game.GTDR.modes.map { style ->
        async { AudioFiles.instrument(id, style, localOnly) }
    }
    for (request in requests) {
        val bytes = request.await()
        withTimeout(45_000) {
            decodePcm(bytes) { samples, rate, channels ->
                require(rate == 48_000 && channels == 2)
                mix.add(samples)
            }
        }
        mix.finishPart()
    }
    mix.wav()
}

private suspend fun asWave(bytes: ByteArray): Wave {
    if (bytes.decodeToString(0, 4) == "RSTM") return Brstm.decode(bytes)
    var pcm: PcmWriter? = null
    withTimeout(45_000) {
        decodePcm(bytes) { samples, rate, channels ->
            val writer = pcm ?: PcmWriter(rate).also { pcm = it }
            while (samples.hasRemaining()) {
                val left = samples.get().toInt()
                val right = if (channels == 2) samples.get().toInt() else left
                writer.append(left, right)
            }
        }
    }
    return requireNotNull(pcm).wave()
}

/** Add a separate backing track to the key sounds. Never layer a complete mix over the same parts. */
internal suspend fun overlay(keys: Wave, backing: Wave, offsetMs: Int): Wave {
    val start = offsetMs * keys.rate.toLong() / 1000
    val count = maxOf(keys.frames.toLong(), start + backing.frames.toLong() * keys.rate / backing.rate)
    require(count in 1..180L * keys.rate)
    // Keys are a freshly decoded, private input here. Replace each frame after reading
    // it so a backing track never needs three complete PCM copies simultaneously.
    val out = PcmWriter(keys.rate, keys)
    for (i in 0 until count.toInt()) {
        if (i % 32768 == 0) currentCoroutineContext().ensureActive()
        val sample = if (i < start) -1 else ((i - start) * backing.rate / keys.rate).toInt()
        val left = (keys.sample(i, 0) + backing.sample(sample, 0)) / 2
        val right = (keys.sample(i, 1) + backing.sample(sample, 1)) / 2
        out.append(left, right)
    }
    return out.wave()
}

/** A focused PCM mix is distinct from another instrument's mix, but raw key caches are shared. */
internal val Music.Ensemble.waveKey get() = "keys-$id" + (focus?.let { "-${it.code}" } ?: "")

/** Keep only the last decoded public track, independent of difficulty and timing offset. */
internal object RecentWave {
    @Volatile private var recent: Pair<String, Wave>? = null

    fun clear() { recent = null }
    fun size() = recent?.second?.length?.toLong() ?: 0L
    fun forgetKeys(id: String?) {
        if (recent?.first?.let { it.startsWith("keys-") && (id == null || it == "keys-$id" || it.startsWith("keys-$id-")) } == true) clear()
    }

    fun has(cue: Music) = when (cue) {
        is Music.Recording -> recent?.first == cue.url
        is Music.CommunityTrack -> recent?.first == cue.url
        is Music.Ensemble -> recent?.first == cue.waveKey
        else -> false
    }

    suspend fun get(key: String, decode: suspend () -> Wave): Wave {
        recent?.let { if (it.first == key) return it.second }
        clear()
        val result = decode()
        currentCoroutineContext().ensureActive()
        if (result.length <= Runtime.getRuntime().maxMemory() / 5) recent = key to result
        return result
    }
}

internal data class ReadyAudio(val data: MediaDataSource, val originMs: Int, val confident: Boolean = true)

internal suspend fun Music.openAudio(
    owner: String, savedStart: Int?, notes: () -> IntArray, remeasure: Boolean = false,
    localOnly: Boolean = false, progress: (Int) -> Unit,
): ReadyAudio =
    withContext(Dispatchers.Default) {
        AudioFiles.url(this@openAudio)?.let { url ->
            withContext(Dispatchers.IO) { AudioFiles.bgm.touch(url, owner) }
        }
        when (val cue = this@openAudio) {
            is Music.Video -> error("Video uses its own visible player")
            is Music.CommunityTrack -> {
                val reference by lazy(notes)
                val preset = if (remeasure) null else CommunityTiming.start(cue.number, owner)
                val bytes = AudioFiles.community(cue, owner, progress, localOnly) { received ->
                    // A different edit can share both title and artist. Check before committing a fresh file.
                    // MPEG headers can give unreliable VBR durations, so leave those to the PCM check below.
                    val length = AudioImport.duration(received)
                    if (received.decodeToString(0, 4) == "OggS" && length != null && length > 0 && preset == null) {
                        require(fitsChart(length, reference)) { "音轨与谱面长度不符" }
                    }
                }
                progress(100)
                // Previously calibrated MP3/Ogg can play immediately from compressed, seekable bytes.
                if (savedStart != null || preset != null) {
                    ReadyAudio(AudioBuffer(bytes), savedStart ?: checkNotNull(preset))
                } else {
                    val wave = RecentWave.get(cue.url) { decodeCached(cue.url) { asWave(bytes) } }
                    require(fitsChart(wave.frames * 1000L / wave.rate, reference)) { "音轨与谱面长度不符" }
                    val estimate = Alignment.estimate(wave, reference)
                    ReadyAudio(WaveSource(wave), estimate.startMs, estimate.confident)
                }
            }
            is Music.Instrument -> ReadyAudio(AudioBuffer(AudioFiles.instrument(cue.id, cue.style, localOnly)), cue.startMs)
            is Music.Excerpt -> ReadyAudio(AudioBuffer(AudioFiles.excerpt(cue, owner, localOnly)), cue.startMs)
            is Music.Ensemble -> {
                val wave = RecentWave.get(cue.waveKey) { ensemble(cue.id, localOnly, cue.focus) }
                ReadyAudio(WaveSource(wave), cue.startMs)
            }
            is Music.Recording -> {
                val wave = RecentWave.get(cue.url) {
                    val bytes = AudioFiles.read(cue.url, owner, progress = progress, localOnly = localOnly) { it.decodeToString(0, 4) == "RSTM" }
                    decodeCached(cue.url) {
                        Brstm.decode(bytes).also {
                            require(abs(it.frames.toDouble() / it.rate - cue.seconds) < 2.0) { "录音时长已改变" }
                        }
                    }
                }
                val estimate = (cue.measuredStartMs ?: savedStart)?.let { Alignment.Estimate(it, true) }
                    ?: Alignment.estimate(wave, notes())
                ReadyAudio(WaveSource(wave), estimate.startMs, estimate.confident)
            }
            is Music.Link -> {
                RecentWave.clear()
                // Combining user-supplied BGM with a stem must never initiate a remote
                // stem download or fetch a remote backing for the sake of overlay.
                val instrument = if (cue.backing) requireNotNull(cue.backingKeys()) { "无选定乐器分轨" } else null
                if (instrument != null) check(AudioFiles.keys?.available(instrument) == true) { "当前乐器分轨未缓存" }
                val bytes = AudioImport.open(cue, owner, progress,
                    localOnly || ((cue.backing || cue.bandAccompaniment) && !cue.url.startsWith("content://")))
                progress(100)
                if (cue.backing) {
                    val wave = decodeCached(cue.url) { asWave(bytes) }
                    val stem = requireNotNull(instrument)
                    val keys = when (stem) {
                        is Music.Ensemble -> ensemble(stem.id, localOnly = true, focus = stem.focus)
                        is Music.Instrument -> asWave(AudioFiles.instrument(stem.id, stem.style, localOnly = true))
                        else -> error("无选定乐器分轨")
                    }
                    ReadyAudio(WaveSource(overlay(keys, wave, cue.adjustmentMs)), cue.startMs)
                } else if (savedStart != null) {
                    ReadyAudio(AudioBuffer(bytes), savedStart + cue.adjustmentMs)
                } else {
                    val wave = decodeCached(cue.url) { asWave(bytes) }
                    val estimate = Alignment.estimate(wave, notes(), allowIntro = true)
                    ReadyAudio(WaveSource(wave), estimate.startMs + cue.adjustmentMs, estimate.confident)
                }
            }
        }
    }

/** Evict invalid responses so Retry can fetch a corrected file. Cancellation keeps valid data. */
private suspend fun decodeCached(url: String, decode: suspend () -> Wave): Wave {
    return try {
        decode()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        withContext(Dispatchers.IO) {
            AudioFiles.forget(url)
            AudioFiles.bgm.forget(url)
        }
        throw e
    }
}

private suspend fun decodePcm(bytes: ByteArray, consume: (ShortBuffer, Int, Int) -> Unit) {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(AudioBuffer(bytes))
        val format = extractor.getTrackFormat(0)
        val type = requireNotNull(format.getString(MediaFormat.KEY_MIME))
        require(type.startsWith("audio/"))
        extractor.selectTrack(0)
        val codec = MediaCodec.createDecoderByType(type)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var endInput = false
            var rate = 0
            var channels = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                // Drain available output immediately. Waiting for another input buffer when
                // the decoder is full adds a timeout to nearly every Opus packet.
                var queued = false
                if (!endInput) {
                    val index = codec.dequeueInputBuffer(0L)
                    if (index >= 0) {
                        queued = true
                        val input = requireNotNull(codec.getInputBuffer(index))
                        val n = extractor.readSampleData(input, 0)
                        if (n < 0) {
                            endInput = true
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(index, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val out = codec.dequeueOutputBuffer(info, if (queued) 0L else 2_000L)
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) rate = 0
                if (out < 0) continue
                try {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        if (rate == 0) {
                            val pcm = codec.outputFormat
                            channels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            rate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            require(channels in 1..2 && rate in 8000..48000)
                            require(!pcm.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                                pcm.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT)
                        }
                        val buffer = requireNotNull(codec.getOutputBuffer(out))
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        consume(buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(), rate, channels)
                    }
                } finally {
                    codec.releaseOutputBuffer(out, false)
                }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } finally {
            codec.release()
        }
    } finally {
        extractor.release()
    }
}
