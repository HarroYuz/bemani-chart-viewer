package com.harroyuz.iidxchartviewer.data.remote.bjm

import okhttp3.HttpUrl
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal enum class BjmSessionStatus { UNVERIFIED, VALID, NEEDS_VERIFICATION, TEMPORARY_FAILURE }

internal class BjmSessionGate {
    private val lock = ReentrantLock(true)
    private val generation = AtomicLong()
    private val activeLogin = AtomicLong()
    fun <T> run(block: () -> T): T = lock.withLock(block)

    // Activity creation/destruction only touches atomics; it never waits for a network transaction.
    fun beginLogin(): Long = generation.incrementAndGet().also(activeLogin::set)
    fun finishLogin(token: Long) { activeLogin.compareAndSet(token, 0L) }
    fun allowsProbe(token: Long?): Boolean = activeLogin.get().let { active ->
        if (active == 0L) token == null else token == active
    }
    fun allowsScoreRequest(): Boolean = activeLogin.get() == 0L
}

internal fun isBjmLoginRedirect(url: HttpUrl, location: String?, status: Int): Boolean {
    if (status !in 300..399 || location == null) return false
    val target = url.resolve(location) ?: return false
    return target.isHttps && target.host == BjmSessionManager.HOST &&
        target.encodedPath.trimEnd('/') == "/login"
}

/** A single recovery attempt, only for authentication errors; never clears credentials. */
internal fun <T> withBjmAuthRecovery(request: () -> T, status: (T) -> Int, refresh: () -> Unit): T {
    val first = request()
    when (status(first)) {
        401, 403, 419 -> refresh() // One recovery only; never loop on an unavailable server.
        else -> return first
    }
    return request()
}
