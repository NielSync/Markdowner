package com.danimorph.markdowner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SummarizerConfig(
    val endpoint: String,
    val apiKey: String,
    val model: String,
)

object Summarizer {

    const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()

    suspend fun summarize(config: SummarizerConfig, articleMarkdown: String): String =
        withContext(Dispatchers.IO) {
            val prompt = """
                You are an article summarization assistant. Summarize the following
                article, which is already in Markdown format.
                Requirements:
                - Start with a one-paragraph overview.
                - Follow with 3-8 concise bullet points of the key facts.
                - Keep the entire summary under 250 words.
                - Respond with Markdown only (## headings and - bullets are allowed).
                - Output nothing except the summary itself.
            """.trimIndent()
            val fullPrompt = "$prompt\n\n---\n\n$articleMarkdown"
            val endpoint = resolveEndpoint(config.endpoint, config.apiKey)
            val text = if (endpoint.contains(":generateContent")) {
                gemini(endpoint, fullPrompt)
            } else {
                openAi(endpoint, config.apiKey, config.model, fullPrompt)
            }
            text.ifBlank { throw IOException("The model returned an empty response") }
        }

    /// One URL field covers every provider: Gemini URLs (containing
    /// `:generateContent`) get the API key appended as ?key=; everything else
    /// is treated as an OpenAI-compatible chat endpoint (/chat/completions is
    /// appended when missing).
    private fun resolveEndpoint(raw: String, apiKey: String): String {
        val endpoint = raw.trim().trimEnd('/')
        return when {
            endpoint.contains(":generateContent") ->
                if (endpoint.contains("?key=")) endpoint else "$endpoint?key=$apiKey"
            endpoint.contains("generativelanguage.googleapis.com") ->
                throw IOException(
                    "Gemini endpoints must include the model name and ':generateContent'"
                )
            endpoint.endsWith("chat/completions") -> endpoint
            else -> "$endpoint/chat/completions"
        }
    }

    private fun gemini(endpoint: String, prompt: String): String {
        val body = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            ),
        )
        return post(endpoint, body).let { json ->
            val candidates = json.optJSONArray("candidates")
                ?: throw IOException(
                    "Gemini error: ${json.optJSONObject("error")?.optString("message") ?: "no candidates"}"
                )
            val parts = candidates.getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text"))
                }
            }.trim()
        }
    }

    private fun openAi(endpoint: String, apiKey: String, model: String, prompt: String): String {
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt)
                ),
            )
        return post(endpoint, body, "Authorization" to "Bearer $apiKey").let { json ->
            val choices = json.optJSONArray("choices")
                ?: throw IOException(
                    "API error: ${json.optJSONObject("error")?.optString("message") ?: "no choices"}"
                )
            choices.getJSONObject(0).getJSONObject("message").optString("content").trim()
        }
    }

    private fun post(url: String, body: JSONObject, header: Pair<String, String>? = null): JSONObject {
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .apply { header?.let { header(it.first, it.second) } }
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${text.take(300)}")
            }
            return JSONObject(text)
        }
    }
}
