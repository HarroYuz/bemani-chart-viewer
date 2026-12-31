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

/** No automatic fallback from the current-chart opt-in to a different arrangement. */
internal fun cachedChartChoice(preferred: Music?, available: (Music) -> Boolean): List<Music> =
    listOfNotNull(preferred).filter { it !is Music.Video && available(it) }

internal fun availableLocally(cue: Music) =
    ((cue is Music.Recording || cue is Music.Ensemble) && RecentWave.has(cue)) || cachedMusic(cue,
        hasAudio = { AudioFiles.buffered(it) || AudioFiles.url(it)?.let(AudioFiles.bgm::has) == true },
        hasKeys = { AudioFiles.keys?.available(it) == true },
    )

/**
 * A GTDR chart has no difficulty-matched GD Data stem. In chart-scoped mode, only a locally
 * bound file or a source explicitly chosen for THIS chart may automatically become selected.
 * The song-scoped preference still applies as before to all the other games.
 */
internal fun initialAudio(
    choices: List<Music>, recording: Music.Video?, custom: Music.Link?, chartLink: Music.Link?,
    preference: String?, chartScoped: Boolean,
): Music? = (listOfNotNull(recording, chartLink, custom) + choices)
    .firstOrNull { it.preferenceKey == preference }
    ?: if (chartScoped) chartLink else choices.firstOrNull() ?: custom ?: recording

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
                it == preferred && it !is Music.Excerpt -> 0
                it == fallback && preferred == custom -> 0
                it is Music.Ensemble -> 2
                it is Music.Instrument -> 3
                it is Music.Excerpt -> 4
                else -> 1
            }
        }
}
