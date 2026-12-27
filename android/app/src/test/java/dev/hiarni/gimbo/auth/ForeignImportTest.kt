package dev.hiarni.gimbo.auth

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Dateien anderer Apps, hier selbst erzeugt; das Format stammt aus deren Beschreibung bzw. Quellcode. */
class ForeignImportTest {
    private val none = CharArray(0)
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun seal(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); doFinal(data) }

    private fun lines(f: Found) = f.entries.map { "${it.issuer}|${it.name}|${it.secret}|${it.hotp}|${it.algo}|${it.digits}|${it.period}|${it.counter}|${it.group}|${it.pinned}" }

    @Test fun scryptWieInDerNorm() { // RFC 7914, Abschnitt 12
        assertEquals("fdbabe1c9d3472007856e7190d01e9fe7c6ad7cbc8237830e77376634b3731622eaf30d92e22a3886ff109279d9830dac727afb94a83ee6d8360cbdfa2cc0640",
            hex(Import.scrypt("password".toCharArray(), "NaCl".toByteArray(), 1024, 8, 16, 64)))
        assertEquals("7023bdcb3afd7348461c06cd81fd38ebfda8fbba904f8e3ea9b543f6545da1f2d5432955613f0fcf62d49705242a9af9e61e85dc0d651e40dfcf017b45575887",
            hex(Import.scrypt("pleaseletmein".toCharArray(), "SodiumChloride".toByteArray(), 16384, 8, 1, 64)))
        assertThrows(IllegalArgumentException::class.java) { Import.scrypt("x".toCharArray(), ByteArray(32), 1 shl 24, 8, 1, 32) }
    }

    private val aegisDb = JSONObject("""{"version":3,"groups":[{"uuid":"g1","name":"Arbeit"}],"entries":[
        {"type":"totp","name":"ich","issuer":"Deno","favorite":true,"icon":null,"groups":["g1"],"info":{"secret":"JBSWY3DPEHPK3PXP","algo":"SHA256","digits":8,"period":60}},
        {"type":"hotp","name":"du","issuer":null,"group":"Alt","info":{"secret":"GEZDGNBVGY3TQOJQ","algo":"SHA1","digits":6,"counter":7}},
        {"type":"steam","name":"s","issuer":"Steam","info":{"secret":"JBSWY3DPEHPK3PXP","algo":"SHA1","digits":5,"period":30}}]}""")
    private val aegisWant = listOf("Deno|ich|JBSWY3DPEHPK3PXP|false|SHA256|8|60|0|Arbeit|true", "|du|GEZDGNBVGY3TQOJQ|true|SHA1|6|30|7|Alt|false")

    @Test fun kaputteDateienStuerzenNichtAb() {
        val s = Import.source("""{"schemaVersion":4,"services":[],"groups":[1,null,"x"]}""".toByteArray())
        assertEquals("2FAS", s.app)
        assertEquals(0, s.read(none).entries.size)
        // Beschädigt ist nicht leer: das Lesen muss scheitern, damit die App es sagt
        for (bad in listOf("""{"header":{},"db":{"version":3}}""", """{"schemaVersion":4,"services":null}"""))
            assertThrows(Exception::class.java) { Import.source(bad.toByteArray()).read(none) }
        // Mitten im Export abgeschnitten, von Aegis wie von einer App mit otpauth-Adressen
        for (cut in listOf("""{"version":1,"header":{},"db":{"entries":[{"type":"to""", """ {"items":[{"login":"""))
            assertThrows(Exception::class.java) { Import.source(cut.toByteArray()).read(none) }
        // Tausende Passwort-Einträge: nach acht ist Schluss, statt stundenlang zu rechnen
        val slot = """{"type":1,"key":"00","key_params":{"nonce":"00","tag":"00"},"salt":"00","n":16384,"r":8,"p":1}"""
        val many = Import.source("""{"header":{"slots":[${List(5000) { slot }.joinToString(",")}],"params":{}},"db":"AA=="}""".toByteArray())
        val start = System.nanoTime()
        assertThrows(Exception::class.java) { many.read("x".toCharArray()) }
        assertTrue((System.nanoTime() - start) / 1_000_000_000 < 60)
    }

    @Test fun aegisOhnePasswort() {
        val s = Import.source(JSONObject().put("version", 1).put("header", JSONObject("""{"slots":null,"params":null}""")).put("db", aegisDb).toString().toByteArray())
        assertFalse(s.locked)
        val f = s.read(none)
        assertEquals(aegisWant, lines(f))
        assertEquals(1, f.skipped)
    }

    @Test fun unmoeglicheWerteWerdenUebergangen() { // sonst kämen still falsche Codes heraus
        fun e(info: String, type: String = "totp") = """{"type":"$type","name":"x","issuer":"X","info":{"secret":"JBSWY3DPEHPK3PXP",$info}}"""
        val bad = listOf(e(""""period":0"""), e(""""digits":99"""), e(""""counter":-1""", "hotp"), e(""""algo":"MD5""""))
        val f = Import.source("""{"header":{},"db":{"entries":[${(bad + e(""""digits":6""")).joinToString(",")}]}}""".toByteArray()).read(none)
        assertEquals(1, f.entries.size)
        assertEquals(4, f.skipped)
    }

    @Test fun aegisMitPasswort() {
        val master = Crypt.random(32); val salt = Crypt.random(32); val iv = Crypt.random(12)
        fun parts(b: ByteArray) = b.copyOf(b.size - 16) to hex(b.copyOfRange(b.size - 16, b.size))
        fun params(tag: String) = JSONObject().put("nonce", hex(iv)).put("tag", tag)
        val (key, keyTag) = parts(seal(Import.scrypt("geheimß".toCharArray(), salt, 1024, 8, 1, 32), iv, master))
        val (db, dbTag) = parts(seal(master, iv, aegisDb.toString().toByteArray()))
        val slot = JSONObject().put("type", 1).put("key", hex(key)).put("key_params", params(keyTag)).put("salt", hex(salt)).put("n", 1024).put("r", 8).put("p", 1)
        val finger = JSONObject().put("type", 2).put("key", hex(key)).put("key_params", params(keyTag))
        val s = Import.source(JSONObject().put("version", 1).put("header", JSONObject().put("slots", JSONArray().put(finger).put(slot)).put("params", params(dbTag))).put("db", Crypt.b64(db)).toString().toByteArray())
        assertTrue(s.locked)
        assertEquals("Aegis", s.app)
        assertEquals(aegisWant, lines(s.read("geheimß".toCharArray())))
        assertThrows(Exception::class.java) { s.read("falsch".toCharArray()) }
        // Zwei Passwörter: auch das zweite öffnet die Datei
        val salt2 = Crypt.random(32)
        val (key2, tag2) = parts(seal(Import.scrypt("zweites".toCharArray(), salt2, 1024, 8, 1, 32), iv, master))
        val slot2 = JSONObject().put("type", 1).put("key", hex(key2)).put("key_params", params(tag2)).put("salt", hex(salt2)).put("n", 1024).put("r", 8).put("p", 1)
        val two = Import.source(JSONObject().put("header", JSONObject().put("slots", JSONArray().put(slot).put(slot2)).put("params", params(dbTag))).put("db", Crypt.b64(db)).toString().toByteArray())
        assertEquals(aegisWant, lines(two.read("zweites".toCharArray())))
    }

    private val twoFas = """[{"name":"Deno","secret":"JBSWY3DPEHPK3PXP","groupId":"g1","otp":{"account":"ich","issuer":"X","digits":8,"period":60,"algorithm":"SHA512","tokenType":"TOTP"}},
        {"name":"Alt","secret":"gezd gnbv gy3t qojq","groupId":null,"otp":{"account":null,"digits":null}},
        {"name":"Steam","secret":"JBSWY3DPEHPK3PXP","otp":{"tokenType":"STEAM"}},
        {"name":"Kaputt","secret":"JBSWY3DPEHPK3PXP","otp":{"digits":"viele"}}]"""
    private val twoFasWant = listOf("Deno|ich|JBSWY3DPEHPK3PXP|false|SHA512|8|60|0|Privat|false", "Alt||GEZDGNBVGY3TQOJQ|false|SHA1|6|30|0||false")
    private fun twoFasFile(services: String, sealed: String?) =
        JSONObject().put("schemaVersion", 4).put("groups", JSONArray("""[{"id":"g1","name":"Privat"}]""")).put("services", JSONArray(services)).putOpt("servicesEncrypted", sealed).toString().toByteArray()

    @Test fun zweiFasOhnePasswort() {
        val s = Import.source(twoFasFile(twoFas, null))
        assertFalse(s.locked)
        val f = s.read(none)
        assertEquals(twoFasWant, lines(f))
        assertEquals(2, f.skipped)
    }

    @Test fun zweiFasMitPasswort() {
        val salt = Crypt.random(256); val iv = Crypt.random(12)
        val data = seal(Crypt.pbkdf2("geheim".toCharArray(), salt, 10_000), iv, twoFas.toByteArray())
        val s = Import.source(twoFasFile("[]", listOf(data, salt, iv).joinToString(":") { Crypt.b64(it) }))
        assertTrue(s.locked)
        assertEquals("2FAS", s.app)
        assertEquals(twoFasWant, lines(s.read("geheim".toCharArray())))
        assertThrows(Exception::class.java) { s.read("falsch".toCharArray()) }
    }

    @Test fun eigeneSicherungUndListen() {
        val e = Entry(issuer = "A", name = "b", secret = "JBSWY3DPEHPK3PXP")
        val own = Import.source(Backup.write(listOf(e), Backup.Key.derive("pw".toCharArray(), 10_000), 0))
        assertTrue(own.locked && own.app.isEmpty())
        assertArrayEquals(arrayOf(e), own.read("pw".toCharArray()).entries.toTypedArray())
        // Ente: „+“ im Anbieter steht für ein Leerzeichen, ein echtes Plus bleibt
        val list = Import.source("otpauth://totp/Air%20Canada:x?secret=JBSWY3DPEHPK3PXP&issuer=Air+Canada\notpauth://totp/Canal%2B:a+b?secret=GEZDGNBVGY3TQOJQ&issuer=Canal+".toByteArray())
        assertFalse(list.locked)
        assertEquals(listOf("Air Canada" to "x", "Canal+" to "a+b"), list.read(none).entries.map { it.issuer to it.name })
        assertEquals(1, Import.source("{\"totp\": \"steam://JBSWY3DPEHPK3PXP\"}".toByteArray()).read(none).skipped)
        assertEquals(0, Import.source("kein Export".toByteArray()).read(none).entries.size)
    }
}
