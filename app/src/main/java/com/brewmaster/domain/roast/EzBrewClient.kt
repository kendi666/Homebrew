package com.brewmaster.domain.roast

import android.util.Base64
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.model.planFor
import com.brewmaster.domain.usecase.GetGrindConversionProfilesUseCase
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class EzGrinderOption(
    val label: String,
    /** Id on the brew screen wheel, when this grinder is one of those. */
    val dashboardId: String? = null
)

val EZ_GRINDERS = listOf(
    EzGrinderOption("1Zpresso K-Ultra", "1zpresso_k_ultra"),
    EzGrinderOption("1Zpresso K-Pro / K-Max / K-Plus", "1zpresso_k_pro_max_plus"),
    EzGrinderOption("1Zpresso X-Ultra", "1zpresso_x_ultra"),
    EzGrinderOption("1Zpresso ZP6", "1zpresso_zp6"),
    EzGrinderOption("Comandante C40 MK4", "comandante_c40_mk4"),
    EzGrinderOption("Timemore C3", "timemore_c3"),
    EzGrinderOption("Timemore Sculptor 078"),
    EzGrinderOption("Baratza Encore", "baratza_encore"),
    EzGrinderOption("Kingrinder K6", "kingrinder_k6"),
    EzGrinderOption("Guerrero GR 64 Pro"),
    EzGrinderOption("MHW-3 Bomber Blade R3", "mhw3bomber_blade_r3")
)

data class EzOutcome(
    val advice: EzBrewAdvice?,
    /** Why the Cursor call did not produce advice. Null when [advice] came from Cursor. */
    val error: String?
)

data class EzBrewAdvice(
    val roast: RoastClass,
    val readsLight: Boolean,
    val grindSetting: String,
    val methodId: String,
    val methodName: String,
    val tempMin: Int,
    val tempMax: Int,
    /** True when the on-device map was used instead of the AI. */
    val fromDevice: Boolean
)

/**
 * An sk- key calls OpenAI vision. A crsr_ key cannot. Do not log the key.
 */
object EzBrewClient {
    const val NO_VISION = "A Cursor API key cannot request a photo completion. Cursor's API runs coding agents, not a vision model that returns text."
    private const val OPENAI = "https://api.openai.com/v1/chat/completions"
    private val METHODS = mapOf(
        "hoffmann" to "James Hoffmann",
        "kasuya_46" to "Kasuya 4:6",
        "neo_kasuya_10" to "Neo Kasuya 10",
        "matt_winton_5_pour" to "Winton 5 Pour",
        "rao" to "Scott Rao",
        "osmotic" to "Osmotic Flow",
        "hario_switch_hybrid" to "Hario Switch Hybrid",
        "ryan_wibawa" to "Ryan Wibawa",
        "kasuya_devils" to "Devil's Recipe",
        "single_cup" to "Single Cup",
        "george_peng_2025" to "George Peng 2025",
        "selene" to "Selene",
        "bypass" to "Bypass"
    )

    fun readRoast(apiKey: String, jpeg: ByteArray): EzOutcome {
        val prompt = """
            Look at the coffee beans by color and surface only.
            Ignore every word, label, and printed roast name in the picture.
            Do not give an Agtron number.
            readsLight is true only when the beans look light.
            roast is espresso, omni, or filter.
            Reply with JSON only: {"roast":"filter","readsLight":true}
        """.trimIndent()
        val raw = vision(apiKey, jpeg, prompt)
        val json = raw.json ?: return EzOutcome(null, raw.error ?: "The OpenAI call failed.")
        val roast = roastOf(json.optString("roast"))
            ?: return EzOutcome(null, "OpenAI replied, but the roast class was missing.")
        return EzOutcome(
            EzBrewAdvice(
                roast = roast,
                readsLight = json.optBoolean("readsLight", roast == RoastClass.FILTER),
                grindSetting = "",
                methodId = "",
                methodName = "",
                tempMin = 0,
                tempMax = 0,
                fromDevice = false
            ),
            null
        )
    }

    fun advise(apiKey: String, jpeg: ByteArray, manual: Boolean, grinder: String): EzOutcome {
        val style = if (manual) "manual" else "espresso"
        val prompt = """
            Look at the coffee beans by color and surface only.
            Ignore every word, label, and printed roast name in the picture.
            Do not give an Agtron number.
            Brew choice: $style.
            Selected grinder: $grinder.
            Recommend the best grind for this photo on that grinder only.
            ${unitHint(grinder)}
            grindSetting is the number in that unit. grindUnit is the unit word.
            Do not reuse a number from another grinder.
            If the beans read light, prefer a manual filter method.
            methodId must be one of: ${METHODS.keys.joinToString(", ")}.
            Reply with JSON only, no sample values:
            {"roast":"","readsLight":false,"grindSetting":"","grindUnit":"","methodId":"","tempMin":0,"tempMax":0}
        """.trimIndent()
        val raw = vision(apiKey, jpeg, prompt)
        val json = raw.json ?: return EzOutcome(null, raw.error ?: "The OpenAI call failed.")
        val roast = roastOf(json.optString("roast")) ?: RoastClass.OMNI
        val methodId = json.optString("methodId").takeIf { it in METHODS } ?: planFor(roast).techniqueId
        val unit = json.optString("grindUnit").trim()
        val setting = json.optString("grindSetting").trim()
        if (setting.isBlank()) {
            return EzOutcome(null, "OpenAI replied without a grind setting for $grinder.")
        }
        val shown = listOf(setting, unit).filter { it.isNotBlank() }.joinToString(" ")
        var min = json.optInt("tempMin", 0)
        var max = json.optInt("tempMax", 0)
        if (min !in 80..100 || max !in 80..100) {
            min = planFor(roast).tempMin
            max = planFor(roast).tempMax
        }
        if (min > max) min = max
        return EzOutcome(
            EzBrewAdvice(
                roast = roast,
                readsLight = json.optBoolean("readsLight", roast == RoastClass.FILTER),
                grindSetting = shown,
                methodId = methodId,
                methodName = METHODS[methodId] ?: planFor(roast).techniqueName,
                tempMin = min,
                tempMax = max,
                fromDevice = false
            ),
            null
        )
    }

