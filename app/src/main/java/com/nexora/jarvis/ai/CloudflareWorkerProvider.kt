package com.nexora.jarvis.ai

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** HTTPS adapter for the normalized JARVIS Worker API. Cancellation cancels the HTTP call. */
class CloudflareWorkerProvider(
    private val endpoint: String,
    private val accessToken: String
) : AiProvider {
    override val providerId: String = "cloudflare-workers-ai"
    override val modelId: String = "configured-by-backend"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    override suspend fun generate(request: AiRequest): AiResponse {
        val target = endpoint.trimEnd('/') + "/v1/chat"
        require(target.startsWith("https://", ignoreCase = true)) { "HTTPS is required." }

        val messages = JSONArray()
        request.messages.forEach { message ->
            messages.put(JSONObject().put("role", message.role.name.lowercase())
                .put("content", message.content))
        }
        val payload = JSONObject()
            .put("messages", messages)
            .put("max_output_tokens", request.maxOutputTokens)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val httpRequest = Request.Builder()
            .url(target)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(payload)
            .build()

        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(httpRequest)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        try {
                            if (!it.isSuccessful) {
                                val reason = when (it.code) {
                                    401, 403 -> "401 backend authentication failed"
                                    429 -> "429 backend rate limit reached"
                                    in 500..599 -> "${it.code} backend provider unavailable"
                                    else -> "${it.code} backend request rejected"
                                }
                                throw IOException(reason)
                            }
                            val raw = it.body?.string().orEmpty()
                            val result = JSONObject(raw)
                            val text = result.optString("text").trim()
                            if (text.isBlank()) throw IOException("Empty backend response")
                            val answer = AiResponse(
                                text = text,
                                providerId = result.optString("provider_id", providerId),
                                modelId = result.optString("model_id", modelId)
                            )
                            if (continuation.isActive) continuation.resume(answer)
                        } catch (error: Exception) {
                            if (continuation.isActive) continuation.resumeWithException(error)
                        }
                    }
                }
            })
        }
    }
}
