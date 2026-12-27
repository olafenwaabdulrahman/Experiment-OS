package com.example.core

import android.content.Context
import java.util.Locale

/**
 * Provides Ria with unlimited offline and online access to the full Experiment OS
 * documentation (bundled asset + any newer docs delivered via sequential delta updates).
 */
object RiaDocsKnowledge {
    private const val ASSET_NAME = "experiment_os_docs.md"

    @Volatile
    private var cachedDocs: String? = null

    @Volatile
    private var cachedLastMod: Long = -1L

    fun invalidateCache() {
        cachedDocs = null
        cachedLastMod = -1L
    }

    fun loadFullDocs(context: Context): String {
        val patchedFile = DeltaUpdateManager.activeDocsFile(context)
        val mod = if (patchedFile.exists()) patchedFile.lastModified() else 0L
        val existing = cachedDocs
        if (existing != null && cachedLastMod == mod) return existing

        val text = try {
            if (patchedFile.exists() && patchedFile.length() > 100L) {
                patchedFile.readText()
            } else {
                context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            }
        } catch (_: Exception) {
            "Experiment OS 2.0 documentation unavailable."
        }
        cachedDocs = text
        cachedLastMod = mod
        return text
    }

    /**
     * Parses docs into clean markdown sections for fast offline lookup inside Ria.
     */
    private fun parseSections(docs: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val lines = docs.lines()
        var heading = "Experiment OS Documentation"
        val body = StringBuilder()

        fun flush() {
            val content = body.toString().trim()
            if (content.isNotEmpty()) result.add(heading to content)
            body.clear()
        }

        for (line in lines) {
            if (line.startsWith("## ") || line.startsWith("### ")) {
                flush()
                heading = line.removePrefix("### ").removePrefix("## ").trim()
            } else {
                body.appendLine(line)
            }
        }
        flush()
        return result
    }

    /**
     * Answers documentation/how-to/feature/what's-new questions directly offline with no
     * network needed and no character truncation beyond readable chat formatting.
     */
    fun findOfflineAnswer(context: Context, query: String): String? {
        val q = query.lowercase(Locale.US).trim()
        val isDocsIntent = listOf(
            "what's new", "whats new", "changelog", "release note", "feature",
            "how to", "how do", "how does", "guide", "tutorial", "explain",
            "delta update", "sequential update", "chunk", "backup", "eosbak",
            "wallpaper", "widget", "pin lock", "app lock", "global search",
            "storage analyzer", "battery analyzer", "factory reset", "uninstall",
            "nanoide", "build apk", "web app", "zip app", "control shade",
            "troubleshoot", "404", "working principle", "docs", "readme", "manual"
        ).any { it in q }

        if (!isDocsIntent) return null

        val docs = loadFullDocs(context)
        val sections = parseSections(docs)
        if (sections.isEmpty()) return null

        val stopWords = setOf(
            "the", "and", "for", "with", "how", "does", "what", "are", "you", "can",
            "this", "that", "from", "into", "about", "use", "using", "app", "show",
            "tell", "please", "experiment", "os", "is", "to", "in", "on", "of", "a", "an", "do"
        )
        val tokens = q.split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in stopWords }
            .ifEmpty { q.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 } }

        val ranked = sections.map { (title, content) ->
            val tLow = title.lowercase(Locale.US)
            val cLow = content.lowercase(Locale.US)
            var score = 0
            if (("what's new" in q || "whats new" in q || "changelog" in q) && "what's new" in tLow) score += 12
            if (("working principle" in q || "architecture" in q) && "working principles" in tLow) score += 10
            if (("delta" in q || "sequential" in q || "update" in q || "chunk" in q) && "delta update" in tLow) score += 10
            if (("reset" in q || "uninstall" in q) && "reset" in tLow) score += 10
            if (("backup" in q || "restore" in q || "eosbak" in q) && "backup" in tLow) score += 10
            if (("wallpaper" in q || "widget" in q) && ("wallpaper" in tLow || "widget" in tLow)) score += 10
            if (("pin" in q || "lock" in q) && "lock" in tLow) score += 10
            if (("search" in q) && "search" in tLow) score += 10
            if (("nanoide" in q || "build" in q) && "nanoide" in tLow) score += 10
            if (("troubleshoot" in q || "404" in q || "error" in q) && "troubleshoot" in tLow) score += 10
            if (("feature" in q || "utilities" in q) && ("feature" in tLow || "utilities" in tLow)) score += 8
            if (("shade" in q || "close" in q) && "troubleshoot" in tLow) score += 8
            if (("web app" in q || "zip app" in q) && "web app" in tLow) score += 10
            if (("docs" in q || "readme" in q || "manual" in q) && "what's new" in tLow) score += 6

            tokens.forEach { tok ->
                if (tok in tLow) score += 4
                if (tok in cLow) score += 2
            }
            Triple(title, content, score)
        }.filter { it.third > 0 }
            .sortedByDescending { it.third }
            .take(2)

        if (ranked.isEmpty()) return null

        return ranked.joinToString("\n\n") { (title, content, _) ->
            "[$title]\n$content"
        }
    }

    /**
     * Builds the full system-context addendum so cloud AI models (Firebase AI Logic & Gemma 4 31B)
     * have unlimited access to the entire current Experiment OS documentation.
     */
    fun buildSystemDocsContext(context: Context): String {
        val docs = loadFullDocs(context)
        return "You are Ria, the built-in privacy-first assistant of Experiment OS. " +
            "You have full unlimited access to the official Experiment OS documentation below. " +
            "Use it accurately to answer questions about features, how-to steps, what's new, delta updates, " +
            "troubleshooting, and working principles. Be clear, concise, and practical.\n\n" +
            "--- EXPERIMENT OS OFFICIAL DOCS ---\n" +
            docs +
            "\n--- END DOCS ---"
    }
}
