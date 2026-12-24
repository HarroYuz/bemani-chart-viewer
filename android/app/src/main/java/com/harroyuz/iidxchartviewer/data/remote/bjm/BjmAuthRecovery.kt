package com.harroyuz.iidxchartviewer.data.remote.bjm

/** A single recovery attempt, only for authentication errors; never clears credentials. */
internal fun <T> withBjmAuthRecovery(request: () -> T, status: (T) -> Int, refresh: () -> Unit): T {
    val first = request()
    when (status(first)) {
        401, 403, 419 -> refresh()
        else -> return first
    }
    return request()
}