    fun fallback(roast: RoastClass, manual: Boolean, grinder: String): EzBrewAdvice {
        val plan = planFor(roast)
        val grind = if (manual) plan.manualGrind else plan.espressoGrind
        return EzBrewAdvice(
            roast = roast,
            readsLight = roast == RoastClass.FILTER,
            grindSetting = fallbackDial(grinder, grind),
            methodId = plan.techniqueId,
            methodName = plan.techniqueName,
            tempMin = plan.tempMin,
            tempMax = plan.tempMax,
            fromDevice = true
        )
    }

    private fun fallbackDial(grinder: String, grind: GrindSize): String {
        val compact = grinder.lowercase().replace(" ", "")
        if (compact.contains("sculptor") && compact.contains("078")) {
            val steps = (grind.microns / 25.0).roundToInt().coerceAtLeast(1)
            return "$steps steps"
        }
        val profiles = GetGrindConversionProfilesUseCase().invoke()
        val profile = profiles.maxByOrNull { score(it.brand, it.name, compact) }
        if (profile != null && score(profile.brand, profile.name, compact) > 0) {
            val dial = profile.formatDial(profile.micronToDial(grind.microns.toDouble()))
            return "$dial ${profile.unitLabel}"
        }
        return "${grind.label} ${grind.microns}μm"
    }

    private fun score(brand: String, name: String, compact: String): Int {
        var score = 0
        val brandKey = brand.lowercase().replace(" ", "")
        if (brandKey.length > 2 && brandKey in compact) score += 2
        name.lowercase().split(' ', '/', '-').forEach { part ->
            val key = part.replace(" ", "")
            if (key.length >= 3 && key in compact) score += 3
        }
        return score
    }

    private fun unitHint(grinder: String): String = when {
        grinder.contains("078") ->
            "Timemore Sculptor 078 moves the burrs about 25 µm per step. grindUnit is steps. Choose the step from the beans and the brew choice."
        grinder.contains("K-Ultra") ->
            "1Zpresso K-Ultra uses a dial with one decimal. grindUnit is dial. Filter settings are usually between 6.5 and 10. Do not answer in steps."
        grinder.contains("C40") ->
            "Comandante C40 uses clicks. grindUnit is clicks."
        grinder.contains("Guerrero") ->
            "Guerrero GR 64 Pro uses its own dial number. grindUnit is dial."
        grinder.contains("ZP6") ->
            "1Zpresso ZP6 uses a dial with one decimal. grindUnit is dial."
        grinder.contains("Encore") ->
            "Baratza Encore uses steps. grindUnit is steps."
        else ->
            "Use this grinder's own dial, clicks, or steps. grindUnit names that unit. Do not answer in microns only."
    }

    private fun roastOf(raw: String): RoastClass? = when (raw.trim().lowercase()) {
        "espresso" -> RoastClass.ESPRESSO
        "omni" -> RoastClass.OMNI
        "filter" -> RoastClass.FILTER
        else -> null
    }

    private data class Raw(val json: JSONObject?, val error: String?)

    /** OpenAI vision. Only an sk- key is sent. The key is not logged. */
    private fun vision(apiKey: String, jpeg: ByteArray, prompt: String): Raw {
        if (apiKey.isBlank()) return Raw(null, "API key is empty.")
        if (apiKey.startsWith("crsr_")) return Raw(null, NO_VISION)
        if (!apiKey.startsWith("sk-")) {
            return Raw(null, "This key is not an OpenAI key. A photo completion needs a key that starts with sk-.")
        }
        if (jpeg.isEmpty()) return Raw(null, "The photo could not be read.")
        val image = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        val body = JSONObject()
            .put("model", "gpt-4o-mini")
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put(
                        "content",
                        JSONArray()
                            .put(JSONObject().put("type", "text").put("text", prompt))
                            .put(
                                JSONObject().put("type", "image_url").put(
                                    "image_url",
                                    JSONObject().put("url", "data:image/jpeg;base64,$image")
                                )
                            )
                    )
                )
            )
        val connection = (URL(OPENAI).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        return try {
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) return Raw(null, openAiError(status, text, apiKey))
            val content = JSONObject(text)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
            val json = jsonObject(content)
            if (json != null) Raw(json, null)
            else Raw(null, "OpenAI replied, but it was not JSON. ${clip(content, apiKey)}")
        } catch (error: Exception) {
            Raw(null, "Could not reach OpenAI. ${error.javaClass.simpleName}")
        } finally {
            connection.disconnect()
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
