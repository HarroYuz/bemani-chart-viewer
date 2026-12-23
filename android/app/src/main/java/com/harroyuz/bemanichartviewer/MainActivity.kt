package com.harroyuz.bemanichartviewer

import com.harroyuz.iidxchartviewer.data.remote.firenet.FireNetRepository
import android.content.ComponentCallbacks2
import android.content.Intent
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.iidxchartviewer.domain.model.BjmUser
import com.harroyuz.bemanichartviewer.player.RecentWave
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.harroyuz.iidxchartviewer.app.AppEvent
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.bemanichartviewer.ui.Root
import com.harroyuz.iidxchartviewer.ui.auth.BjmLoginActivity
import com.harroyuz.iidxchartviewer.ui.theme.IidxTheme
import com.harroyuz.iidxchartviewer.ui.theme.configureSystemBars
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel by lazy { ViewModelProvider(this)[AppViewModel::class.java] }
    private val library by lazy { ViewModelProvider(this)[LibraryModel::class.java] }
    private val loginLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val id = data?.getStringExtra("id")
        if (result.resultCode == RESULT_OK && data != null && !id.isNullOrBlank()) {
            val user = BjmUser(id, data.getStringExtra("name").orEmpty(), data.getStringExtra("email").orEmpty())
            val model = library
            val game = model.game
            viewModel.onLoginCompleted(user, game == Game.IIDX) { model.bindScores(id, game) }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { FireNetRepository.get(this@MainActivity).sync() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            RecentWave.clear()
            AudioFiles.clear()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AudioFiles.initialize(applicationContext)
        configureSystemBars()
        setContent { IidxTheme { Root(viewModel, library) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    try {
                        when (event) {
                            AppEvent.Login -> loginLauncher.launch(Intent(this@MainActivity, BjmLoginActivity::class.java))
                            AppEvent.OpenProject -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/HarroYuz/bemani-chart-viewer")))
                            AppEvent.Exit -> finishAndRemoveTask()
                            is AppEvent.InstallApk -> {
                                val uri = FileProvider.getUriForFile(this@MainActivity, "${BuildConfig.APPLICATION_ID}.fileprovider", event.file)
                                startActivity(Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                })
                            }
                        }
                    } catch (error: Exception) {
                        viewModel.onPlatformActionFailed(error)
                    }
                }
            }
        }
    }
}
