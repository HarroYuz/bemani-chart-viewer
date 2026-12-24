package com.harroyuz.iidxchartviewer.data.remote.bjm

import com.harroyuz.bemanichartviewer.score.BjmScores
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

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
            .post(frame.toRequestBody("application/grpc-web+proto".toMediaType()))
            .build()
        val response = withBjmAuthRecovery(
            request = {
                syncCookies()
                client.newCall(request).execute().use {
                    Reply(it.code, it.header("grpc-status"), if (it.isSuccessful) it.body?.bytes() else null)
                }
            },
            status = { it.code },
            refresh = refresh,
        )
        when (response.code) {
            401, 403, 419 -> throw BjmAuthException(BjmAuthFailure.fromHttpStatus(response.code))
            !in 200..299 -> throw BjmException("BJM $method 请求失败（HTTP ${response.code}），已保留本地成绩")
        }
        // A trailers-only failure may be sent in the HTTP headers.
        response.grpcStatus?.let { BjmScores.checkStatus(it) }
        return response.body ?: throw BjmException("BJM $method 响应为空，已保留本地成绩")
    }

    private data class Reply(val code: Int, val grpcStatus: String?, val body: ByteArray?)
}
