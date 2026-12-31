package com.harroyuz.bemanichartviewer.player

import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.preferenceKey

/** One current-instrument cue, never an all-three ensemble beneath a user-selected BGM. */
internal fun customAudioLink(url: String, backing: Boolean, adjustment: Int, choices: List<Music>): Music.Link {
    val keys = choices.filterIsInstance<Music.Instrument>().firstOrNull()
    return Music.Link(url, backing && keys != null, keys?.startMs ?: 0, keys?.id,
        keys?.style, adjustment.coerceIn(-10000, 10000))
}

internal fun Music.Link.backingInstrument(): Music.Instrument? =
    if (backing && band != null && instrument != null) Music.Instrument(band, instrument, startMs) else null

/** Check the current instrument only. A cached BGM alone cannot play the combination. */
internal fun cachedMusic(
    cue: Music,
    hasAudio: (Music) -> Boolean,
    hasKeys: (Music) -> Boolean,
): Boolean = when (cue) {
    is Music.Video -> false
    is Music.Ensemble, is Music.Instrument -> hasKeys(cue)
    is Music.Link -> hasAudio(cue) && (!cue.backing || cue.backingInstrument()?.let(hasKeys) == true)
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
    // A missing current stem must not silence an otherwise cached user-selected BGM.
    val fallback = custom?.takeIf { it.backing }?.copy(backing = false)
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
