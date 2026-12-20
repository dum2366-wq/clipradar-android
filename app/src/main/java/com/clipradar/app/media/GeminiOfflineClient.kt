package com.clipradar.app.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Optional online helper that sends only a lightweight mono .m4a (16kHz 32kbps)
 * to Gemini API when the user provides a `GEMINI_API_KEY`.
 */
object GeminiOfflineClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun analyzeLightweightAudio(
        apiKey: String,
        m4aFile: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "GEMINI_API_KEY belum diisi" }
            require(m4aFile.exists() && m4aFile.length() > 0L) { "File audio ringan (.m4a) belum tersedia" }

            val audioBytes = m4aFile.readBytes()
            val encoded = Base64.getEncoder().encodeToString(audioBytes)
            val prompt = "Analisis audio ini dan kembalikan JSON daftar 5 momen paling viral/FYP " +
                "dengan field startSec, endSec, reason, transcriptRingkas, dan hookHeadline (Bahasa Indonesia)."

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", prompt))
                                .put(
                                    JSONObject().put(
                                        "inlineData",
                                        JSONObject()
                                            .put("mimeType", "audio/mp4")
                                            .put("data", encoded)
                                    )
                                )
                        )
                    )
                )
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Gemini API error ${response.code}: $text")
                }
                text
            }
        }
    }

    /**
     * Translates subtitle lines (JP/EN -> casual Indonesian VTuber clipper style)
     * while preserving terms like chat, superchat, scuff, collab, seiso, yabai
     * and keeping every cue's `startMs` / `endMs` unchanged.
     */
    suspend fun translateClipperStyle(
        apiKey: String,
        cues: List<com.clipradar.app.data.TranscriptCue>
    ): Result<List<com.clipradar.app.data.TranscriptCue>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "GEMINI_API_KEY belum aktif" }
            if (cues.isEmpty()) return@runCatching emptyList()

            val numbered = cues.mapIndexed { idx, cue -> "${idx + 1}. ${cue.text}" }.joinToString("\n")
            val prompt = "Terjemahkan dan rapikan baris subtitle klip VTuber berikut (JP/EN -> Bahasa Indonesia santai khas clipper). " +
                "Pertahankan istilah seperti chat, superchat, scuff, collab, seiso, yabai. " +
                "JANGAN ubah jumlah baris. Kembalikan HANYA JSON array berisi string terjemahan berurutan.\n\n$numbered"

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    )
                )
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Gemini translate error ${response.code}: $body")
                val rawText = JSONObject(body)
                    .getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text")
                val jsonStart = rawText.indexOf('[')
                val jsonEnd = rawText.lastIndexOf(']')
                val arr = if (jsonStart >= 0 && jsonEnd > jsonStart) {
                    JSONArray(rawText.substring(jsonStart, jsonEnd + 1))
                } else {
                    JSONArray()
                }
                cues.mapIndexed { idx, cue ->
                    val translated = if (idx < arr.length()) arr.optString(idx, cue.text).trim() else cue.text
                    cue.copy(text = translated.ifBlank { cue.text })
                }
            }
        }
    }
}
