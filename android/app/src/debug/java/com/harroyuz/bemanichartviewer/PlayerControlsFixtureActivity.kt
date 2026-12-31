package com.harroyuz.bemanichartviewer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.harroyuz.bemanichartviewer.player.MusicStatus
import com.harroyuz.bemanichartviewer.player.PlayerHeaderStats
import com.harroyuz.bemanichartviewer.player.SharedPlayerKey
import com.harroyuz.bemanichartviewer.player.Transport
import java.util.UUID

/** Production composables, synthetic transport without rememberTransport/audio effects. */
class PlayerControlsFixtureActivity : ComponentActivity() {
    internal lateinit var transport: Transport
    @Volatile var statsBounds: Rect? = null
    @Volatile var musicBounds: Rect? = null
    @Volatile var headerBounds: Rect? = null
    var passed by mutableIntStateOf(1)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        transport = Transport(this, 0.0, 30.0, emptyList(), songKey = "TEST-controls-${UUID.randomUUID()}")
        setContent {
            MaterialTheme {
                Column(Modifier.width(320.dp).padding(horizontal = 12.dp)) {
                    Row(Modifier.fillMaxWidth().onGloballyPositioned { headerBounds = it.boundsInWindow() },
                        verticalAlignment = Alignment.CenterVertically) {
                        PlayerHeaderStats(passed, 123456, 999, 9999, true,
                            Modifier.weight(1f).onGloballyPositioned { statsBounds = it.boundsInWindow() })
                        SharedPlayerKey("|‹", "上一小节") {}
                        SharedPlayerKey("▶", "播放", true) {}
                        SharedPlayerKey("›|", "下一小节") {}
                    }
                    Box(Modifier.fillMaxWidth().onGloballyPositioned { musicBounds = it.boundsInWindow() }) {
                        MusicStatus(transport)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        transport.release()
        super.onDestroy()
    }
}
