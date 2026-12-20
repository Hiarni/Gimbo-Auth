package dev.hiarni.gimbo.auth

import java.io.InputStream
import java.text.Normalizer
import java.util.Locale

/**
 * Eingebaute Logos (Simple Icons, CC0) aus assets/brands, ganz ohne Netz. Erzeugt mit Gimbo-Auth-Tools/brands.py.
 * index.tsv (Name, Farbe, Suchschlüssel) wird einmal gelesen; die Pfade liegen nach Anfangszeichen in kleinen Teilen
 * und werden nur bei Bedarf geladen (die letzten paar Teile bleiben im Speicher). Reines Kotlin, damit testbar.
 */
object Brands {
    class Brand(val slug: String, val title: String, val color: Long, val keys: List<String>)

    /** Öffnet eine Datei aus assets/brands (in der App über AssetManager, in Tests aus dem Quellordner). */
    @Volatile var opener: ((String) -> InputStream)? = null

    private var all: List<Brand>? = null
    private var byKey: Map<String, Brand> = emptyMap()
    private var bySlug: Map<String, Brand> = emptyMap()

    @Synchronized
    private fun index(): List<Brand> {
        all?.let { return it }
        val open = opener ?: return emptyList()
        val list = runCatching {
            open("index.tsv").bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { l ->
                    val p = l.split('\t')
                    if (p.size < 4) null else Brand(p[0], p[1], 0xFF000000 or p[2].toLong(16), p[3].split(','))
                }.toList()
            }
        }.getOrDefault(emptyList())
        val keys = HashMap<String, Brand>()
        list.forEach { b -> b.keys.forEach { k -> keys.putIfAbsent(k, b) } }
        byKey = keys
        bySlug = list.associateBy { it.slug }
        all = list
        return list
    }

    /** Im Hintergrund vorladen, damit die erste Liste nicht wartet. */
    fun preload() { index() }

    /** Wie norm() in brands.py: klein, & -> and, + -> plus, ohne Akzente, nur a–z und 0–9. */
    fun norm(s: String): String {
        val n = Normalizer.normalize(s.lowercase(Locale.ROOT).replace("&", "and").replace("+", "plus"), Normalizer.Form.NFKD)
        return n.filter { it.code < 128 && it.isLetterOrDigit() }
    }

    fun get(slug: String): Brand? { index(); return bySlug[slug] }

    private val skip = setOf("www", "accounts", "account", "login", "auth", "id", "sso", "my", "app", "secure", "signin")

    /**
     * Logo zum Anbieter: erst der ganze Name („Epic Games“), dann einzelne Wörter („Google Mail“) und Teile einer
     * Adresse („accounts.google.com“). Einzelne Wörter erst ab 3 Zeichen, damit kurze Namen nicht falsch treffen.
     */
    fun match(issuer: String): Brand? {
        if (issuer.isBlank()) return null
        index()
        byKey[norm(issuer)]?.let { return it }
        for (word in issuer.split(Regex("[\\s:/()\\[\\]|,_-]+"))) {
            val parts = if ('.' in word) word.split('.').dropLast(1).filter { it.lowercase(Locale.ROOT) !in skip } else listOf(word)
            for (p in parts) {
                val k = norm(p)
                if (k.length >= 3) byKey[k]?.let { return it }
            }
        }
        return null
    }

    /** Suche für die Logo-Auswahl: erst Namen, die so beginnen, dann solche, die es enthalten. */
    fun search(query: String, limit: Int = 60): List<Brand> {
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        val list = index()
        val starts = list.filter { b -> b.keys.any { it.startsWith(q) } }.sortedBy { b -> b.keys.filter { it.startsWith(q) }.minOf { it.length } }
        val contains = list.filter { b -> b !in starts && b.keys.any { q in it } }
        return (starts + contains).take(limit)
    }

    private val chunks = object : LinkedHashMap<Char, Map<String, String>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Char, Map<String, String>>?) = size > 6
    }

    /** SVG-Pfad (viewBox 0 0 24 24) zum Slug, oder null. Liest Dateien: im Hintergrund aufrufen. Eigene Sperre, damit es nicht auf index() wartet. */
    fun path(slug: String): String? = synchronized(chunks) { pathLocked(slug) }

    private fun pathLocked(slug: String): String? {
        if (slug.isEmpty()) return null
        val c = slug[0]
        val map = chunks[c] ?: runCatching {
            val open = opener ?: return null
            open("$c.tsv").bufferedReader().useLines { lines ->
                lines.mapNotNull { l -> l.indexOf('\t').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            }
        }.getOrNull()?.also { chunks[c] = it } ?: return null
        return map[slug]
    }
}

/**
 * Logo eines Kontos: [Entry.icon] "b:<slug>" = selbst gewählt, "" = automatisch nach dem Anbieter, sonst keins
 * (Buchstabe, Symbol, Emoji, Bild).
 */
fun Entry.brand(): Brands.Brand? = when {
    icon.startsWith("b:") -> Brands.get(icon.substring(2))
    icon.isEmpty() -> Brands.match(issuer)
    else -> null
}
