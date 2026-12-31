package com.harroyuz.bemanichartviewer.player

import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.preferenceKey

/** Check every required stem. A cached backing URL alone cannot play a combined GTDR track. */
internal fun cachedMusic(
    cue: Music,
    hasAudio: (Music) -> Boolean,
    hasKeys: (Music) -> Boolean,
): Boolean = when (cue) {
    is Music.Video -> false
    is Music.Ensemble, is Music.Instrument -> hasKeys(cue)
    is Music.Link -> hasAudio(cue) && (!cue.backing || cue.band?.let { id ->
        hasKeys(if (cue.instrument != null) Music.Instrument(id, cue.instrument, cue.startMs)
            else Music.Ensemble(id, cue.startMs, cue.focus))
    } == true)
    else -> hasAudio(cue)
}

internal fun availableLocally(cue: Music) =
    ((cue is Music.Recording || cue is Music.Ensemble) && RecentWave.has(cue)) || cachedMusic(cue,
        hasAudio = { AudioFiles.buffered(it) || AudioFiles.url(it)?.let(AudioFiles.bgm::has) == true },
        hasKeys = { AudioFiles.keys?.available(it) == true },
    )

/**
 * A chart-specific local recording belongs only to the current chart. The last explicitly
 * selected whole-song source is shared across difficulties; an older chart-only choice may
 * be used as migration fallback. Never include another chart's local file among candidates.
 */
internal fun initialAudio(
    choices: List<Music>, recording: Music.Video?, custom: Music.Link?, chartLink: Music.Link?,
    preference: String?, chartScoped: Boolean, songPreference: String? = null,
): Music? {
    val ordinary = listOfNotNull(recording, custom) + choices
    if (!chartScoped) return ordinary.firstOrNull { it.preferenceKey == preference }
        ?: choices.firstOrNull() ?: custom ?: recording
    if (chartLink != null && chartLink.preferenceKey == preference) return chartLink
    return ordinary.firstOrNull { it.preferenceKey == songPreference }
        ?: ordinary.firstOrNull { it.preferenceKey == preference }
        ?: chartLink ?: choices.firstOrNull() ?: custom ?: recording
}

/** Keep the preferred recording first, then complete songs, ensemble, single instrument and short preview. */
internal fun cachedChoices(
    preferred: Music?, custom: Music.Link?, choices: List<Music>, available: (Music) -> Boolean,
): List<Music> {
    // A partially cleared ensemble can still use the selected instrument together with a local BGM.
    val fallback = custom?.takeIf { it.backing && it.instrument == null }?.let { backing ->
        choices.filterIsInstance<Music.Instrument>().firstOrNull { it.id == backing.band }
            ?.let { backing.copy(instrument = it.style, focus = null) }
    }
    return (listOfNotNull(preferred, custom, fallback) + choices)
        .distinct().filter { it !is Music.Video && available(it) }
        .sortedBy {
            when {
                it == preferred -> 0
                it == fallback && preferred == custom -> 0
                it is Music.Ensemble -> 2
                it is Music.Instrument -> 3
                it is Music.Excerpt -> 4
                else -> 1
            }
        }
}
