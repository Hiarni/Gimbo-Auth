package dev.hiarni.gimbo.auth

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// RFC 4226 HOTP, RFC 6238 TOTP, otpauth-Links und Google-Authenticator-Export. Ohne Android, damit in Unit-Tests prüfbar.

/**
 * [icon]: "" = automatisch (Logo, sonst Anfangsbuchstabe), "l:" = Buchstabe, "b:<slug>" = Logo, "g:<Name>" = eingebautes
 * Symbol, "t:<Text>" = Emoji oder bis zu 2 Zeichen, "i:<Bild base64>" = eigenes Bild. [color]: Farbtafel-Index, -1 = aus dem Namen.
 */
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    val issuer: String = "",
    val name: String = "",
    /** Base32, Großbuchstaben, ohne Leerzeichen und „=“. */
    val secret: String,
    val hotp: Boolean = false,
    val algo: String = "SHA1",
    val digits: Int = 6,
    val period: Int = 30,
    val counter: Long = 0,
    val group: String = "",
    val color: Int = -1,
    val icon: String = "",
    val pinned: Boolean = false,
    val uses: Int = 0,
    val lastUsed: Long = 0,
) {
    val key: ByteArray by lazy { Base32.decode(secret) }

    val title get() = issuer.ifBlank { name }.ifBlank { "?" }

    val sub get() = if (issuer.isBlank()) "" else name

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("issuer", issuer).put("name", name).put("secret", secret)
        .put("type", if (hotp) "hotp" else "totp").put("algo", algo).put("digits", digits).put("period", period)
        .put("counter", counter).put("group", group).put("color", color).put("icon", icon).put("pinned", pinned)
        .put("uses", uses).put("lastUsed", lastUsed)

    companion object {
        fun fromJson(o: JSONObject) = Entry(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            issuer = o.optString("issuer"), name = o.optString("name"),
            secret = Base32.clean(o.getString("secret")).also { Base32.decode(it) },
            hotp = o.optString("type") == "hotp", algo = o.optString("algo", "SHA1").let { if (it in ALGOS) it else "SHA1" },
            digits = o.optInt("digits", 6).coerceIn(6, 10), period = o.optInt("period", 30).coerceIn(1, 3600),
            counter = o.optLong("counter"), group = o.optString("group"), color = o.optInt("color", -1),
            icon = o.optString("icon"), pinned = o.optBoolean("pinned"), uses = o.optInt("uses"), lastUsed = o.optLong("lastUsed"),
        )

        fun listToJson(list: List<Entry>) = JSONArray().apply { list.forEach { put(it.toJson()) } }
        fun listFromJson(a: JSONArray) = (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }
}

val ALGOS = listOf("SHA1", "SHA256", "SHA512")

object Otp {
    fun step(nowMs: Long, period: Int) = Math.floorDiv(nowMs / 1000, period.toLong())

    /** 1 = ganz neu, 0 = läuft ab. */
    fun remaining(nowMs: Long, period: Int): Float {
        val p = period * 1000L
        return 1f - (Math.floorMod(nowMs, p)).toFloat() / p
    }

    fun code(e: Entry, nowMs: Long, offset: Int = 0) =
        hotp(e.key, if (e.hotp) e.counter else step(nowMs, e.period) + offset, e.digits, e.algo)

    fun hotp(secret: ByteArray, counter: Long, digits: Int, algo: String = "SHA1"): String {
        val mac = Mac.getInstance("Hmac$algo")
        // SecretKeySpec lehnt ein leeres Geheimnis ab
        mac.init(SecretKeySpec(secret.takeIf { it.isNotEmpty() } ?: byteArrayOf(0), "Hmac$algo"))
        val h = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
        val o = h[h.size - 1].toInt() and 0x0f
        val bin = ((h[o].toInt() and 0x7f) shl 24) or ((h[o + 1].toInt() and 0xff) shl 16) or
            ((h[o + 2].toInt() and 0xff) shl 8) or (h[o + 3].toInt() and 0xff)
        // Bei 10 Stellen reicht Int nicht für 10^digits
        var mod = 1L
        repeat(digits) { mod *= 10 }
        return (bin.toLong() % mod).toString().padStart(digits, '0')
    }

    /** 123 456, 1234 5678, 12 345 678 (7 Stellen: 123 4567). */
    fun group(code: String): String = when (code.length) {
        6, 7 -> code.substring(0, 3) + " " + code.substring(3)
        8 -> code.substring(0, 4) + " " + code.substring(4)
        9 -> code.chunked(3).joinToString(" ")
        else -> code.chunked(5).joinToString(" ")
    }
}

object Base32 {
    private const val ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun encode(b: ByteArray): String {
        val sb = StringBuilder()
        var buf = 0
        var bits = 0
        for (x in b) {
            buf = (buf shl 8) or (x.toInt() and 0xff); bits += 8
            while (bits >= 5) { sb.append(ABC[(buf shr (bits - 5)) and 31]); bits -= 5 }
        }
        if (bits > 0) sb.append(ABC[(buf shl (5 - bits)) and 31])
        return sb.toString()
    }

    /** Nimmt Leerzeichen, Bindestriche, Kleinbuchstaben und „=“ hin; alles andere ist ein Fehler. */
    fun clean(s: String) = s.uppercase().filter { it !in " -=\t\n" }

    fun decode(s: String): ByteArray {
        val clean = clean(s)
        require(clean.isNotEmpty()) { "empty" }
        val out = java.io.ByteArrayOutputStream()
        var buf = 0
        var bits = 0
        for (c in clean) {
            val v = ABC.indexOf(c)
            require(v >= 0) { "bad char" }
            buf = (buf shl 5) or v; bits += 5
            if (bits >= 8) { out.write((buf shr (bits - 8)) and 0xff); bits -= 8 }
            buf = buf and 0xff // nur die offenen Bits behalten, sonst läuft Int bei langen Geheimnissen über
        }
        return out.toByteArray()
    }

    fun valid(s: String) = runCatching { decode(s).size >= 5 }.getOrDefault(false)
}

/** Gelesene Konten, dazu wie viele nicht gingen, und bei Google-Exporten, der wievielte von wie vielen QR-Codes das war. */
class Found(val entries: List<Entry>, val skipped: Int = 0, val part: Int = 1, val parts: Int = 1)

object OtpUri {
    fun parse(text: String): Found {
        val s = text.trim()
        return when {
            s.startsWith("otpauth-migration://", true) -> migration(s)
            s.startsWith("otpauth://", true) -> Found(listOf(single(s)))
            else -> throw IllegalArgumentException("no otpauth")
        }
    }

    private fun dec(s: String) = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")

    private fun query(s: String): Map<String, String> =
        s.substringAfter('?', "").split('&').filter { '=' in it }
            .associate { it.substringBefore('=').lowercase() to dec(it.substringAfter('=')) }

    private fun single(s: String): Entry {
        val rest = s.substring("otpauth://".length)
        val type = rest.substringBefore('/').lowercase()
        require(type == "totp" || type == "hotp") { "type" }
        val label = dec(rest.substringAfter('/', "").substringBefore('?')).trim()
        val q = query(s)
        val secret = Base32.clean(q["secret"] ?: throw IllegalArgumentException("secret")).also { require(Base32.decode(it).isNotEmpty()) }
        val labelIssuer = if (':' in label) label.substringBefore(':').trim() else ""
        val name = if (':' in label) label.substringAfter(':').trim() else label
        val algo = (q["algorithm"] ?: "SHA1").uppercase().let { if (it in ALGOS) it else throw IllegalArgumentException("algorithm") }
        return Entry(
            // Ente schreibt „Air+Canada“ für „Air Canada“; ein echtes Plus (auch im Namen vor dem Doppelpunkt) bleibt
            issuer = q["issuer"]?.trim()?.ifBlank { null }?.let { if (it.replace('+', ' ') == labelIssuer) labelIssuer else it } ?: labelIssuer, name = name, secret = secret,
            hotp = type == "hotp", algo = algo,
            // Fehlt der Wert, gilt der Standard; ein unlesbarer ist ein Fehler, sonst käme still ein falscher Code heraus
            digits = (q["digits"]?.ifBlank { null }?.trim()?.toInt() ?: 6).also { require(it in 6..10) { "digits" } },
            period = (q["period"]?.ifBlank { null }?.trim()?.toInt() ?: 30).also { require(it in 1..3600) { "period" } },
            counter = (q["counter"]?.ifBlank { null }?.trim()?.toLong() ?: 0).also { require(it >= 0) { "counter" } },
        )
    }

    fun build(e: Entry): String {
        fun enc(x: String) = URLEncoder.encode(x, "UTF-8").replace("+", "%20")
        val label = if (e.issuer.isBlank()) enc(e.name) else enc(e.issuer) + ":" + enc(e.name)
        val sb = StringBuilder("otpauth://${if (e.hotp) "hotp" else "totp"}/$label?secret=${e.secret}")
        if (e.issuer.isNotBlank()) sb.append("&issuer=").append(enc(e.issuer))
        sb.append("&algorithm=${e.algo}&digits=${e.digits}")
        if (e.hotp) sb.append("&counter=${e.counter}") else sb.append("&period=${e.period}")
        return sb.toString()
    }

    private fun migration(s: String): Found {
        val data = query(s)["data"] ?: throw IllegalArgumentException("data")
        val bytes = Base64.getDecoder().decode(data.replace('-', '+').replace('_', '/').trim())
        val out = mutableListOf<Entry>()
        var skipped = 0; var parts = 1; var index = 0
        Proto(bytes).each { field, p ->
            when (field) {
                1 -> { val b = p.bytes(); runCatching { migrationEntry(b) }.onSuccess { out += it }.onFailure { skipped++ } }
                3 -> parts = p.varint().toInt()
                4 -> index = p.varint().toInt()
                else -> p.skip()
            }
        }
        require(out.isNotEmpty() || skipped > 0) { "empty" }
        return Found(out, skipped, index + 1, maxOf(parts, 1))
    }

    private fun migrationEntry(b: ByteArray): Entry {
        var secret = ByteArray(0); var name = ""; var issuer = ""; var algo = 1; var digits = 1; var type = 2; var counter = 0L
        Proto(b).each { f, p ->
            when (f) {
                1 -> secret = p.bytes()
                2 -> name = String(p.bytes())
                3 -> issuer = String(p.bytes())
                4 -> algo = p.varint().toInt()
                5 -> digits = p.varint().toInt()
                6 -> type = p.varint().toInt()
                7 -> counter = p.varint()
                else -> p.skip()
            }
        }
        require(secret.isNotEmpty()) { "secret" }
        // Google trägt oft „Anbieter:Konto“ zusätzlich in den Namen ein
        if (issuer.isNotBlank() && name.startsWith("$issuer:")) name = name.substringAfter(':').trim()
        return Entry(
            issuer = issuer, name = name, secret = Base32.encode(secret), hotp = type == 1,
            algo = when (algo) { 2 -> "SHA256"; 3 -> "SHA512"; 4 -> throw IllegalArgumentException("MD5"); else -> "SHA1" },
            digits = if (digits == 2) 8 else 6, counter = counter,
        )
    }

    /** Nur was MigrationPayload braucht: Varint, Länge-präfixiert, Überspringen. */
    private class Proto(val b: ByteArray) {
        var i = 0
        private var wire = 0
        fun varint(): Long {
            var r = 0L; var shift = 0
            while (true) {
                require(i < b.size && shift < 64) { "proto" }
                val x = b[i++].toInt()
                r = r or ((x and 0x7f).toLong() shl shift)
                if (x and 0x80 == 0) return r
                shift += 7
            }
        }
        fun bytes(): ByteArray {
            val n = varint().toInt()
            require(n >= 0 && i + n <= b.size) { "proto" }
            return b.copyOfRange(i, i + n).also { i += n }
        }
        fun skip() {
            when (wire) {
                0 -> varint()
                1 -> i += 8
                2 -> bytes()
                5 -> i += 4
                else -> throw IllegalArgumentException("proto")
            }
            require(i <= b.size) { "proto" }
        }
        fun each(fn: (Int, Proto) -> Unit) {
            while (i < b.size) {
                val key = varint().toInt()
                wire = key and 7
                fn(key ushr 3, this)
            }
        }
    }
}
