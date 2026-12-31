package com.harroyuz.bemanichartviewer.player

import android.content.Context
import android.content.Intent
import android.widget.Toast
import java.net.URLEncoder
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

/** The native app's identity is used as both the base URL/referrer and official API origin. */
internal fun recordingPage(id: String, origin: String, initialMs: Int = 0): String {
    require(VideoLinks.validId(id))
    require(origin.startsWith("https://") && origin.substringAfter("https://").matches(Regex("[a-z0-9._-]+")))
    val encodedOrigin = URLEncoder.encode(origin, "UTF-8")
    val encodedReferrer = URLEncoder.encode("$origin/", "UTF-8")
    val src = "https://www.youtube.com/embed/$id?enablejsapi=1&amp;playsinline=1&amp;controls=1" +
        "&amp;origin=$encodedOrigin&amp;widget_referrer=$encodedReferrer&amp;start=" + initialMs.coerceAtLeast(0) / 1000
    return """
        <!doctype html><html><head>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body,iframe{width:100%;height:100%;margin:0;border:0;background:#191b24;display:block;overflow:hidden}</style>
        </head><body>
        <iframe id="video" title="YouTube video player" src="$src"
          referrerpolicy="strict-origin-when-cross-origin"
          allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
          allowfullscreen></iframe>
        <script>
        var p=null, ok=false, error=0, stage=0, blocked=false;
        function onYouTubeIframeAPIReady(){
          stage=1;
          try {
            p=new YT.Player('video',{
              events:{onReady:function(){ok=true;stage=2},
              onError:function(e){error=e.data||1},
              onAutoplayBlocked:function(){blocked=true},
              onStateChange:function(e){if(e.data===1) blocked=false}}
            });
          } catch(e) {error=-2;}
        }
        function sample(){
          if(!ok) return [error,false,-1,0,0,0,stage,blocked];
          try { return [error,true,p.getPlayerState(),p.getCurrentTime(),p.getPlaybackRate(),p.getDuration(),stage,blocked]; }
          catch(e){return [error,false,-1,0,0,0,stage,blocked];}
        }
        </script>
        <script src="https://www.youtube.com/iframe_api" onerror="error=-1"></script>
        </body></html>
    """.trimIndent()
}
