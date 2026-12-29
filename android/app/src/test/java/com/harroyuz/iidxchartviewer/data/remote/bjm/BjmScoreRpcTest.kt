package com.harroyuz.iidxchartviewer.data.remote.bjm

import com.harroyuz.bemanichartviewer.score.BjmScores
import com.harroyuz.iidxchartviewer.domain.model.BjmScore
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

/** Exercise the actual OkHttp request, stopping at an in-process interceptor before any network I/O. */
class BjmScoreRpcTest {
    private fun frame(flag: Int, bytes: ByteArray) =
        ByteBuffer.allocate(5).put(flag.toByte()).putInt(bytes.size).array() + bytes
    private fun trailer(status: Int) = frame(128, "grpc-status: $status\r\n".encodeToByteArray())
    private val chart = byteArrayOf(8, 48, 16, 1, 24, 3, 32, 5, 40, 8, 48, 42, 56, 123, 80, 1, 88, 2)
    private val success = frame(0, byteArrayOf(10, chart.size.toByte()) + chart + byteArrayOf(16, 1))
    private var requests = 0
    private var refreshes = 0
    private var cookieSyncs = 0

    private fun rpc(
        data: ByteArray = success + trailer(0), grpcStatus: String? = null,
        responseData: (() -> ByteArray)? = null, responseStatus: (() -> String?)? = null,
        location: String? = null, check: (Request) -> Int = { 200 },
    ): BjmScoreRpc {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            val request = chain.request()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("TEST")
                .code(check(request)).body((responseData?.invoke() ?: data).toResponseBody())
                .apply {
                    (if (responseStatus != null) responseStatus() else grpcStatus)?.let { header("grpc-status", it) }
                    location?.let { header("Location", it) }
                }.build()
        }.build()
        return BjmScoreRpc(client, { cookieSyncs++ }, { refreshes++ })
    }

    private fun bytes(request: Request) = Buffer().apply { request.body!!.writeTo(this) }.readByteArray()

    @Test fun getIidxScoresSendsTheFiveByteFrameAndAcceptsPayloadStatusOne() {
        val result = rpc { request ->
            assertEquals("https://u.bjmania.com/api/WebUI/GetIidxScores", request.url.toString())
            assertEquals("POST", request.method)
            assertEquals("application/grpc-web+proto", request.body!!.contentType().toString())
            assertEquals("1", request.header("X-Grpc-Web"))
            assertEquals("grpc-web-javascript/0.1", request.header("X-User-Agent"))
            assertEquals(5L, request.body!!.contentLength())
            assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0), bytes(request))
            200
        }.iidxScores()
        assertEquals(1, requests)
        assertEquals(1, cookieSyncs)
        assertEquals(0, refreshes)
        assertEquals(1, result.status)
        assertEquals(BjmScore(48, 1, 3, 5, 8, 42, 123, 1, 2), result.scores.single())
    }

    @Test fun zeroBytePostIsRejectedBeforeTransmission() {
        assertThrows(IllegalArgumentException::class.java) {
            rpc().call("GetIidxScores", byteArrayOf())
        }
        assertEquals(0, requests)
        assertEquals(0, cookieSyncs)
    }

    @Test fun originalBadRequestIdentifiesTheStageAndIsNotRetried() {
        val ex = assertThrows(BjmException::class.java) {
            rpc("private response".encodeToByteArray()) { 400 }.iidxScores()
        }
        assertTrue(ex.message!!.contains("GetIidxScores"))
        assertTrue(ex.message!!.contains("HTTP 400"))
        assertFalse(ex.message!!.contains("private"))
        assertEquals(1, requests)
        assertEquals(0, refreshes)
    }

    @Test fun rotateCsrfOnceThenSendTheSameMessage() {
        val result = rpc { request ->
            assertArrayEquals(ByteArray(5), bytes(request))
            if (requests == 1) 419 else 200
        }.iidxScores()
        assertEquals(1, result.scores.size)
        assertEquals(2, cookieSyncs)
        assertEquals(1, refreshes)
    }

    @Test fun repeatedSessionExpiryIsBounded() {
        val ex = assertThrows(BjmAuthException::class.java) { rpc { 419 }.iidxScores() }
        assertEquals(419, ex.failure.statusCode)
        assertEquals(2, requests)
        assertEquals(1, refreshes)
    }

    @Test fun grpcAuthenticationTrailerCanRecoverWithoutLoggingOut() {
        val result = rpc(responseData = { if (requests == 1) trailer(16) else success + trailer(0) }).iidxScores()
        assertEquals(1, result.scores.size)
        assertEquals(2, requests)
        assertEquals(1, refreshes)
        assertEquals(2, cookieSyncs)
    }

    @Test fun grpcAuthenticationHeaderRecoveryIsBounded() {
        val error = assertThrows(BjmAuthException::class.java) {
            rpc(data = byteArrayOf(), grpcStatus = "16").iidxScores()
        }
        assertEquals(BjmAuthFailureKind.GRPC_UNAUTHENTICATED, error.failure.kind)
        assertEquals(2, requests)
        assertEquals(1, refreshes)
    }

    @Test fun loginRedirectCanRecoverWithoutClearingCookie() {
        val result = rpc(location = "/login") { if (requests == 1) 302 else 200 }.iidxScores()
        assertEquals(1, result.scores.size)
        assertEquals(2, requests)
        assertEquals(1, refreshes)
    }

    @Test fun unrelatedRedirectDoesNotRefresh() {
        assertThrows(BjmException::class.java) { rpc(location = "https://example.com/login") { 302 }.iidxScores() }
        assertEquals(1, requests)
        assertEquals(0, refreshes)
    }

    @Test fun failedTransportAndEmptyOrTruncatedRepliesNeverReturnASnapshot() {
        val invalid = listOf(byteArrayOf(), trailer(0), trailer(16), success + trailer(7),
            success + trailer(0) + success, success.copyOf(success.size - 1), success + byteArrayOf(0),
            frame(0, byteArrayOf(16, 1)) + trailer(0), frame(0, byteArrayOf(10, 3, 8, 1)) + trailer(0),
            frame(0, byteArrayOf(10, 1, 8)) + trailer(0), frame(1, chart) + trailer(0))
        for (data in invalid) assertThrows(Exception::class.java) { rpc(data).iidxScores() }
        assertThrows(Exception::class.java) { rpc(data = byteArrayOf(), grpcStatus = "16").iidxScores() }
        // Two malformed cases are explicit auth failures; retry them once but never accept them.
        assertEquals(invalid.size + 4, requests)
        assertEquals(3, refreshes)
    }

    @Test fun aBrokenRecordCannotReplaceOrPartiallyUpdateAnExistingScoreList() {
        val valid = byteArrayOf(10, chart.size.toByte()) + chart
        for (invalid in listOf(byteArrayOf(10, 0), byteArrayOf(10, 2, 56, 6))) {
            val error = assertThrows(IllegalArgumentException::class.java) {
                rpc(frame(0, valid + invalid) + trailer(0)).iidxScores()
            }
            assertTrue(error.message!!.contains("曲目编号"))
        }
    }

    @Test fun profilePayloadIsNotFramedTwice() {
        rpc { request ->
            assertEquals("/api/WebUI/GetSdvxProfile", request.url.encodedPath)
            assertArrayEquals(byteArrayOf(0, 0, 0, 0, 2, 16, 7), bytes(request))
            200
        }.call("GetSdvxProfile", BjmScores.request(7))
    }
}
