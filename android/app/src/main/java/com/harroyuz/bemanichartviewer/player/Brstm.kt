package com.harroyuz.bemanichartviewer.player

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes a single pass of mono/stereo DSP ADPCM. Community tracks can contain a
 * loop point for continuous playback. Chart playback stops at the end of the timeline.
 * Format reference: https://www.mkwiiki.org/wiki/BRSTM
 */
internal object Brstm {
    suspend fun decode(bytes: ByteArray): Wave {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        fun u8(at: Int) = b.get(at).toInt() and 255
        fun u16(at: Int) = b.getShort(at).toInt() and 65535
        fun field(at: Int, range: IntRange) = b.getInt(at).also { require(it in range) }
        require(bytes.size in 128..16_777_216 && b.getInt(0) == 0x5253544d && u16(4) == 0xfeff)
        val head = field(16, 40..bytes.size - 32)
        require(b.getInt(head) == 0x48454144)
        val base = head + 8
        fun ref(at: Int) = base + field(at + 4, 0..bytes.size - base - 4)
        val info = ref(base)
        val channelTable = ref(base + 16)
        val channels = u8(info + 2)
        val rate = u16(info + 4)
        require(u8(info) == 2 && channels in 1..2 && u8(channelTable) == channels && rate in 8000..48000)
        val samples = field(info + 12, 1..180 * rate)
        val data = field(info + 16, base..bytes.size - 1)
        val count = field(info + 20, 1..8192)
        val stride = field(info + 24, 1..1_048_576)
        val perBlock = field(info + 28, 1..2_000_000)
        val lastSamples = field(info + 36, 1..perBlock)
        val lastStride = field(info + 40, 1..stride)
        require((count - 1L) * perBlock + lastSamples == samples.toLong())
        require(data + (count - 1L) * channels * stride + (channels - 1) * lastStride < bytes.size)
        val coeff = Array(channels) { channel ->
            val parameters = ref(ref(channelTable + 4 + channel * 8))
            IntArray(16) { b.getShort(parameters + 2 * it).toInt() }
        }
        val recent = IntArray(channels)
        val previous = IntArray(channels)
        val pcm = PcmWriter(rate)
        for (block in 0 until count) {
            currentCoroutineContext().ensureActive()
            val final = block == count - 1
            val length = if (final) lastSamples else perBlock
            val bytesPerChannel = if (final) lastStride else stride
            val pos = data + block * channels * stride
            val encoded = ((length + 13) / 14 - 1) * 8 + 1 + ((length - 1) % 14 + 2) / 2
            require(encoded <= bytesPerChannel && pos + (channels - 1) * bytesPerChannel + encoded <= bytes.size)
            for (frame in 0 until length step 14) {
                val first = pos + frame / 14 * 8
                val leftHeader = u8(first)
                val rightHeader = if (channels == 2) u8(first + bytesPerChannel) else leftHeader
                require(leftHeader < 128 && rightHeader < 128)
                for (n in 0 until minOf(14, length - frame)) {
                    for (ch in 0 until channels) {
                        val header = if (ch == 0) leftHeader else rightHeader
                        val predictor = (header ushr 4) * 2
                        val packed = u8(first + ch * bytesPerChannel + 1 + n / 2)
                        val nibble = if (n and 1 == 0) packed ushr 4 else packed and 15
                        val residual = ((nibble xor 8) - 8) shl (header and 15)
                        val predicted = coeff[ch][predictor].toLong() * recent[ch] +
                            coeff[ch][predictor + 1].toLong() * previous[ch]
                        val value = residual + ((predicted + 1024) shr 11).toInt()
                        previous[ch] = recent[ch]
                        recent[ch] = value.coerceIn(-32768, 32767)
                    }
                    pcm.append(recent[0], recent[channels - 1])
                }
            }
        }
        return pcm.wave()
    }
}

/** Bounded stereo PCM, using one second per block so a long recording never requires a contiguous allocation. */
internal class PcmWriter(private val rate: Int, private val reuse: Wave? = null) {
    private val blocks = ArrayList<ByteArray>()
    private var frames = 0
    private lateinit var target: ByteArray
    init { require(rate in 8000..48000 && (reuse == null || reuse.rate == rate)) }

    fun append(left: Int, right: Int) {
        val offset = frames % rate * 4
        if (offset == 0) {
            require(blocks.size < 180)
            target = reuse?.block(blocks.size) ?: ByteArray(rate * 4)
            blocks.add(target)
        }
        target[offset] = left.toByte()
        target[offset + 1] = (left shr 8).toByte()
        target[offset + 2] = right.toByte()
        target[offset + 3] = (right shr 8).toByte()
        frames++
    }

    fun wave(): Wave {
        require(frames > 0)
        return Wave(frames * 4, blocks, rate)
    }
}
