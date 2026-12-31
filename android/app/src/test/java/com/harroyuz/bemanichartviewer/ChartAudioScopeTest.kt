package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.chartAudioScope
import com.harroyuz.bemanichartviewer.data.preferenceKey
import com.harroyuz.bemanichartviewer.player.cachedChartChoice
import com.harroyuz.bemanichartviewer.player.initialAudio
import com.harroyuz.bemanichartviewer.player.timingKey
import org.junit.Assert.*
import org.junit.Test

class ChartAudioScopeTest {
    private val song = "GTDR-9999"
    private val shared = Music.Ensemble("9999", 725, focus = Style.DRUM)
    private val video = Music.Video("example0001", "MAS")
    private val whole = Music.Link("content://user/document/whole", false)
    private val advScope = requireNotNull(chartAudioScope(song, Style.DRUM, "adv"))
    private val extScope = requireNotNull(chartAudioScope(song, Style.DRUM, "ext"))
    private val custom = Music.Link("content://user/document/chart", false, chartScope = advScope)

    @Test fun chartBindingsAndTimingSeparateDifficultyAndInstrument() {
        val guitar = requireNotNull(chartAudioScope(song, Style.GUITAR, "adv"))
        val bass = requireNotNull(chartAudioScope(song, Style.BASS, "adv"))
        assertEquals(4, setOf(advScope, extScope, guitar, bass).size)
        assertNull(chartAudioScope("IIDX-song", Style.DRUM, "adv"))
        assertNull(chartAudioScope(song, Style.VOLTEX, "adv"))
        assertNull(chartAudioScope(song, Style.DRUM, ""))
        assertNotEquals(timingKey(song, custom), timingKey(song, custom.copy(chartScope = extScope)))
        assertNotEquals(timingKey(song, custom), timingKey(song, custom.copy(chartScope = guitar)))
        assertNotEquals(timingKey(song, custom), timingKey(song, custom.copy(chartScope = null)))
        assertEquals("chart-local", custom.preferenceKey)
        assertEquals("link", whole.preferenceKey)
        // Whole-track preferences and trim don't change when introducing chart bindings.
        assertEquals("$song-ensemble-9999", timingKey(song, shared))
    }

    @Test fun unboundChartNeverAutomaticallyChoosesSharedArrangement() {
        val available = listOf(shared, video)
        assertNull(initialAudio(available, video, whole, null, null, chartScoped = true))
        assertTrue(cachedChartChoice(null) { true }.isEmpty())
        assertSame(custom, initialAudio(available, video, whole, custom, null, chartScoped = true))
        assertEquals(listOf(custom), cachedChartChoice(custom) { true })
        assertTrue(cachedChartChoice(custom) { false }.isEmpty())
        // An explicit per-chart opt-in is possible, but does not fall back to a different source.
        assertSame(shared, initialAudio(available, video, whole, custom, "ensemble", chartScoped = true))
        assertEquals(listOf(shared), cachedChartChoice(shared) { true })
        assertTrue(cachedChartChoice(shared) { false }.isEmpty())
        assertTrue(cachedChartChoice(video) { true }.isEmpty())
        // Different difficulty has no opt-in and no bound file.
        assertNull(initialAudio(available, video, whole, null, null, chartScoped = true))
    }

    @Test fun nonGtDrChartKeepsOriginalDefaultAndSharedPreferences() {
        val available = listOf(shared, video)
        assertSame(shared, initialAudio(available, video, whole, null, null, chartScoped = false))
        assertSame(whole, initialAudio(available, video, whole, null, "link", chartScoped = false))
        assertSame(video, initialAudio(available, video, whole, null, video.preferenceKey, chartScoped = false))
    }
}
