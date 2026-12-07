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
 * The only AI call in the app. The key is the one the user saved.
 * Do not log the key, the header, or the request.
 * The prompt tells the model to ignore text printed on the photo.
 */
object EzBrewClient {
    private const val ENDPOINT = "https://api.openai.com/v1/chat/completions"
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

    fun readRoast(apiKey: String, jpeg: ByteArray): EzBrewAdvice? {
        val prompt = """
            Look at the coffee beans by color and surface only.
            Ignore every word, label, and printed roast name in the picture.
            Do not give an Agtron number.
            readsLight is true only when the beans look light.
            roast is espresso, omni, or filter.
            Reply with JSON only: {"roast":"filter","readsLight":true}
        """.trimIndent()
        val json = call(apiKey, jpeg, prompt) ?: return null
        val roast = roastOf(json.optString("roast")) ?: return null
        return EzBrewAdvice(
            roast = roast,
            readsLight = json.optBoolean("readsLight", roast == RoastClass.FILTER),
            grindSetting = "",
            methodId = "",
            methodName = "",
            tempMin = 0,
            tempMax = 0,
            fromDevice = false
        )
    }

    fun advise(apiKey: String, jpeg: ByteArray, manual: Boolean, grinder: String): EzBrewAdvice? {
        val style = if (manual) "manual" else "espresso"
        val prompt = """
            Look at the coffee beans by color and surface only.
            Ignore every word, label, and printed roast name in the picture.
            Do not give an Agtron number.
            The user will brew $style.
            Grinder: $grinder.
            Timemore Sculptor 078 moves the burrs about 25 microns per step. For that grinder, grindSetting is the step number.
            For any other grinder, grindSetting is that grinder's own dial or clicks, not a micron size alone.
            If the beans read light, prefer a manual filter method.
            methodId must be one of: ${METHODS.keys.joinToString(", ")}.
            Reply with JSON only:
            {"roast":"filter","readsLight":true,"grindSetting":"24","grindUnit":"steps","methodId":"hoffmann","tempMin":94,"tempMax":97}
        """.trimIndent()
        val json = call(apiKey, jpeg, prompt) ?: return null
        val roast = roastOf(json.optString("roast")) ?: RoastClass.OMNI
        val methodId = json.optString("methodId").takeIf { it in METHODS } ?: planFor(roast).techniqueId
        val unit = json.optString("grindUnit")
        val setting = json.optString("grindSetting").trim()
        val shown = listOf(setting, unit).filter { it.isNotBlank() }.joinToString(" ")
        var min = json.optInt("tempMin", 0)
        var max = json.optInt("tempMax", 0)
        if (min !in 80..100 || max !in 80..100) {
            min = planFor(roast).tempMin
            max = planFor(roast).tempMax
        }
        if (min > max) min = max
        return EzBrewAdvice(
            roast = roast,
            readsLight = json.optBoolean("readsLight", roast == RoastClass.FILTER),
            grindSetting = shown.ifBlank { fallbackDial(grinder, if (manual) planFor(roast).manualGrind else planFor(roast).espressoGrind) },
            methodId = methodId,
            methodName = METHODS[methodId] ?: planFor(roast).techniqueName,
            tempMin = min,
            tempMax = max,
            fromDevice = false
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

    private fun roastOf(raw: String): RoastClass? = when (raw.trim().lowercase()) {
        "espresso" -> RoastClass.ESPRESSO
        "omni" -> RoastClass.OMNI
        "filter" -> RoastClass.FILTER
        else -> null
    }

    private fun call(apiKey: String, jpeg: ByteArray, prompt: String): JSONObject? {
        if (apiKey.isBlank() || jpeg.isEmpty()) return null
        val image = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        val body = JSONObject()
            .put("model", "gpt-4o-mini")
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "content",
                            JSONArray()
                                .put(JSONObject().put("type", "text").put("text", prompt))
                                .put(
                                    JSONObject()
                                        .put("type", "image_url")
                                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$image"))
                                )
                        )
                )
            )
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        return try {
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: return null
            if (connection.responseCode !in 200..299) return null
            val content = JSONObject(text)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
            JSONObject(content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
