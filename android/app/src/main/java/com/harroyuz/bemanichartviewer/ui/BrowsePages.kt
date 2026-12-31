package com.harroyuz.bemanichartviewer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.createChildTransition
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.LibraryStore
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.iidxchartviewer.app.AppDestination
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.iidxchartviewer.ui.components.RetainedPage
import com.harroyuz.iidxchartviewer.ui.motion.BrowseMotion
import com.harroyuz.iidxchartviewer.ui.motion.LocalBrowseMotion
import com.harroyuz.iidxchartviewer.ui.motion.RetainedVisibilityScope

/** Inactive retained pages must not intercept Back, even though they keep their scroll state. */
internal val LocalBcvPageInteractive = staticCompositionLocalOf { true }
internal val LocalBcvVisualEffectsDisabled = staticCompositionLocalOf { false }
internal fun bcvSongMotionKey(game: Game, song: Track) = "${game.name}:${song.id}"
internal fun bcvDifficultyMotionKey(songKey: String, sheet: Sheet) =
    "difficulty:$songKey:${sheet.style.name}:${sheet.code}"

private data class BcvBrowsePage(val selection: Pair<Track, Sheet>?) {
    // Switching difficulty doesn't create a second player; PlayerPage's chart key owns its disposal.
    val key get() = if (selection == null) "browser" else "player"
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalTransitionApi::class)
@Composable
internal fun BrowsePages(library: LibraryModel.Library, store: LibraryStore, destination: AppDestination,
                         selected: Pair<Track, Sheet>?, iidx: AppViewModel) {
    val pages = rememberSaveableStateHolder()
    val currentPage = BcvBrowsePage(selected)
    val visualEffectsDisabled = iidx.visualEffectsDisabled
    CompositionLocalProvider(LocalBcvVisualEffectsDisabled provides visualEffectsDisabled) {
    SharedTransitionLayout(Modifier.fillMaxSize().clipToBounds()) {
        val pageTransition = updateTransition(currentPage, label = "bcv-browse")
        val browserParticipating = pageTransition.currentState.key == "browser" ||
            pageTransition.targetState.key == "browser"
        val browserAtRest = pageTransition.currentState.key == "browser" &&
            pageTransition.targetState.key == "browser"
        val betweenDetails = pageTransition.currentState.key == "player" &&
            pageTransition.targetState.key == "player"
        val browserVisibility = pageTransition.createChildTransition(label = "bcv-retained-browser") {
            if (it.key == "browser") EnterExitState.Visible else EnterExitState.PostExit
        }
        val browserScope = remember(browserVisibility) { RetainedVisibilityScope(browserVisibility) }
        val movingSongKey = (pageTransition.targetState.selection ?: pageTransition.currentState.selection)
            ?.let { bcvSongMotionKey(library.type, it.first) }
        CompositionLocalProvider(
            LocalBrowseMotion provides if (visualEffectsDisabled || !browserParticipating) null
                else BrowseMotion(this, browserScope, false, movingSongKey),
            LocalBcvPageInteractive provides browserAtRest,
        ) {
            RetainedPage(visible = browserParticipating, interactive = browserAtRest) {
                pages.SaveableStateProvider(destination.name) {
                    when (destination) {
                        AppDestination.CATALOG -> Browser(library, store, visualEffectsDisabled)
                        AppDestination.HISTORY -> ScorePage(library, store, iidx)
                        AppDestination.BEST -> BestPage(library, store, iidx)
                        AppDestination.RADAR -> VoltexRadarPage(library, store, iidx)
                        AppDestination.SETTINGS -> Unit
                    }
                }
            }
        }
        pageTransition.AnimatedContent(
            contentKey = { it.key },
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (visualEffectsDisabled || (initialState.key == "player" && targetState.key == "player")) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(147, delayMillis = 60)) togetherWith fadeOut(tween(120))
                }.using(null)
            },
        ) { page ->
            val selection = page.selection ?: return@AnimatedContent
            val active = currentPage.selection == selection
            CompositionLocalProvider(LocalBrowseMotion provides if (visualEffectsDisabled) null
                else BrowseMotion(this@SharedTransitionLayout, this, betweenDetails)) {
                Box(Modifier.fillMaxSize().then(if (active) Modifier else Modifier.clearAndSetSemantics { }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    })) {
                    // Do not keep an outgoing chart/audio transport alive for the exit animation.
                    // Only the header and surface continue to participate in shared motion.
                    PlayerPage(library, store, selection.first, selection.second, visualEffectsDisabled, active = active)
                }
            }
        }
    }
    }
}
