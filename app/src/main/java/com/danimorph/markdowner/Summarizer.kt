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
    val provider: String, // "gemini" or "openai"
    val apiKey: String,
    val model: String,
    val baseUrl: String,
)

object Summarizer {

    private const val GEMINI_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/"
    private const val OPENAI_DEFAULT_BASE = "https://api.openai.com/v1"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()

    fun defaultModel(provider: String): String =
        if (provider == "openai") "gpt-4o-mini" else "gemini-2.0-flash"

    fun defaultBaseUrl(provider: String): String =
        if (provider == "openai") OPENAI_DEFAULT_BASE else ""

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
            when (config.provider) {
                "openai" -> openAi(config, fullPrompt)
                else -> gemini(config, fullPrompt)
            }.ifBlank { throw IOException("The model returned an empty response") }
        }

    private fun gemini(config: SummarizerConfig, prompt: String): String {
        val body = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            ),
        )
        val url = "${GEMINI_ENDPOINT}${config.model}:generateContent?key=${config.apiKey}"
        return post(url, body).let { json ->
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

    private fun openAi(config: SummarizerConfig, prompt: String): String {
        val body = JSONObject()
            .put("model", config.model)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt)
                ),
            )
        val url = "${config.baseUrl.trimEnd('/')}/chat/completions"
        return post(url, body, "Authorization" to "Bearer ${config.apiKey}").let { json ->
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
