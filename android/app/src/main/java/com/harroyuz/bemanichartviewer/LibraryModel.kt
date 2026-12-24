package com.harroyuz.bemanichartviewer

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.ScoreShelf
import com.harroyuz.iidxchartviewer.data.remote.bjm.BjmClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class LibraryModel(application: Application) : AndroidViewModel(application) {
    val store = LibraryStore(application)
    private val prefs = application.getSharedPreferences("library", 0)
    var game by mutableStateOf(Game.entries.find { it.name == prefs.getString("game", null) } ?: Game.IIDX)
        private set

    private val client = BjmClient(application)
    val libraries = Game.entries.filterNot { it == Game.IIDX }.associateWith { Library(it) }
    fun bindScores(owner: String?, requested: Game? = null) {
        libraries.forEach { (game, library) -> library.scores.bind(owner, game == requested) }
    }

    fun select(next: Game) {
        game = next
        prefs.edit().putString("game", game.name).apply()
    }

    inner class Library(val type: Game) {
        var style by mutableStateOf(type.modes.find { it.name == prefs.getString("style-$type", null) } ?: type.modes.first())
            private set
        var stars by mutableStateOf(prefs.getStringSet("stars-$type", null).orEmpty().toSet())
            private set
        var source by mutableStateOf<Source?>(null)
            private set
        val scores = ScoreShelf(type, getApplication(), viewModelScope, client,
            loadingCatalog = { status != null }, tracks = { source?.tracks.orEmpty() })
        var status by mutableStateOf<String?>(null)
            private set
        var error by mutableStateOf<String?>(null)
            private set
        var selection by mutableStateOf<Pair<Track, Sheet>?>(null)
            private set

        fun switch(next: Style) {
            style = next
            prefs.edit().putString("style-$type", next.name).apply()
        }

        fun favorite(id: String) {
            stars = if (id in stars) stars - id else stars + id
            prefs.edit().putStringSet("stars-$type", stars).apply()
        }

        fun open(song: Track, sheet: Sheet) { selection = song to sheet }
        fun close() { selection = null }

        fun refresh(force: Boolean = true) {
            if (status != null || (!force && source?.fresh == true)) return
            status = "读取曲库…"
            error = null
            viewModelScope.launch {
                try {
                    if (source == null) {
                        source = store.local(type)
                        scores.rebuild()
                    }
                    if (force || source?.fresh != true) {
                        status = "同步 ${type.source}…"
                        source = store.refresh(type) { stage -> viewModelScope.launch { status = stage } }
                        scores.rebuild()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = (if (source == null) "曲库加载失败" else "刷新失败，已保留本地曲库") +
                        " · " + (e.message ?: "请检查网络")
                } finally {
                    status = null
                }
            }
        }
    }
}
