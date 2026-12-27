package dev.hiarni.gimbo.auth

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Ohne Android, damit in Unit-Tests prüfbar. Der Android-Schlüsselspeicher kommt in Vault.kt dazu.

object Crypt {
    private val rnd = SecureRandom()

    fun random(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    fun aes(raw: ByteArray): SecretKey = SecretKeySpec(raw, "AES")

    /** IV (12 Byte) + Geheimtext mit Prüfsumme. [aad] bindet den Zweck ein (eine PIN-Hülle taugt nicht als Sicherung). */
    fun seal(key: SecretKey, plain: ByteArray, aad: String): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key) // IV vom Anbieter: der Android-Schlüsselspeicher erlaubt keinen eigenen
        c.updateAAD(aad.toByteArray())
        return c.iv + c.doFinal(plain)
    }

    /** Wirft bei falschem Schlüssel oder veränderten Daten (AEADBadTagException). */
    fun open(key: SecretKey, blob: ByteArray, aad: String): ByteArray {
        require(blob.size > 12 + 16) { "short" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 0, 12))
        c.updateAAD(aad.toByteArray())
        return c.doFinal(blob, 12, blob.size - 12)
    }

    fun pbkdf2(secret: CharArray, salt: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(secret, salt, iter, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)
}

/** JSON mit Kopf (Format, KDF, Salz), Einträge AES-256-GCM-verschlüsselt; PBKDF2 mit 310 000 Runden (OWASP-Empfehlung). */
object Backup {
    const val ITER = 310_000
    private const val AAD = "gimbo-auth-backup-v1"

    class Key(val salt: ByteArray, val iter: Int, val raw: ByteArray) {
        fun toJson(): JSONObject = JSONObject().put("salt", Crypt.b64(salt)).put("iter", iter).put("key", Crypt.b64(raw))
        companion object {
            fun derive(password: CharArray, iter: Int = ITER) = Crypt.random(16).let { Key(it, iter, Crypt.pbkdf2(password, it, iter)) }
            fun fromJson(o: JSONObject) = Key(Crypt.unb64(o.getString("salt")), o.getInt("iter"), Crypt.unb64(o.getString("key")))
        }
    }

    fun write(entries: List<Entry>, key: Key, now: Long): ByteArray {
        val plain = JSONObject().put("entries", Entry.listToJson(entries)).put("created", now).toString().toByteArray()
        return JSONObject()
            .put("format", "gimbo-auth-backup").put("version", 1).put("kdf", "PBKDF2-HMAC-SHA256")
            .put("iter", key.iter).put("salt", Crypt.b64(key.salt)).put("count", entries.size).put("created", now)
            .put("data", Crypt.b64(Crypt.seal(Crypt.aes(key.raw), plain, AAD)))
            .toString(1).toByteArray()
    }

    fun isBackup(bytes: ByteArray) = runCatching { JSONObject(String(bytes)).optString("format") == "gimbo-auth-backup" }.getOrDefault(false)

    /** Wirft bei falschem Passwort (AEADBadTagException) oder kaputter Datei. */
    fun read(bytes: ByteArray, password: CharArray): List<Entry> {
        val o = JSONObject(String(bytes))
        require(o.optString("format") == "gimbo-auth-backup" && o.optInt("version") == 1) { "format" }
        val iter = o.getInt("iter")
        require(iter in 10_000..10_000_000) { "iter" } // Schutz gegen eine Datei, die das Handy minutenlang rechnen ließe
        val raw = Crypt.pbkdf2(password, Crypt.unb64(o.getString("salt")), iter)
        val plain = Crypt.open(Crypt.aes(raw), Crypt.unb64(o.getString("data")), AAD)
        return Entry.listFromJson(JSONObject(String(plain)).getJSONArray("entries"))
    }

    /** Listen mit otpauth-Adressen: Bitwarden, Ente, Proton und jede App mit „Klartext/URI“. Aegis und 2FAS: [Import]. */
    fun readUris(text: String): Found {
        // In JSON und CSV stehen Anführungszeichen und Trenner direkt hinter der Adresse
        // Manche JSON-Schreiber maskieren &, = und /; ohne Auflösen endete die Adresse dort, mit falschen Codes
        val plain = text.replace("\\u0026", "&").replace("\\u003d", "=", true).replace("\\/", "/")
        val all = Regex("otpauth(-migration)?://[^\\s\"<>\\\\]+").findAll(plain)
            .map { m -> runCatching { OtpUri.parse(m.value.trimEnd(',', ';')) }.getOrDefault(Found(emptyList(), 1)) }.toList()
        // Bitwarden und Proton schreiben Steam-Konten als steam://; die gehen hier nicht, sollen aber mitgezählt werden
        return Found(all.flatMap { it.entries }, all.sumOf { it.skipped } + Regex("steam://[A-Za-z2-7]+").findAll(plain).count())
    }

    /** Gleiches Geheimnis und gleicher Typ = schon vorhanden. */
    fun merge(have: List<Entry>, add: List<Entry>): Pair<List<Entry>, Int> {
        val seen = have.map { it.secret + it.hotp }.toMutableSet()
        val ids = have.map { it.id }.toMutableSet()
        val fresh = add.filter { seen.add(it.secret + it.hotp) }
            .map { if (ids.add(it.id)) it else it.copy(id = java.util.UUID.randomUUID().toString()) }
        return (have + fresh) to fresh.size
    }
}
