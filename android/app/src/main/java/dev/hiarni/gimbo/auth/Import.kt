package dev.hiarni.gimbo.auth

import org.json.JSONArray
import org.json.JSONObject
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Eine Datei zum Einlesen. [app] = fremde App, die sie geschrieben hat, leer bei Gimbo Auth und einfachen Listen.
 * [read] wirft bei falschem Passwort oder kaputter Datei; ohne [locked] zählt das Passwort nicht.
 */
class Source(val app: String, val locked: Boolean, val read: (CharArray) -> Found)

/** Erkennt, von welcher App eine Datei stammt. Ohne Android, damit in Unit-Tests prüfbar. */
object Import {
    fun source(bytes: ByteArray): Source {
        if (Backup.isBackup(bytes)) return Source("", true) { Found(Backup.read(bytes, it)) }
        val text = String(bytes).removePrefix("\uFEFF")
        val o = runCatching { JSONObject(text) }.getOrNull()
        return when {
            o != null && o.has("db") && o.has("header") -> aegis(o)
            o != null && (o.has("services") || o.has("servicesEncrypted")) && o.has("schemaVersion") -> twoFas(o)
            else -> Source("", false) {
                val found = Backup.readUris(text)
                // Abgeschnittenes JSON ohne Fund ist beschädigt, nicht leer
                require(o != null || !text.trimStart().startsWith("{") || found.entries.size + found.skipped > 0) { "json" }
                found
            }
        }
    }

    // Aegis: https://github.com/beemdevelopment/Aegis/blob/master/docs/vault.md

    private fun aegis(o: JSONObject): Source {
        val db = o.optJSONObject("db")
        if (db != null) return Source("Aegis", false) { aegisEntries(db) }
        return Source("Aegis", true) { pw ->
            val header = o.getJSONObject("header")
            // Höchstens 8 Passwörter probieren: jedes kostet Rechenzeit, und die Zahl steht in der Datei
            val master = objects(header.getJSONArray("slots")).filter { it.optInt("type") == 1 }.take(8).firstNotNullOf { slot ->
                val key = scrypt(pw, hex(slot.getString("salt")), slot.getInt("n"), slot.getInt("r"), slot.getInt("p"), 32)
                runCatching { gcm(key, slot.getJSONObject("key_params"), hex(slot.getString("key"))) }.getOrNull()
            }
            aegisEntries(JSONObject(String(gcm(master, header.getJSONObject("params"), Crypt.unb64(o.getString("db"))))))
        }
    }

    private fun gcm(key: ByteArray, params: JSONObject, data: ByteArray) = gcm(key, hex(params.getString("nonce")), data + hex(params.getString("tag")))

    private fun aegisEntries(db: JSONObject): Found {
        val groups = db.optJSONArray("groups")?.let(::objects).orEmpty().associate { str(it, "uuid") to str(it, "name") }
        return collect(db.getJSONArray("entries")) { e ->
            val info = e.getJSONObject("info")
            entry(
                type = str(e, "type"), issuer = str(e, "issuer"), name = str(e, "name"), info = info, secret = info.getString("secret"), algo = str(info, "algo"),
                group = str(e, "group").ifEmpty { groups[e.optJSONArray("groups")?.optString(0)].orEmpty() },
            ).copy(pinned = e.optBoolean("favorite"))
        }
    }

    // 2FAS: „servicesEncrypted“ = Geheimtext:Salz:IV, je Base64

    private fun twoFas(o: JSONObject): Source {
        val groups = o.optJSONArray("groups")?.let(::objects).orEmpty().associate { str(it, "id") to str(it, "name") }
        fun entries(a: JSONArray) = collect(a) { e ->
            val otp = e.getJSONObject("otp")
            entry(
                type = str(otp, "tokenType").ifEmpty { "totp" }, issuer = str(e, "name").ifBlank { str(otp, "issuer") }, name = str(otp, "account"),
                info = otp, secret = e.getString("secret"), algo = str(otp, "algorithm"), group = groups[str(e, "groupId")].orEmpty(),
            )
        }
        val sealed = str(o, "servicesEncrypted")
        if (sealed.isEmpty()) return Source("2FAS", false) { entries(o.getJSONArray("services")) }
        return Source("2FAS", true) { pw ->
            val (data, salt, iv) = sealed.split(':').map(Crypt::unb64)
            entries(JSONArray(String(gcm(Crypt.pbkdf2(pw, salt, 10_000), iv, data))))
        }
    }

    // Gemeinsames

    private fun objects(a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }

    /** Ein unlesbares Konto (Steam, unbekanntes Verfahren) wird gezählt und hält die anderen nicht auf. */
    private fun collect(a: JSONArray, read: (JSONObject) -> Entry): Found {
        val list = (0 until a.length()).mapNotNull { i -> runCatching { read(a.getJSONObject(i)) }.getOrNull() }
        return Found(list, a.length() - list.size)
    }

