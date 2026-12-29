package com.harroyuz.iidxchartviewer.data.remote.bjm

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class BjmSessionTest {
    @Test fun loginRedirectOnlyMatchesKnownHttpsLogin() {
        val url = "https://u.bjmania.com/api/auth/me".toHttpUrl()
        assertTrue(isBjmLoginRedirect(url, "/login?returnUrl=%2F", 302))
        assertTrue(isBjmLoginRedirect(url, "https://u.bjmania.com/login/", 307))
        assertFalse(isBjmLoginRedirect(url, "https://example.com/login", 302))
        assertFalse(isBjmLoginRedirect(url, "http://u.bjmania.com/login", 302))
        assertFalse(isBjmLoginRedirect(url, "/maintenance", 302))
        assertFalse(isBjmLoginRedirect(url, "/login", 200))
    }

    @Test fun onlyExplicitAuthFailuresRequireVerification() {
        for (kind in listOf(BjmAuthFailureKind.NO_COOKIE, BjmAuthFailureKind.UNAUTHORIZED,
            BjmAuthFailureKind.LOGIN_REQUIRED, BjmAuthFailureKind.ACCOUNT_CHANGED, BjmAuthFailureKind.GRPC_UNAUTHENTICATED)) {
            assertEquals(BjmSessionStatus.NEEDS_VERIFICATION, BjmAuthFailure(kind).sessionStatus)
        }
        for (kind in listOf(BjmAuthFailureKind.NETWORK, BjmAuthFailureKind.SERVER_ERROR,
            BjmAuthFailureKind.REDIRECT, BjmAuthFailureKind.HTTP_ERROR, BjmAuthFailureKind.INVALID_RESPONSE,
            BjmAuthFailureKind.FORBIDDEN, BjmAuthFailureKind.GRPC_PERMISSION_DENIED, BjmAuthFailureKind.LOGIN_IN_PROGRESS)) {
            assertEquals(BjmSessionStatus.TEMPORARY_FAILURE, BjmAuthFailure(kind).sessionStatus)
        }
    }

    @Test fun onlyCurrentInteractiveLoginMayProbeWhileScoresAreBlocked() {
        val gate = BjmSessionGate()
        assertTrue(gate.allowsScoreRequest())
        assertTrue(gate.allowsProbe(null))
        val first = gate.beginLogin()
        assertFalse(gate.allowsScoreRequest())
        assertFalse(gate.allowsProbe(null))
        assertTrue(gate.allowsProbe(first))
        val second = gate.beginLogin()
        gate.finishLogin(first) // old Activity teardown cannot release the new Activity's guard
        assertFalse(gate.allowsScoreRequest())
        assertFalse(gate.allowsProbe(first))
        assertTrue(gate.allowsProbe(second))
        gate.finishLogin(second)
        assertTrue(gate.allowsScoreRequest())
        assertTrue(gate.allowsProbe(null))
        assertFalse(gate.allowsProbe(second))
    }

    @Test fun concurrentGamesCannotInterleaveAuthenticatedTransactions() {
        val gate = BjmSessionGate()
        val firstEntered = CountDownLatch(1)
        val allowFirstToFinish = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)
        val secondEntered = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val steps = mutableListOf<String>()
        try {
            val first = executor.submit {
                gate.run {
                    steps += "first-probe"
                    firstEntered.countDown()
                    check(allowFirstToFinish.await(3, TimeUnit.SECONDS))
                    steps += "first-cookie-update"
                }
            }
            assertTrue(firstEntered.await(3, TimeUnit.SECONDS))
            val second = executor.submit {
                secondStarted.countDown()
                gate.run { secondEntered.countDown(); steps += "second-probe" }
            }
            assertTrue(secondStarted.await(3, TimeUnit.SECONDS))
            assertFalse(secondEntered.await(100, TimeUnit.MILLISECONDS))
            allowFirstToFinish.countDown()
            first.get(3, TimeUnit.SECONDS)
            second.get(3, TimeUnit.SECONDS)
            assertEquals(listOf("first-probe", "first-cookie-update", "second-probe"), steps)
        } finally {
            allowFirstToFinish.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun authErrorsRecoverAndRetryOnlyOnce() {
        for (first in listOf(401, 403, 419)) for (second in listOf(200, 401, 403, 419)) {
            var requests = 0
            var refreshes = 0
            val result = withBjmAuthRecovery(
                { if (++requests == 1) first else second }, { it }, { refreshes++ },
            )
            assertEquals(second, result)
            assertEquals(2, requests)
            assertEquals(1, refreshes)
        }
    }

    @Test fun ordinaryResponsesDoNotRefresh() {
        for (code in listOf(200, 302, 400, 404, 429, 500, 502, 503)) {
            var requests = 0
            assertEquals(code, withBjmAuthRecovery({ requests++; code }, { it }, { fail("Unexpected refresh") }))
            assertEquals(1, requests)
        }
    }

    @Test fun networkFailuresBeforeOrAfterRecoveryPropagateWithoutExtraRetries() {
        for (failOn in listOf(1, 2)) {
            var requests = 0
            var refreshes = 0
            assertThrows(IOException::class.java) {
                withBjmAuthRecovery<Int>({ if (++requests == failOn) throw IOException("offline") else 401 }, { it }, { refreshes++ })
            }
            assertEquals(failOn, requests)
            assertEquals(failOn - 1, refreshes)
        }
    }

    @Test fun cookieJarKeepsTokensScopesAndServerRotation() {
        val jar = BjmCookieJar()
        val url = "https://u.bjmania.com/api/auth/me".toHttpUrl()
        val cookie = Cookie.Builder().name("session").value("first").hostOnlyDomain(url.host).path("/api").secure().build()
        jar.saveFromResponse(url, listOf(cookie))
        assertEquals("first", jar.loadForRequest(url).single().value)
        assertTrue(jar.loadForRequest("https://other.example/api/auth/me".toHttpUrl()).isEmpty())
        assertTrue(jar.loadForRequest("https://u.bjmania.com/elsewhere".toHttpUrl()).isEmpty())
        jar.saveFromResponse(url, listOf(Cookie.Builder().name("session").value("rotated").hostOnlyDomain(url.host).path("/api").secure().build()))
        assertEquals("rotated", jar.loadForRequest(url).single().value)
        jar.clear()
        assertTrue(jar.loadForRequest(url).isEmpty())
    }
}
