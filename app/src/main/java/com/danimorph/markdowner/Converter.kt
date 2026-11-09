package com.danimorph.markdowner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.dankito.readability4j.extended.Readability4JExtended
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.mozilla.universalchardet.UniversalDetector
import io.github.furstenheim.CopyDown
import io.github.furstenheim.OptionsBuilder
import io.github.furstenheim.HeadingStyle
import io.github.furstenheim.CodeBlockStyle
import java.io.IOException
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MarkdownArticle(
    val url: String,
    val content: String,
    val title: String,
    val author: String,
    val excerpt: String,
    val creationDate: String,
) {
    /// Set when the user runs the AI summarizer; a "## Summary" section then
    /// appears above the original content in the assembled document.
    var summary: String? = null

    val frontMatter: String
        get() = "---\ncreated: $creationDate\nsource: $url\nauthor: $author\n---\n\n"

    val sourceLinkSection: String
        get() = "Source: $url\n\n"

    val excerptSection: String
        get() = "## Excerpt\n\n> $excerpt\n\n"

    fun assembleDocument(
        includeFrontMatter: Boolean,
        includeImages: Boolean,
        includeExcerpt: Boolean,
        includeBody: Boolean,
    ): String {
        val front = if (includeFrontMatter) frontMatter else ""
        val body = if (includeBody) {
            val base = if (includeImages) content else stripImages(content)
            if (summary.isNullOrBlank()) base else "## Summary\n\n$summary\n\n---\n\n$base"
        } else ""
        val excerpt = if (includeExcerpt) excerptSection else ""
        return "$front# $title\n\n$sourceLinkSection$excerpt$body"
    }
}

object Converter {

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .build()

    suspend fun convertPage(url: String): MarkdownArticle = withContext(Dispatchers.Default) {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd'T'hh:mm:ss", Locale.US)
        val created = dateFmt.format(Date())

        val bytes = fetch(url)
        val charset = detectCharset(bytes)
        val html = String(bytes, charset)

        val article = Readability4JExtended(url, html).parse()
        val contentHtml = article.content ?: ""
        val title = article.title ?: ""

        val markdown = removeDuplicateTitleHeadings(htmlToMarkdown(contentHtml), title)

        MarkdownArticle(
            url = url,
            content = markdown,
            title = title,
            author = article.byline ?: "",
            excerpt = article.excerpt ?: "",
            creationDate = created,
        )
    }

    private fun fetch(url: String): ByteArray {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (compatible; Markdowner/1.0)")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            return response.body?.bytes() ?: throw IOException("Empty response body")
        }
    }

    private fun detectCharset(bytes: ByteArray): Charset {
        val detector = UniversalDetector(null)
        detector.handleData(bytes, 0, minOf(bytes.size, 65536))
        detector.dataEnd()
        val detected = detector.detectedCharset ?: return Charsets.UTF_8
        return runCatching { Charset.forName(detected) }.getOrDefault(Charsets.UTF_8)
    }

    fun htmlToMarkdown(html: String): String {
        val options = OptionsBuilder.anOptions()
            .withHeadingStyle(HeadingStyle.ATX)
            .withCodeBlockStyle(CodeBlockStyle.FENCED)
            .withBulletListMaker("-")
            .withHr("---")
            .build()
        val markdown = CopyDown(options).convert(html)
        return injectCodeLanguages(html, markdown)
    }

    /// Turndown-style fenced blocks carry no language tag; CopyDown emits plain
    /// fences. Map each pre>code block (document order) back onto its fence.
    private fun injectCodeLanguages(html: String, markdown: String): String {
        val langs = Jsoup.parseBodyFragment(html)
            .select("pre > code")
            .mapNotNull { code -> languageOf(code).ifEmpty { null } }
        if (langs.isEmpty()) return markdown

        val fence = Regex("^[ \\t]*```.*$", RegexOption.MULTILINE)
        val matches = fence.findAll(markdown).toList()
        if (matches.isEmpty()) return markdown

        val out = StringBuilder()
        var last = 0
        var index = 0 // opening fences are the even occurrences (0, 2, 4, ...)
        for (match in matches) {
            out.append(markdown, last, match.range.first)
            if (index % 2 == 0) {
                out.append("```").append(langs.getOrNull(index / 2).orEmpty())
            } else {
                out.append(match.value)
            }
            index++
            last = match.range.last + 1
        }
        out.append(markdown, last, markdown.length)
        return out.toString()
    }

    private fun languageOf(code: Element): String {
        var el: Element? = code
        while (el != null) {
            for (cls in el.classNames()) {
                Regex("language-(\\S+)").find(cls)?.let { return it.groupValues[1] }
            }
            el = el.parent()
        }
        return ""
    }
}

/// Removes every ATX H1 line that repeats the article title, so the single
/// heading prepended at assembly time is the only occurrence in the document.
/// Lines inside fenced code blocks are never touched.
fun removeDuplicateTitleHeadings(markdown: String, title: String): String {
    val normalizedTitle = normalizeForTitleComparison(title)
    if (normalizedTitle.isEmpty()) return markdown

    val atxH1 = Regex("^#\\s+(.+?)\\s*#*\\s*$")
    val fence = Regex("^\\s*(`{3,}|~{3,})")
    var openFence = ""
    val lines = markdown.split("\n")
    val kept = mutableListOf<String>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val fenceMatch = fence.find(line)
        if (fenceMatch != null) {
            val marker = fenceMatch.groupValues[1]
            if (openFence.isEmpty()) {
                openFence = marker
            } else if (marker[0] == openFence[0] && marker.length >= openFence.length) {
                openFence = ""
            }
            kept.add(line)
            i++
            continue
        }
        if (openFence.isEmpty()) {
            val heading = atxH1.find(line)
            if (heading != null &&
                normalizeForTitleComparison(heading.groupValues[1]) == normalizedTitle
            ) {
                if (i + 1 < lines.size && lines[i + 1].isBlank()) i++
                i++
                continue
            }
        }
        kept.add(line)
        i++
    }
    return kept.joinToString("\n")
}

private fun normalizeForTitleComparison(text: String): String =
    text.replace("\\", "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .lowercase()

/// Removes markdown images (![alt](url)) from the converted body when the
/// "Include images" toggle is off. Link targets are left untouched.
fun stripImages(markdown: String): String =
    markdown.replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), "")