    private fun entry(type: String, issuer: String, name: String, info: JSONObject, secret: String, algo: String, group: String): Entry {
        val kind = type.lowercase()
        require(kind == "totp" || kind == "hotp") { "type" }
        return Entry(
            issuer = issuer.trim(), name = name.trim(), secret = Base32.clean(secret).also { require(Base32.decode(it).isNotEmpty()) }, hotp = kind == "hotp",
            algo = algo.ifEmpty { "SHA1" }.uppercase().also { require(it in ALGOS) { "algorithm" } },
            digits = num(info, "digits", 6).also { require(it in 6..10) { "digits" } }.toInt(),
            period = num(info, "period", 30).also { require(kind == "hotp" || it in 1..3600) { "period" } }.coerceIn(1, 3600).toInt(),
            counter = num(info, "counter", 0).also { require(it >= 0) { "counter" } }, group = group.trim(),
        )
    }

    /** Auf dem Handy macht optString aus einem JSON-null den Text „null“. */
    private fun str(o: JSONObject, k: String) = if (o.isNull(k)) "" else o.optString(k)

    /** Fehlt der Wert, gilt [default]; ein unlesbarer ist ein Fehler, sonst käme still ein falscher Code heraus. */
    private fun num(o: JSONObject, k: String, default: Long) = if (o.isNull(k)) default else o.getLong(k)

    private fun hex(s: String): ByteArray { require(s.length % 2 == 0); return ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }

    private fun gcm(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); doFinal(data) }

    // scrypt (RFC 7914), Android bringt es nicht mit

    fun scrypt(password: CharArray, salt: ByteArray, n: Int, r: Int, p: Int, size: Int): ByteArray {
        // Schutz gegen eine Datei, die den Speicher füllt oder minutenlang rechnen lässt; Aegis nimmt n = 32768, r = 8, p = 1
        require(n > 1 && n and (n - 1) == 0 && r in 1..32 && p in 1..16 && 128L * r * n <= 64 shl 20) { "scrypt" }
        val utf8 = Charsets.UTF_8.encode(java.nio.CharBuffer.wrap(password)).let { b -> ByteArray(b.remaining()).also { b.get(it) } }
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(utf8, "HmacSHA256")) }
        utf8.fill(0)
        val b = pbkdf2Once(mac, salt, p * 128 * r)
        val words = 32 * r
        val v = IntArray(words * n)
        val buf = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        for (i in 0 until p) {
            var x = IntArray(words) { buf.get(i * words + it) }
            var y = IntArray(words)
            fun mix() { blockMix(x, y, r); val t = x; x = y; y = t }
            for (k in 0 until n) { x.copyInto(v, k * words); mix() }
            repeat(n) {
                val at = (x[words - 16] and (n - 1)) * words
                for (w in 0 until words) x[w] = x[w] xor v[at + w]
                mix()
            }
            for (w in 0 until words) buf.put(i * words + w, x[w])
        }
        return pbkdf2Once(mac, b, size)
    }

    private fun pbkdf2Once(mac: Mac, salt: ByteArray, size: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var i = 1
        while (out.size() < size) { mac.update(salt); out.write(mac.doFinal(byteArrayOf((i shr 24).toByte(), (i shr 16).toByte(), (i shr 8).toByte(), i.toByte()))); i++ }
        return out.toByteArray().copyOf(size)
    }

    private fun blockMix(b: IntArray, out: IntArray, r: Int) {
        val x = b.copyOfRange(b.size - 16, b.size)
        val s = IntArray(16)
        for (i in 0 until 2 * r) {
            for (k in 0 until 16) x[k] = x[k] xor b[i * 16 + k]
            salsa8(x, s)
            x.copyInto(out, (if (i % 2 == 0) i / 2 else r + i / 2) * 16)
        }
    }

    private fun salsa8(b: IntArray, x: IntArray) {
        b.copyInto(x)
        fun q(a: Int, c: Int, d: Int, e: Int) {
            x[c] = x[c] xor (x[a] + x[e]).rotateLeft(7)
            x[d] = x[d] xor (x[c] + x[a]).rotateLeft(9)
            x[e] = x[e] xor (x[d] + x[c]).rotateLeft(13)
            x[a] = x[a] xor (x[e] + x[d]).rotateLeft(18)
        }
        repeat(4) {
            q(0, 4, 8, 12); q(5, 9, 13, 1); q(10, 14, 2, 6); q(15, 3, 7, 11)
            q(0, 1, 2, 3); q(5, 6, 7, 4); q(10, 11, 8, 9); q(15, 12, 13, 14)
        }
        for (i in 0 until 16) b[i] += x[i]
    }
}
