package com.harroyuz.iidxchartviewer.data.remote.bjm

import com.harroyuz.bemanichartviewer.score.BjmScores
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.ByteBuffer

/** All score RPCs use binary gRPC-Web, including calls with no protobuf fields. */
internal class BjmScoreRpc(
    private val client: OkHttpClient,
    private val syncCookies: () -> Unit,
    private val refresh: () -> Unit,
) {
    fun iidxScores(): IidxScoreProto.Decoded {
        // GetIidxScores uses the current account by default. Even an empty message needs its frame.
        val decoded = IidxScoreProto.decodeGrpcWeb(call("GetIidxScores", BjmScores.request()))
        if (decoded.scores.isEmpty()) throw BjmException("BJM 没有返回 IIDX 成绩，已保留本地数据")
        return decoded
    }

    fun call(method: String, frame: ByteArray): ByteArray {
        require(frame.size >= 5) { "BJM 请求缺少 gRPC-Web 帧头" }
        val request = Request.Builder()
            .url("${BjmSessionManager.ORIGIN}/api/WebUI/$method")
            .header("Accept", "*/*")
            .header("X-Grpc-Web", "1")
            .header("X-User-Agent", "grpc-web-javascript/0.1")
            .header("Origin", BjmSessionManager.ORIGIN)
            .post(frame.toRequestBody("application/grpc-web+proto".toMediaType()))
            .build()
        val response = withBjmAuthRecovery(
            request = {
                syncCookies()
                client.newCall(request).execute().use { reply ->
                    val body = if (reply.isSuccessful) reply.body?.bytes() else null
                    // Native HTTP/2 trailers are available only after reading the response body.
                    val statuses = listOfNotNull(reply.header("grpc-status"),
                        runCatching { reply.trailers()["grpc-status"] }.getOrNull(),
                        body?.let(::grpcWebTrailerStatus)).map(String::trim).distinct()
                    check(statuses.size <= 1) { "BJM gRPC 状态不一致，已保留本地成绩" }
                    Reply(reply.code, statuses.singleOrNull(), body,
                        isBjmLoginRedirect(request.url, reply.header("Location"), reply.code))
                }
            },
            status = { it.recoveryStatus },
            refresh = refresh,
        )
        if (response.loginRedirect) throw BjmAuthException(BjmAuthFailure(BjmAuthFailureKind.LOGIN_REQUIRED, response.code))
        when (response.code) {
            401, 403, 419 -> throw BjmAuthException(BjmAuthFailure.fromHttpStatus(response.code))
            !in 200..299 -> throw BjmException("BJM $method 请求失败（HTTP ${response.code}），已保留本地成绩")
        }
        when (response.grpcStatus?.toIntOrNull()) {
            7 -> throw BjmAuthException(BjmAuthFailure(BjmAuthFailureKind.GRPC_PERMISSION_DENIED, 7))
            16 -> throw BjmAuthException(BjmAuthFailure(BjmAuthFailureKind.GRPC_UNAUTHENTICATED, 16))
        }
        // A trailers-only failure may be sent in the HTTP headers.
        response.grpcStatus?.let { BjmScores.checkStatus(it) }
        return response.body ?: throw BjmException("BJM $method 响应为空，已保留本地成绩")
    }

    private data class Reply(val code: Int, val grpcStatus: String?, val body: ByteArray?, val loginRedirect: Boolean) {
        val recoveryStatus: Int get() = when {
            loginRedirect -> 401
            code in 200..299 && grpcStatus?.toIntOrNull() == 16 -> 401
            code in 200..299 && grpcStatus?.toIntOrNull() == 7 -> 403
            else -> code
        }
    }
}

/** Inspect only a complete final gRPC-Web trailer. Malformed frames are left to the strict decoder. */
internal fun grpcWebTrailerStatus(body: ByteArray): String? {
    val input = ByteBuffer.wrap(body)
    while (input.hasRemaining()) {
        if (input.remaining() < 5) return null
        val flag = input.get().toInt() and 255
        val size = input.int
        if (size < 0 || size > input.remaining()) return null
        when (flag) {
            0 -> input.position(input.position() + size)
            128 -> {
                if (input.remaining() != size) return null
                val trailer = ByteArray(size).also { input.get(it) }.decodeToString()
                return trailer.lineSequence().filter { it.substringBefore(':').trim().equals("grpc-status", true) }
                    .map { it.substringAfter(':').trim() }.toList().singleOrNull()
            }
            else -> return null
        }
    }
    return null
}
