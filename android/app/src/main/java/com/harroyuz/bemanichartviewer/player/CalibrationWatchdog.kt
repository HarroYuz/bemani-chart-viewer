package com.harroyuz.bemanichartviewer.player

/** All times use elapsedRealtime. Receiving an API handshake or a repeated JS reply is
 * different from seeing playback progress. A loaded, idle player can wait indefinitely. */
internal class CalibrationWatchdog(private val startedAt: Long) {
    private var stage = 0
    private var firstReady: Long? = null
    private var lastReply = startedAt
    private var lastProgress: Long? = null
    private var playRequest: Long? = null
    private var previousMs: Int? = null
    private var pausedMs: Int? = null
    private var ticket = 0L
    private var pendingAt: Long? = null
    private var missingDurationSince: Long? = null
    var needsTap = false
        private set
    var settled = false
        private set

    /** A dropped evaluateJavascript callback must not permanently close the polling gate. */
    fun poll(now: Long): Long? {
        if (pendingAt?.let { now - it < 1_800 } == true) return null
        pendingAt = now
        return ++ticket
    }

    fun accept(id: Long): Boolean {
        if (id != ticket || pendingAt == null) return false
        pendingAt = null
        return true
    }

    fun command(now: Long, play: Boolean) {
        pendingAt = null // Ignore samples requested before a play, pause or seek.
        settled = false
        pausedMs = null
        needsTap = false
        playRequest = if (play) playRequest ?: now else null
        lastProgress = null
    }

    fun sample(now: Long, apiStage: Int, ready: Boolean, mode: Int, ms: Int, duration: Int, blocked: Boolean) {
        stage = maxOf(stage, apiStage)
        if (!ready) {
            settled = false
            pausedMs = null
            return
        }
        lastReply = now
        if (firstReady == null) firstReady = now
        missingDurationSince = if (duration > 0) null else missingDurationSince ?: now
        if (mode == 1) {
            playRequest = null
            needsTap = false
        } else if (blocked) {
            playRequest = null
            needsTap = true
        }
        // An unstarted/cued response (-1/5) does not acknowledge a play request.
        // Only a real pause/end or an explicit block suspends an active stall timer.
        when {
            mode == 1 && previousMs != ms -> lastProgress = now
            mode == 1 || mode == 3 -> if (lastProgress == null) lastProgress = now
            mode == 2 || mode == 0 || blocked -> lastProgress = null
        }
        previousMs = ms
        val paused = duration > 0 && !needsTap && (mode == 0 || mode == 2) && playRequest == null
        settled = paused && pausedMs == ms
        pausedMs = ms.takeIf { paused }
    }

    fun failure(now: Long): String? {
        val ready = firstReady
        if (ready == null) {
            if (now - startedAt < 18_000) return null
            return if (stage == 0) "YouTube IFrame API 初始化超时，请检查网络"
                else "YouTube iframe 未就绪，请尝试原站"
        }
        if (now - lastReply >= 6_000) return "YouTube 播放器停止响应，请重试"
        if (lastProgress?.let { now - it >= 12_000 } == true) return "视频播放或缓冲停滞，请检查网络"
        if (playRequest?.let { now - it >= 2_000 } == true) needsTap = true
        if (playRequest?.let { now - it >= 15_000 } == true) return "视频未开始播放，请重试或改用原站"
        if (missingDurationSince?.let { now - it >= 20_000 } == true) return "未取得视频信息，请重试或改用原站"
        return null
    }
}
