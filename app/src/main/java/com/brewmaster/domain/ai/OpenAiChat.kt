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
    const val DEFAULT_MODEL = "gpt-4o-mini"

    /**
     * The model every call uses. Set from Settings through AiKeyStore; any model the
     * key's account can use works, since the model is just a field in the request.
     * Photo steps (roast, label) need a model that accepts images.
     */
    @Volatile
    var model: String = DEFAULT_MODEL

    /** Models the Settings screen offers. Others can be typed; "Test" shows whether the key can use one. */
    val SUGGESTED_MODELS = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1", "gpt-5-mini", "gpt-5")

    /**
     * Reasoning models (o-series, gpt-5 except the chat variants) refuse temperature,
     * seed and max_tokens, and spend tokens on thinking before the answer.
     */
    private fun isReasoningModel(name: String): Boolean {
        val m = name.lowercase()
        if (m.startsWith("gpt-5-chat")) return false
        return m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") || m.startsWith("gpt-5")
    }

    /** A tiny text request, for the Settings "Test" button: which model answered, or the API's error. */
    fun test(apiKey: String): String {
        val raw = chat(apiKey, "Reply with a JSON object: {\"ok\":true}", null, 50, false)
        return if (raw.json != null) "OK · $model answered." else raw.error ?: "No reply."
    }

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
        val modelNow = model
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "Reply with one JSON object and nothing else."))
            .put(JSONObject().put("role", "user").put("content", content))

        // Three request shapes, tried in order when the API says a parameter is unsupported:
        // the shape for this model, a minimal one, and one without response_format.
        fun body(shape: Int): String {
            val json = JSONObject().put("model", modelNow).put("messages", messages)
            when {
                shape == 0 && !isReasoningModel(modelNow) -> {
                    // 0 and a fixed seed: the same question should give the same grind, not a new guess each time.
                    json.put("temperature", 0)
                    json.put("seed", 7)
                    json.put("max_tokens", maxTokens)
                }
                shape == 0 -> {
                    // Thinking tokens come out of the same budget, so leave room for them.
                    json.put("max_completion_tokens", maxTokens + 3000)
                    if (!modelNow.lowercase().startsWith("o1")) json.put("reasoning_effort", "low")
                }
                else -> json.put("max_completion_tokens", maxTokens + 3000)
            }
            if (shape < 2) json.put("response_format", JSONObject().put("type", "json_object"))
            return json.toString()
        }

        var shape = 0
        var reply: Reply? = null
        var lastError: Exception? = null
        var retried = false
        var guard = 0
        while (guard < 5) {
            guard++
            reply = null
            try {
                reply = post(apiKey, body(shape))
                lastError = null
            } catch (error: Exception) {
                // Network, TLS, or a broken stream: never let it crash the screen.
                lastError = error
            }
            val current = reply
            if (current != null && current.status == 400 && shape < 2 && unsupportedParameter(current.body)) {
                shape++
                continue
            }
            val retry = when {
                current == null -> lastError !is java.net.SocketTimeoutException
                current.status == 429 && !current.body.contains("insufficient_quota") -> true
                current.status >= 500 -> true
                else -> false
            }
            if (!retry || retried) break
            retried = true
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

    /** The API's way of saying this model does not take that parameter or value. */
    private fun unsupportedParameter(body: String): Boolean {
        val text = body.lowercase()
        return "unsupported_parameter" in text || "unsupported_value" in text ||
            "unsupported parameter" in text || "unsupported value" in text ||
            "not supported with this model" in text || "does not support" in text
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
