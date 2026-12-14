package com.harroyuz.bemanichartviewer.player

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.*

/**
 * Fit an entire recording against timed note heads, in 4 ms bins. A note at time t
 * should line up with an attack at t - offset. All BPM/stop logic stays in each chart.
 */
internal object Alignment {
    private const val STEP = 4
    private const val LIMIT = 8000 / STEP

    data class Estimate(val startMs: Int, val confident: Boolean)

    suspend fun estimate(wave: Wave, notesMs: IntArray, allowIntro: Boolean = false): Estimate {
        if (notesMs.size < 16 || wave.frames < wave.rate * 10) return Estimate(0, false)
        val attack = onsets(wave)
        return match(attack, notesMs, allowIntro)
    }

    /** Weight changing energy at several frequencies, rather than choosing the loudest passage. */
    internal suspend fun onsets(wave: Wave): DoubleArray {
        val count = (wave.frames.toLong() * 250 / wave.rate).toInt()
        val bands = Array(4) { DoubleArray(count) }
        var prev = 0.0
        var low = 0.0
        var mid = 0.0
        val k1 = 1 - exp(-2 * PI * 180 / wave.rate)
        val k2 = 1 - exp(-2 * PI * 2400 / wave.rate)
        var index = 0
        for (bin in 0 until count) {
            if (bin % 256 == 0) currentCoroutineContext().ensureActive()
            val end = (bin + 1) * wave.rate / 250
            var a = 0.0; var b = 0.0; var c = 0.0; var d = 0.0
            while (index < end) {
                val value = (wave.sample(index, 0) + wave.sample(index, 1)) * (1.0 / 65536)
                low += k1 * (value - low)
                mid += k2 * (value - mid)
                a += abs(low)
                b += abs(mid - low)
                c += abs(value - mid)
                d += abs(value - prev)
                prev = value
                index++
            }
            bands[0][bin] = ln(1 + a * 3)
            bands[1][bin] = ln(1 + b * 4)
            bands[2][bin] = ln(1 + c * 8)
            bands[3][bin] = ln(1 + d * 8)
        }
        val raw = DoubleArray(count)
        for (band in bands) {
            for (i in 4 until count - 2) {
                val old = (band[i - 4] + band[i - 3] + band[i - 2] + band[i - 1]) * .25
                val new = (band[i] + band[i + 1] + band[i + 2]) / 3
                raw[i] += (new - old).coerceIn(0.0, 1.5)
            }
        }
        return raw
    }

    internal suspend fun match(attack: DoubleArray, notesMs: IntArray, allowIntro: Boolean = false): Estimate {
        val bins = notesMs.filter { it in 0..240_000 }.map { (it + 2) / STEP }.sorted()
        if (attack.size < 256 || bins.size < 16) return Estimate(0, false)
        // Suppress sustained energy, sample each nearby transient only once.
        val window = DoubleArray(15) { exp(-.5 * ((it - 7) / 2.6).pow(2)) }
        val local = DoubleArray(attack.size)
        var mean = 0.0
        for (i in attack.indices) {
            mean += attack[i] / attack.size
            for (k in -7..7) if (i + k in attack.indices) local[i] += attack[i + k] * window[k + 7]
        }
        if (mean < .00001) return Estimate(0, false)
        val center = local.average()
        val variance = local.sumOf { (it - center) * (it - center) } / local.size
        if (variance <= 1e-9) return Estimate(0, false)
        val sd = sqrt(variance)
        // A hard upper clip makes adjacent bins tie on sharp attacks, shifting the
        // selected offset toward zero. Compress outliers while keeping their maxima.
        for (i in local.indices) {
            val z = (local[i] - center) / sd
            local[i] = if (z > 3.0) 3.0 + ln1p(z - 3.0) else max(-1.0, z)
        }
        val times = bins.distinct().toIntArray()
        if (times.size < 16) return Estimate(0, false)
        val weights = DoubleArray(times.size)
        var n = 0
        for (i in times.indices) {
            val start = n
            while (n < bins.size && bins[n] == times[i]) n++
            val gap = if (i == 0) 250 else times[i] - times[i - 1]
            weights[i] = sqrt((n - start).toDouble()) * if (gap > 100) 2.2 else if (gap > 42) 1.35 else 1.0
        }
        val sum = weights.sum()
        // Player recordings can have a title screen before the chart starts. Limit the extra
        // search by the length of the recording after its last required note.
        val lead = if (allowIntro) (attack.size - times.last() + 1000 / STEP).coerceIn(LIMIT, 60_000 / STEP) else LIMIT
        val score = DoubleArray(lead + LIMIT + 1)
        for (lag in -lead..LIMIT) {
            if (lag % 128 == 0) currentCoroutineContext().ensureActive()
            var total = 0.0
            for (i in times.indices) {
                val frame = times[i] - lag
                total += weights[i] * if (frame in local.indices) local[frame] else -1.0
            }
            // Small prior for count-ins shorter than a few seconds. Never force two different cuts to fit.
            score[lag + lead] = total / sum - .008 * min(abs(lag), LIMIT) * STEP / 1000
        }
        val best = score.indices.maxBy { score[it] }
        val second = score.indices.filter { abs(it - best) >= 15 }.maxOf { score[it] }
        return Estimate((best - lead) * STEP, score[best] > .18 && score[best] - second > .022)
    }
}
