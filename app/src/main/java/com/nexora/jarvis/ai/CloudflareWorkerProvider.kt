package com.nexora.jarvis.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** HTTPS adapter for the normalized JARVIS Worker API. */
class CloudflareWorkerProvider(
    private val endpoint: String,
    private val accessToken: String
) : AiProvider {
    override val providerId: String = "cloudflare-workers-ai"
    override val modelId: String = "configured-by-backend"

    override suspend fun generate(request: AiRequest): AiResponse = withContext(Dispatchers.IO) {
        val url = URL(endpoint.trimEnd('/') + "/v1/chat")
        require(url.protocol.equals("https", ignoreCase = true)) { "HTTPS is required." }
        val messages = JSONArray()
        request.messages.forEach { message ->
            messages.put(JSONObject().put("role", message.role.name.lowercase())
                .put("content", message.content))
        }
        val body = JSONObject()
            .put("messages", messages)
            .put("max_output_tokens", request.maxOutputTokens)
            .toString()
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val reason = when (status) {
                    401, 403 -> "401 backend authentication failed"
                    429 -> "429 backend rate limit reached"
                    in 500..599 -> "$status backend provider unavailable"
                    else -> "$status backend request rejected"
                }
                throw IOException(reason)
            }
            val result = JSONObject(raw)
            val text = result.optString("text").trim()
            if (text.isBlank()) throw IOException("Empty backend response")
            AiResponse(
                text = text,
                providerId = result.optString("provider_id", providerId),
                modelId = result.optString("model_id", modelId)
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 35_000
    }
}
