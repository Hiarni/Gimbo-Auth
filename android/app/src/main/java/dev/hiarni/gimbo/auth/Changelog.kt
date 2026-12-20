package dev.hiarni.gimbo.auth

import android.content.Context
import java.util.Locale

/** Eine Version aus dem eingebauten Changelog: Hauptpunkte und Fehlerbehebungen (wie Gimbo Air). */
data class ChangelogEntry(val version: String, val points: List<String>, val fixes: List<String>)

object Changelog {
    fun load(ctx: Context): List<ChangelogEntry> = runCatching {
        val file = if (Locale.getDefault().language == "de") "changelog.de.md" else "changelog.en.md"
        parse(ctx.assets.open(file).bufferedReader().use { it.readText() })
    }.getOrDefault(emptyList())

    private val fixRow = Regex("""^\|\s*<picture>.*?</picture>\s*\|(.*)\|\s*$""")

    /** „## X.Y.Z“, darunter „- Punkt“ und Zeilen der Fehler-Tabelle „| <Abzeichen> | Text |“. */
    fun parse(markdown: String): List<ChangelogEntry> {
        val out = mutableListOf<ChangelogEntry>()
        var version: String? = null
        var points = mutableListOf<String>()
        var fixes = mutableListOf<String>()
        fun flush() {
            version?.let { out += ChangelogEntry(it, points, fixes) }
            points = mutableListOf()
            fixes = mutableListOf()
        }
        for (raw in markdown.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("## ") -> {
                    flush()
                    version = line.drop(3).trim()
                }
                version == null -> Unit
                line.startsWith("- ") -> points += clean(line.drop(2))
                else -> fixRow.find(line)?.let { fixes += clean(it.groupValues[1]) }
            }
        }
        flush()
        return out
    }

    private fun clean(s: String) = s.replace("**", "").replace("`", "").trim()
}
