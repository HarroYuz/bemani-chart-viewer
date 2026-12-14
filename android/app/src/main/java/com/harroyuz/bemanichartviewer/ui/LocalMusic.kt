package com.harroyuz.bemanichartviewer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.harroyuz.bemanichartviewer.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberLocalMusic(game: Game, style: Style? = null, visible: Boolean = true): MusicAvailability {
    val context = LocalContext.current
    return produceState(MusicAvailability.EMPTY, game, style, visible) {
        if (visible) value = withContext(Dispatchers.IO) {
            MusicAvailability.create(game, style, AudioFiles.bgm.ids(), AudioFiles.keys?.parts().orEmpty(),
                context.getSharedPreferences("music-sources", 0).all)
        }
    }.value
}
