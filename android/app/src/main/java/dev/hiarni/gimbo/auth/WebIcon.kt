package dev.hiarni.gimbo.auth

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Symbol eines Dienstes direkt von dessen Website laden (für Dienste ohne eingebautes Logo, z. B. Microsoft oder die
 * eigene Bank). Kein fremder Symbol-Dienst dazwischen: Nur die Website selbst erfährt von der Anfrage. Nur https,
 * kleine Dateien, kurze Wartezeit. Das Ergebnis wird wie ein eigenes Bild verschlüsselt im Tresor gespeichert, danach
 * geht nichts mehr ins Netz.
 */
object WebIcon {
    private val host = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

    /** Namen, die nur im eigenen Netz gelten: dorthin geht nie eine Anfrage. */
    private val localTld = setOf("local", "lan", "home", "internal", "intranet", "corp", "localhost", "arpa", "box", "test", "invalid", "example")

    /**
     * Öffentliche Adresse aus der Eingabe: „https://www.Microsoft.com/de“ -> „www.microsoft.com“. null bei keiner Adresse,
     * einer IP-Adresse oder einem Namen aus dem eigenen Netz (Schutz davor, dass ein fremder QR-Code Anfragen ins Heimnetz auslöst).
     */
    fun clean(input: String): String? {
        val s = input.trim().lowercase(Locale.ROOT).substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')
        if (!host.matches(s)) return null
        val tld = s.substringAfterLast('.')
        if (tld.length < 2 || tld.all { it.isDigit() } || tld in localTld) return null
        return s
    }

    /** „www.login.microsoft.com“ -> „microsoft.com“ (grob, „co.uk“ und Ähnliches mit drei Teilen). */
    fun base(host: String): String {
        val p = host.split('.')
        val n = if (p.size >= 3 && p[p.size - 2].length <= 3 && p.last().length == 2) 3 else 2
        return p.takeLast(n).joinToString(".")
    }

    /** Adresse zum Anbieter raten: „github.com“ bleibt, ein einzelnes Wort wird zu „wort.com“, sonst null. */
    fun guess(issuer: String): String? {
        clean(issuer)?.let { return it }
        val s = issuer.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        val n = Brands.norm(s)
        return if (n.length >= 3) "$n.com" else null
    }

    /**
     * Verweise auf Symbole im Kopf einer Seite, das beste zuerst (apple-touch-icon, dann nach Größe). SVG kann Android
     * nicht lesen. Nur Verweise auf dieselbe Website (keine fremden Server, die sonst auch von der Anfrage erführen).
     */
    fun links(html: String, page: URL): List<URL> {
        val site = base(page.host)
        val found = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).mapNotNull { m ->
            val tag = m.value
            fun attr(name: String) = Regex("(?<![\\w-])$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)
                ?.groupValues?.let { it[2].ifEmpty { it[3] }.ifEmpty { it[4] } }?.replace("&amp;", "&")
            val rel = attr("rel")?.lowercase(Locale.ROOT) ?: return@mapNotNull null
            if ("icon" !in rel) return@mapNotNull null
            val href = attr("href")?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("data:") } ?: return@mapNotNull null
            if (href.lowercase(Locale.ROOT).substringBefore('?').endsWith(".svg") || attr("type")?.contains("svg") == true) return@mapNotNull null
            val url = runCatching { URL(page, href) }.getOrNull()
                ?.takeIf { it.protocol == "https" && (it.host == site || it.host.endsWith(".$site")) } ?: return@mapNotNull null
            val size = attr("sizes")?.let { Regex("(\\d+)x\\d+").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
            Triple(url, "apple-touch-icon" in rel, size)
        }.toList()
        return found.sortedWith(compareByDescending<Triple<URL, Boolean, Int>> { it.second }.thenByDescending { it.third }).map { it.first }.distinct()
    }

    /**
     * Laden (blockiert, im Hintergrund aufrufen), insgesamt höchstens 15 s. Nimmt das erste Bild ab 48 px, sonst das
     * größte gefundene ab 16 px.
     */
    fun fetch(domain: String): Bitmap? {
        val site = clean(domain) ?: return null
        val deadline = System.nanoTime() + 15_000_000_000L
        val tried = HashSet<String>()
        var best: Bitmap? = null
        fun take(url: URL): Boolean {
            if (!tried.add(url.toString())) return false
            val bytes = get(url, 512 * 1024, deadline) ?: return false
            val bmp = decode(bytes) ?: return false
            if (best == null || bmp.width > best!!.width) { best?.recycle(); best = bmp } else bmp.recycle()
            return best!!.width >= 48
        }
        if (take(URL("https://$site/apple-touch-icon.png"))) return best
        val html = get(URL("https://$site/"), 384 * 1024, deadline)?.toString(Charsets.UTF_8)
        if (html != null) for (u in links(html, URL("https://$site/")).take(4)) if (take(u)) return best
        take(URL("https://$site/favicon.ico"))
        return best
    }

    /**
     * Erst nur die Maße lesen: Eine kleine Datei kann ein riesiges Bild beschreiben (Speicherbombe). Über 4096 px wird
     * abgelehnt, sonst auf höchstens rund 256 px verkleinert geladen.
     */
    fun decode(bytes: ByteArray): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        val w = o.outWidth
        val h = o.outHeight
        if (w < 16 || h < 16 || w > 4096 || h > 4096) return null
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= 256) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    /** Nur öffentliche Adressen: löst den Namen auf und lehnt eigenes Netz, Loopback und Link-Local ab. */
    private fun isPublic(host: String): Boolean = clean(host) != null && runCatching {
        InetAddress.getAllByName(host).none { it.isSiteLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress || it.isAnyLocalAddress || it.isMulticastAddress ||
            (it is Inet6Address && (it.address[0].toInt() and 0xFE) == 0xFC) || // fc00::/7, privates IPv6
            (it.address.size == 4 && (it.address[0].toInt() and 0xFF) == 100 && (it.address[1].toInt() and 0xC0) == 64) } // 100.64/10 (CGNAT, Tailscale)
    }.getOrDefault(false)

    /** Weiterleitungen selbst verfolgen (höchstens 3, nur https, jedes Ziel geprüft), mit Frist für alles zusammen. */
    private fun get(start: URL, limit: Int, deadline: Long): ByteArray? {
        var url = start
        repeat(4) {
            val left = (deadline - System.nanoTime()) / 1_000_000
            if (left < 500 || url.protocol != "https" || !isPublic(url.host)) return null
            val c = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = minOf(6_000L, left).toInt()
                readTimeout = minOf(8_000L, left).toInt()
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Gimbo-Auth")
            }
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    url = runCatching { URL(url, c.getHeaderField("Location") ?: return null) }.getOrNull() ?: return null
                    return@repeat
                }
                if (code != 200 || c.contentLengthLong > limit) return null
                return c.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > limit || System.nanoTime() > deadline) return null
                    }
                    out.toByteArray()
                }
            } catch (e: Exception) {
                return null
            } finally {
                c.disconnect()
            }
        }
        return null
    }
}

/** Quadratisch zugeschnitten, 128 px, als WebP in Base64: klein genug für Tresor und Sicherung. */
fun Bitmap.toIcon(): String {
    val side = minOf(width, height)
    val sq = Bitmap.createBitmap(this, (width - side) / 2, (height - side) / 2, side, side)
    val small = Bitmap.createScaledBitmap(sq, 128, 128, true)
    val out = ByteArrayOutputStream()
    @Suppress("DEPRECATION")
    small.compress(if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 85, out)
    return Crypt.b64(out.toByteArray())
}
