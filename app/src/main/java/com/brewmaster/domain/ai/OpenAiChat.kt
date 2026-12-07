package com.brewmaster.domain.ai

import android.util.Base64
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * One OpenAI chat completion that must come back as a JSON object.
 * Shared by Ez Brew and the journal's next-brew advice. Only an sk- key is sent.
 * The key is never logged and is cut out of any error text shown on screen.
 */
object OpenAiChat {
    const val NO_VISION = "A Cursor API key cannot request a completion. Cursor's API runs coding agents, not a model that returns text."
    private const val OPENAI = "https://api.openai.com/v1/chat/completions"
    /** Change here if this model is retired for your account. */
    const val MODEL = "gpt-4o-mini"

    data class Result(val json: JSONObject?, val error: String?)

    /**
     * [jpeg] adds a photo. [highDetail] sends it at full detail (small printed text);
     * low detail is enough for colour and costs far fewer tokens. [maxTokens] caps the reply.
     */
    fun request(
        apiKey: String,
        prompt: String,
        jpeg: ByteArray? = null,
        maxTokens: Int = 300,
        highDetail: Boolean = false
    ): Result {
        val raw = chat(apiKey, prompt, jpeg, maxTokens, highDetail)
        return Result(raw.json, raw.error)
    }

    private data class Raw(val json: JSONObject?, val error: String?)

    private class Reply(val status: Int, val body: String, val retryAfterSeconds: Long?)

    /** One chat completion. [jpeg] adds the photo. Only an sk- key is sent. The key is not logged. */
    private fun chat(apiKey: String, prompt: String, jpeg: ByteArray?, maxTokens: Int, highDetail: Boolean): Raw {
        if (apiKey.isBlank()) return Raw(null, "API key is empty.")
        if (apiKey.startsWith("crsr_")) return Raw(null, NO_VISION)
        if (!apiKey.startsWith("sk-")) {
            return Raw(null, "This key is not an OpenAI key. The advisor needs a key that starts with sk-.")
        }
        val content: Any = if (jpeg == null) {
            prompt
        } else {
            val image = Base64.encodeToString(jpeg, Base64.NO_WRAP)
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", prompt))
                .put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        // Low detail is enough to judge bean colour and costs far fewer tokens.
                        JSONObject().put("url", "data:image/jpeg;base64,$image").put("detail", if (highDetail) "high" else "low")
                    )
                )
        }
        val body = JSONObject()
            .put("model", MODEL)
            // 0 and a fixed seed: the same question should give the same grind, not a new guess each time.
            .put("temperature", 0)
            .put("seed", 7)
            .put("max_tokens", maxTokens)
            .put("response_format", JSONObject().put("type", "json_object"))
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", "Reply with one JSON object and nothing else."))
                    .put(JSONObject().put("role", "user").put("content", content))
            )
            .toString()

        var reply: Reply? = null
        var lastError: Exception? = null
        for (attempt in 0..1) {
            reply = null
            try {
                reply = post(apiKey, body)
                lastError = null
            } catch (error: Exception) {
                // Network, TLS, or a broken stream: never let it crash the screen.
                lastError = error
            }
            val current = reply
            val retry = when {
                current == null -> lastError !is java.net.SocketTimeoutException
                current.status == 429 && !current.body.contains("insufficient_quota") -> true
                current.status >= 500 -> true
                else -> false
            }
            if (!retry || attempt == 1) break
            val wait = (current?.retryAfterSeconds ?: 2L).coerceIn(1L, 5L)
            try {
                Thread.sleep(wait * 1000)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }

        val result = reply
            ?: return Raw(null, "Could not reach OpenAI. ${lastError?.javaClass?.simpleName.orEmpty()}".trim())
        if (result.status !in 200..299) return Raw(null, openAiError(result.status, result.body, apiKey))
        return parseReply(result.body, apiKey)
    }

    private fun post(apiKey: String, body: String): Reply {
        val connection = (URL(OPENAI).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val retryAfter = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
            return Reply(status, text, retryAfter)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseReply(text: String, apiKey: String): Raw {
        val message = try {
            JSONObject(text).getJSONArray("choices").getJSONObject(0)
        } catch (malformed: JSONException) {
            return Raw(null, "OpenAI replied in an unexpected format.")
        }
        val finish = message.optString("finish_reason")
        val body = message.optJSONObject("message")
            ?: return Raw(null, "OpenAI replied in an unexpected format.")
        if (!body.isNull("refusal")) {
            val refusal = body.optString("refusal")
            if (refusal.isNotBlank()) return Raw(null, "OpenAI declined: ${clip(refusal, apiKey)}")
        }
        val content = if (body.isNull("content")) "" else body.optString("content")
        if (content.isBlank()) return Raw(null, "OpenAI replied with no text.")
        val json = jsonObject(content)
        return when {
            json != null -> Raw(json, null)
            finish == "length" -> Raw(null, "OpenAI's reply was cut off before the JSON ended.")
            else -> Raw(null, "OpenAI replied, but it was not JSON. ${clip(content, apiKey)}")
        }
    }

    private fun openAiError(status: Int, body: String, apiKey: String): String {
        val message = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val detail = clip(message.ifBlank { body }, apiKey)
        return if (detail.isBlank()) "OpenAI API $status." else "OpenAI API $status: $detail"
    }

    private fun jsonObject(text: String): JSONObject? {
        val trimmed = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(trimmed.substring(start, end + 1)) }.getOrNull()
    }

    private fun clip(text: String, apiKey: String): String {
        val hidden = if (apiKey.isBlank()) text else text.replace(apiKey, "[key]")
        return hidden.replace('\n', ' ').trim().take(180)
    }
}
