package com.harroyuz.bemanichartviewer.score

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.iidxchartviewer.data.remote.bjm.BjmClient
import kotlinx.coroutines.*
import java.io.File

internal enum class ScoreOrigin(val label: String) { BJM("BJM"), FILE("本地文件") }

/** One shelf per game. All state transitions run on the main thread. Network and file operations
 * capture their owner, so a delayed response cannot become the current user's score list. */
internal class ScoreShelf(
    private val game: Game, private val context: Context, private val scope: CoroutineScope,
    private val client: BjmClient, private val loadingCatalog: () -> Boolean, private val tracks: () -> List<Track>,
) {
    private val prefs = context.getSharedPreferences("library", 0)
    private val files = ScoreFiles(File(context.filesDir, "scores"))
    private var started = false
    private var operation: Job? = null
    private var indexing: Job? = null
    private var fileSnapshot by mutableStateOf<ScoreSnapshot?>(null)
    private var bjmSnapshot by mutableStateOf<ScoreSnapshot?>(null)
    var owner by mutableStateOf<String?>(null)
        private set
    var origin by mutableStateOf(ScoreOrigin.BJM)
        private set
    var board by mutableStateOf<ScoreBoard?>(null)
        private set
    var preview by mutableStateOf<ScoreSnapshot?>(null)
        private set
    var status by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    val syncedAt get() = bjmSnapshot?.updated ?: 0
    val hasFile get() = fileSnapshot != null
    val current get() = if (origin == ScoreOrigin.BJM) bjmSnapshot else fileSnapshot

    fun bind(next: String?, syncAfterLogin: Boolean = false) {
        if (started && next == owner) {
            if (syncAfterLogin && next != null) sync()
            return
        }
        started = true
        owner = next
        operation?.cancel()
        indexing?.cancel()
        bjmSnapshot = null
        preview = null
        board = null
        status = null
        launch("读取本地成绩") {
            val (savedFile, savedBjm) = withContext(Dispatchers.IO) {
                runCatching { files.read(game, null) } to runCatching { next?.let { files.read(game, it) } }
            }
            if (savedFile.isFailure || savedBjm.isFailure) {
                error = "部分成绩无法读取，可重新同步或导入。"
            }
            val local = savedFile.getOrNull()
            fileSnapshot = local
            bjmSnapshot = savedBjm.getOrNull()
            origin = if (local != null && (next == null || savedBjm.isFailure || prefs.getBoolean("file-scores-$game", false))) {
                ScoreOrigin.FILE
            } else ScoreOrigin.BJM
            rebuild()
            if (syncAfterLogin && next != null) fetch(next)
        }
    }

    fun select(next: ScoreOrigin) {
        if (next == ScoreOrigin.FILE && !hasFile) return
        origin = next
        prefs.edit { putBoolean("file-scores-$game", next == ScoreOrigin.FILE) }
        error = null
        rebuild()
    }

    fun rebuild() {
        indexing?.cancel()
        val snapshot = current
        if (snapshot !== board?.snapshot) board = null
        if (snapshot == null) return
        val catalog = tracks()
        indexing = scope.launch {
            board = withContext(Dispatchers.Default) { ScoreBoard(snapshot, catalog) }
        }
    }

    fun sync() {
        val user = owner ?: return
        launch("准备同步 ${game.title}") { fetch(user) }
    }

    private suspend fun fetch(user: String) {
        val job = currentCoroutineContext().job
        val snapshot = client.fetchGameScores(game, user) { stage ->
            scope.launch { if (job.isActive && owner == user) status = stage }
        }
        currentCoroutineContext().ensureActive()
        if (owner != user) return
        withContext(Dispatchers.IO) { files.save(snapshot, user) }
        bjmSnapshot = snapshot
        select(ScoreOrigin.BJM)
    }

    fun inspect(uri: Uri) {
        launch("检查成绩文件") {
            val input = withContext(Dispatchers.IO) {
                val text = context.contentResolver.openInputStream(uri)?.use { it.readScoreText() }
                    ?: error("无法打开文件")
                ScoreImport.read(text, game)
            }
            // A cold catalog can finish after the document picker. A native BJM file needs only its own MDB.
            if (!input.bjm && tracks().isEmpty() && loadingCatalog()) {
                status = "等待 ${game.title} 曲库"
                snapshotFlow { tracks().isNotEmpty() || !loadingCatalog() }.first { it }
                status = "匹配成绩"
            }
            val catalog = tracks()
            preview = withContext(Dispatchers.IO) {
                ScoreImport.resolve(input, catalog, System.currentTimeMillis()) { client.publicDatabase(game) }
            }
        }
    }

    fun dismissPreview() { preview = null }
    fun confirm() {
        val snapshot = preview ?: return
        launch("保存成绩") {
            preview = null
            withContext(Dispatchers.IO) { files.save(snapshot, null) }
            fileSnapshot = snapshot
            select(ScoreOrigin.FILE)
        }
    }

    fun dismissError() { error = null }

    private fun launch(stage: String, block: suspend () -> Unit) {
        if (status != null) return
        error = null
        status = stage
        operation = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when (e) {
                    is java.net.UnknownHostException, is java.net.ConnectException -> "无法连接 BJM，请联网后重试。"
                    is java.net.SocketTimeoutException -> "BJM 请求超时，请稍后重试。"
                    else -> e.message?.takeIf { it.isNotBlank() }?.take(160) ?: "读取失败，请检查网络或文件格式"
                }
            } finally {
                if (isActive) status = null
            }
        }
    }
}
