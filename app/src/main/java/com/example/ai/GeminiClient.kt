package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val USER_KEY_TEXT_MODEL = "gemini-2.5-flash"
private const val USER_KEY_IMAGE_PRIMARY = "gemini-3.1-flash-image"
private const val TIMEOUT_MS = 60_000L

class GeminiClient(private val settingsStore: GeminiSettingsStore) {

    private fun requireKey(): String = settingsStore.currentApiKey().ifBlank {
        error("Gemini is off. Add your own key in Closet settings to use this feature.")
    }

    suspend fun generateStructuredJson(
        prompt: String,
        systemInstruction: String,
        jsonHintForRest: String,
        temperature: Float = 0.65f,
        images: List<Bitmap> = emptyList(),
    ): String = withTimeout(TIMEOUT_MS) {
        callRestGenerateContent(
            apiKey = requireKey(),
            model = USER_KEY_TEXT_MODEL,
            systemInstruction = "$systemInstruction\nReturn only valid JSON matching this schema:\n$jsonHintForRest",
            prompt = prompt,
            images = images,
            expectJson = true,
            temperature = temperature,
        )
    }

    suspend fun generateChatReply(systemContext: String, userPrompt: String): String =
        withTimeout(TIMEOUT_MS) {
            callRestGenerateContent(
                apiKey = requireKey(),
                model = USER_KEY_TEXT_MODEL,
                systemInstruction = systemContext,
                prompt = userPrompt,
                images = emptyList(),
                expectJson = false,
                temperature = 0.7f,
            )
        }

    suspend fun generateTryOnImage(prompt: String, images: List<Bitmap>, daily:Boolean=false, pro:Boolean=false, fourK:Boolean=false): Bitmap =
        withTimeout(if(fourK) 245000L else if(daily) 120000L else TIMEOUT_MS) {
            check(!com.example.LOCAL_AI_ONLY) { "Use the offline fitting room for virtual try-on." }
            callRestGenerateImage(requireKey(), if(pro) "gemini-3-pro-image" else USER_KEY_IMAGE_PRIMARY, prompt, images,daily,fourK)
        }

    private suspend fun callRestGenerateContent(
        apiKey: String,
        model: String,
        systemInstruction: String,
        prompt: String,
        images: List<Bitmap>,
        expectJson: Boolean,
        temperature: Float,
    ): String = withContext(Dispatchers.IO) {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val parts = JSONArray().apply {
            images.forEach { bitmap ->
                put(
                    JSONObject().apply {
                        put(
                            "inline_data",
                            JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", bitmapToBase64(bitmap))
                            }
                        )
                    }
                )
            }
            put(JSONObject().apply { put("text", prompt) })
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                }
            )
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", temperature.toDouble())
                    if (expectJson) {
                        put("responseMimeType", "application/json")
                    }
                }
            )
        }

        val rawResponse = postJson(endpoint, apiKey, payload)
        val root = JSONObject(rawResponse)
        val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw IllegalStateException("No response candidates returned from Gemini.")
        val responseParts = candidate.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("Gemini returned empty content.")
        val textBuilder = StringBuilder()
        for (i in 0 until responseParts.length()) {
            val partText = responseParts.optJSONObject(i)?.optString("text").orEmpty()
            if (partText.isNotBlank()) textBuilder.append(partText)
        }
        val text = textBuilder.toString().trim()
        if (text.isBlank()) throw IllegalStateException("Gemini returned empty text.")
        if (expectJson) stripCodeFenceIfNeeded(text) else text
    }

    private suspend fun callRestGenerateImage(
        apiKey: String,
        model: String,
        prompt: String,
        images: List<Bitmap>, daily:Boolean, fourK:Boolean,
    ): Bitmap = withContext(Dispatchers.IO) {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val payload = imagePayload(images,prompt,model,daily,fourK)
        decodeImageResponse(postJson(endpoint, apiKey, payload))
    }

    internal fun imagePayload(images:List<Bitmap>,prompt:String,model:String,daily:Boolean,fourK:Boolean=false):JSONObject {
        val parts = JSONArray()
        for(image in images) {
            val data=JSONObject().put("mimeType","image/jpeg").put("data",bitmapToBase64(image))
            parts.put(JSONObject().put("inlineData",data))
        }
        parts.put(JSONObject().put("text",prompt))
        val payload=JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put(
                "generationConfig",
                JSONObject().apply {
                    if(daily) put("imageConfig", JSONObject().put("aspectRatio","3:4").put("imageSize",if(fourK) "4K" else if(model=="gemini-3-pro-image") "2K" else "1K"))
                    put("responseModalities", JSONArray().put("IMAGE").put("TEXT"))
                }
            )
        }

        require(payload.toString().toByteArray().size<19_500_000){"Photos are too large. Use Flash with fewer references."}
        return payload
    }

    internal fun decodeImageResponse(rawResponse:String):Bitmap {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates")
        val contentParts = candidates?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IllegalStateException("Gemini did not return any image parts.")

        for (i in 0 until contentParts.length()) {
            val part = contentParts.optJSONObject(i) ?: continue
            if(part.optBoolean("thought",false)) continue
            val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
            val b64 = inlineData?.optString("data").orEmpty()
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded != null) return decoded
            }
        }
        throw IllegalStateException("No generated image was found in the Gemini response.")
    }

    private fun postJson(endpoint: String, apiKey: String, body: JSONObject): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = if(body.optJSONObject("generationConfig")?.optJSONObject("imageConfig")?.optString("imageSize")=="4K") 220_000 else if(endpoint.contains("-image:")) 110_000 else 55_000
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            conn.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if(code==429 && endpoint.contains("-image:")) throw quotaFromResponse(text)
            if (code !in 200..299) {
                error(when (code) {
                    400 -> "Request rejected. Check the API key, image format and model access."
                    401, 403 -> "Gemini rejected the key. Check your key and model access."
                    404 -> "This Gemini model is unavailable for your account."
                    429 -> "Gemini is busy or your request limit has been reached. Try again later."
                    else -> "Gemini request failed (HTTP $code)."
                })
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun stripCodeFenceIfNeeded(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        val lastFence = trimmed.lastIndexOf("```")
        return if (firstNewline > 0 && lastFence > firstNewline) {
            trimmed.substring(firstNewline + 1, lastFence).trim()
        } else {
            trimmed
        }
    }
}
