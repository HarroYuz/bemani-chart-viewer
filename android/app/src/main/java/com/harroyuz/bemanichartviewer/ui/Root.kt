package com.harroyuz.bemanichartviewer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.MusicIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.harroyuz.iidxchartviewer.app.AppDestination
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.iidxchartviewer.ui.AppRoute
import com.harroyuz.iidxchartviewer.ui.components.ToastCard
import com.harroyuz.iidxchartviewer.ui.theme.*

internal val Game.accent get() = when (this) {
    Game.IIDX -> Purple
    Game.DDR -> Color(0xFF086CB8)
    Game.GTDR -> Color(0xFF087568)
    Game.SDVX -> Color(0xFFAC376E)
}

@Composable
internal fun Root(iidx: AppViewModel, model: LibraryModel) {
    val state = rememberSaveableStateHolder()
    val favorites = model.libraries.mapValues { it.value.stars }
    val iidxStars = iidx.favoriteSongKeys
    val charts = iidx.appState.charts
    val groups = iidx.appState.songGroups
    LaunchedEffect(favorites, iidxStars, charts, groups) {
        withContext(Dispatchers.IO) {
            val others = buildSet {
                favorites.forEach { (game, ids) -> ids.forEach { add("$game-$it") } }
            }
            val starred = if (charts.isEmpty() || groups.isEmpty()) null else buildSet<String> {
                val ids = groups.asSequence().filter { it.key in iidxStars }.flatMap { it.chartIds }.toSet()
                if (ids.isNotEmpty()) charts.forEach { chart ->
                    if (chart.id in ids) add("IIDX-${MusicIndex.slug(chart) ?: chart.id}")
                }
            }
            AudioFiles.updateFavorites(others, starred)
        }
    }
    val game = model.game
    val destination = game.destinationFor(iidx.destination)
    val owner = iidx.appState.bjmUser?.id
    LaunchedEffect(owner, iidx.localDataLoading) {
        if (!iidx.localDataLoading) model.bindScores(owner)
    }
    val library = model.libraries[game]
    val selected = library?.selection
    val detail = selected != null || iidx.selectedSong != null || iidx.selectedChart != null
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val effect = if (iidx.visualEffectsDisabled) 0 else 160
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = game.accent)) {
        Scaffold(containerColor = Background, bottomBar = {
            if (!detail) NavigationBar(containerColor = CardSurface, tonalElevation = 0.dp) {
                game.tabs().forEach { tab ->
                    val label = game.navLabel(tab)
                    NavigationBarItem(selected = destination == tab, onClick = {
                        focus.clearFocus()
                        iidx.navigate(tab)
                    }, icon = { NavIcon(tab) }, label = { Text(label, Modifier.fitLabel(), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = game.accent.copy(alpha = .13f),
                            selectedIconColor = game.accent, selectedTextColor = game.accent))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                if (!detail) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Panel).padding(4.dp).selectableGroup()) {
                        Game.entries.forEach { tab ->
                            val active = game == tab
                            val color by animateColorAsState(if (active) tab.accent else Color.Transparent,
                                tween(effect), label = "game")
                            val ink by animateColorAsState(if (active) Color.White else Muted, tween(effect), label = "ink")
                            Row(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp))
                                .background(color).selectable(active, role = Role.Tab) {
                                    focus.clearFocus()
                                    iidx.navigate(tab.destinationFor(destination))
                                    model.select(tab)
                                }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.padding(horizontal = 5.dp).fitLabel(),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    GameMark(tab, ink)
                                    Spacer(Modifier.width(5.dp))
                                    Text(tab.title, color = ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    val sharedPage = library == null || destination == AppDestination.SETTINGS
                    state.SaveableStateProvider(if (sharedPage) Game.IIDX.name else game.name) {
                        if (library == null || destination == AppDestination.SETTINGS) {
                            CompositionLocalProvider(LocalLibraries provides model) { AppRoute(iidx) }
                        } else {
                            BackHandler {
                                when {
                                    selected != null -> library.close()
                                    destination != AppDestination.CATALOG -> iidx.navigate(AppDestination.CATALOG)
                                    else -> iidx.requestExit()
                                }
                            }
                            LaunchedEffect(game) { library.refresh(force = false) }
                            val pages = rememberSaveableStateHolder()
                            if (selected != null) PlayerPage(library, model.store, selected.first, selected.second, iidx.visualEffectsDisabled)
                            else pages.SaveableStateProvider(destination.name) {
                                when (destination) {
                                    AppDestination.CATALOG -> Browser(library, model.store, iidx.visualEffectsDisabled)
                                    AppDestination.HISTORY -> ScorePage(library, model.store, iidx)
                                    AppDestination.BEST -> BestPage(library, model.store, iidx)
                                    AppDestination.RADAR -> VoltexRadarPage(library, model.store, iidx)
                                    AppDestination.SETTINGS -> Unit
                                }
                            }
                            iidx.message?.let { ToastCard(it, iidx::dismissMessage, Modifier.align(Alignment.BottomCenter)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameMark(game: Game, ink: Color) {
    Canvas(Modifier.size(16.dp)) {
        val unit = size.width / 16
        fun line(x: Int, y: Int, u: Int, v: Int) =
            drawLine(ink, Offset(x * unit, y * unit), Offset(u * unit, v * unit), 1.8f * unit, StrokeCap.Round)
        when (game) {
            Game.IIDX -> {
                drawCircle(ink, 4 * unit, Offset(4.5f * unit, 8 * unit), style = Stroke(1.6f * unit))
                line(12, 3, 12, 12)
                line(15, 3, 15, 12)
            }
            Game.DDR -> {
                line(8, 2, 8, 14)
                line(2, 8, 8, 2)
                line(8, 2, 14, 8)
            }
            Game.GTDR -> {
                line(2, 6, 2, 10)
                line(6, 2, 6, 14)
                line(10, 5, 10, 11)
                line(14, 4, 14, 12)
            }
            Game.SDVX -> {
                drawPath(Path().apply {
                    moveTo(1 * unit, 14 * unit)
                    lineTo(5 * unit, 6 * unit)
                    lineTo(11 * unit, 10 * unit)
                    lineTo(15 * unit, 2 * unit)
                }, ink, style = Stroke(2 * unit))
            }
        }
    }
}
