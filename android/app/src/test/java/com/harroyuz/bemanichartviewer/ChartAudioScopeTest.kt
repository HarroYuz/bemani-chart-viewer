package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.chartAudioScope
import com.harroyuz.bemanichartviewer.data.preferenceKey
import com.harroyuz.bemanichartviewer.player.cachedChoices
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

    @Test fun lastSongChoiceRestoresCachedAudioAcrossDifficultyWithoutSharingChartFile() {
        val available = listOf(shared, video)
        assertSame(shared, initialAudio(available, video, whole, null, null, chartScoped = true))
        assertEquals(listOf(shared), cachedChoices(null, null, available) { true })
        assertSame(custom, initialAudio(available, video, whole, custom, "chart-local",
            chartScoped = true, songPreference = "ensemble"))
        assertSame(whole, initialAudio(available, video, whole, custom, "ensemble",
            chartScoped = true, songPreference = "link"))
        // The old explicitly selected scoped ordinary track is a migration fallback, not an
        // override for the latest song preference.
        assertSame(shared, initialAudio(available, video, whole, custom, "ensemble",
            chartScoped = true))
        // The other difficulty has no local chart file but still inherits the whole song.
        assertSame(whole, initialAudio(available, video, whole, null, null,
            chartScoped = true, songPreference = "link"))
        assertEquals(listOf(custom, shared), cachedChoices(custom, null, available) { true })
        assertEquals(listOf(shared), cachedChoices(custom, null, available) { it == shared })
        assertTrue(cachedChoices(custom, null, available) { false }.isEmpty())
        assertTrue(cachedChoices(video, null, listOf(video)) { true }.isEmpty())
    }

    @Test fun nonGtDrChartKeepsOriginalDefaultAndSharedPreferences() {
        val available = listOf(shared, video)
        assertSame(shared, initialAudio(available, video, whole, null, null, chartScoped = false))
        assertSame(whole, initialAudio(available, video, whole, null, "link", chartScoped = false))
        assertSame(video, initialAudio(available, video, whole, null, video.preferenceKey, chartScoped = false))
    }
}
