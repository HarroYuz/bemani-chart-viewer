package com.harroyuz.bemanichartviewer.player

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.harroyuz.bemanichartviewer.data.VideoLinks

internal fun openPage(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        .onFailure { Toast.makeText(context, "没有可打开此链接的应用", Toast.LENGTH_SHORT).show() }
}

/** Interpolate only between fresh IFrame API samples. Stop advancing on a network stall. */
internal class RecordingClock(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private var at = 0L
    private var time = 0
    private var rate = 0.0
    fun sample(ms: Int, speed: Double) {
        time = ms.coerceAtLeast(0)
        rate = if (speed.isFinite()) speed.coerceIn(0.0, 4.0) else 0.0
        at = now()
    }
    fun position() = time + ((now() - at).coerceIn(0L, 210L) * rate).toInt()
}

/** Wallpaper, controls and playback are provided by YouTube itself. The watch ID is always validated. */
internal fun recordingPage(id: String, origin: String, initialMs: Int = 0): String {
    require(VideoLinks.validId(id))
    return """
        <!doctype html><html><head>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body,iframe,#video{width:100%;height:100%;margin:0;border:0;background:#000;display:block}</style>
        </head><body><div id="video"></div>
        <script>
        var p=null, ok=false, error=0;
        function onYouTubeIframeAPIReady(){
          p=new YT.Player('video',{width:'100%',height:'100%',videoId:'$id',
            playerVars:{playsinline:1,controls:1,origin:'$origin',widget_referrer:'$origin/',start:${initialMs / 1000}},
            events:{onReady:function(){ok=true},onError:function(e){error=e.data||1}}});
        }
        function sample(){
          if(!ok) return [error,false];
          return [error,true,p.getPlayerState(),p.getCurrentTime(),p.getPlaybackRate(),p.getDuration()];
        }
        </script>
        <script src="https://www.youtube.com/iframe_api" onerror="error=-1"></script>
        </body></html>
    """.trimIndent()
}
