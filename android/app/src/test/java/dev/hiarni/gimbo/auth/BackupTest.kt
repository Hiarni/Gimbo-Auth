package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject

class BackupTest {
    private val a = Entry(issuer = "GitHub", name = "me", secret = "JBSWY3DPEHPK3PXP")
    private val b = Entry(issuer = "Bank", name = "you", secret = "GEZDGNBVGY3TQOJQ", hotp = true, counter = 3, icon = "g:bank")

    @Test
    fun roundTripAndWrongPassword() {
        val key = Backup.Key.derive("richtig-gut".toCharArray(), iter = 20_000)
        val bytes = Backup.write(listOf(a, b), key, 1)
        assertTrue(Backup.isBackup(bytes))
        assertEquals(listOf(a, b), Backup.read(bytes, "richtig-gut".toCharArray()))
        assertThrows(Exception::class.java) { Backup.read(bytes, "falsch".toCharArray()) }
        // Der Klartext steht nirgends in der Datei
        assertFalse(String(bytes).contains("JBSWY3DP"))
        assertFalse(String(bytes).contains("GitHub"))
    }

    @Test
    fun tamperedFileIsRejected() {
        val key = Backup.Key.derive("richtig-gut".toCharArray(), iter = 20_000)
        val o = JSONObject(String(Backup.write(listOf(a), key, 1)))
        val data = Crypt.unb64(o.getString("data"))
        data[data.size / 2] = (data[data.size / 2].toInt() xor 1).toByte()
        o.put("data", Crypt.b64(data))
        assertThrows(Exception::class.java) { Backup.read(o.toString().toByteArray(), "richtig-gut".toCharArray()) }
        // Eine Datei, die das Handy ewig rechnen ließe, wird gar nicht erst versucht
        o.put("iter", 2_000_000_000)
        assertThrows(IllegalArgumentException::class.java) { Backup.read(o.toString().toByteArray(), "x".toCharArray()) }
    }

    @Test
    fun keyStoredInVaultOpensBackup() {
        val key = Backup.Key.derive("passwort123".toCharArray(), iter = 20_000)
        val again = Backup.Key.fromJson(key.toJson())
        assertEquals(listOf(a), Backup.read(Backup.write(listOf(a), again, 1), "passwort123".toCharArray()))
    }

    @Test
    fun mergeSkipsDuplicates() {
        val (list, n) = Backup.merge(listOf(a), listOf(a.copy(id = "x", issuer = "Anders"), b, b))
        assertEquals(1, n)
        assertEquals(listOf(a.id, b.id), list.map { it.id })
        // gleiche ID, aber anderes Konto: bekommt eine neue ID
        val (list2, n2) = Backup.merge(listOf(a), listOf(b.copy(id = a.id)))
        assertEquals(1, n2)
        assertEquals(2, list2.map { it.id }.toSet().size)
    }

    @Test
    fun readUriList() {
        val text = """
            otpauth://totp/A:x?secret=JBSWY3DPEHPK3PXP&issuer=A
            nonsense
            otpauth://totp/B?secret=kaputt!
            otpauth://hotp/C:y?secret=GEZDGNBVGY3TQOJQ&counter=2
        """.trimIndent()
        assertEquals(listOf("A", "C"), Backup.readUris(text).entries.map { it.issuer })
        assertEquals(1, Backup.readUris(text).skipped) // die kaputte Zeile wird gezählt, nicht verschwiegen
    }

    @Test
    fun readUrisFromJsonAndCsv() {
        val json = "{ \"totp\": \"otpauth://totp/A:b?secret=JBSWY3DPEHPK3PXP&digits=8&period=60\", \"x\": 1 }"
        val e = Backup.readUris(json).entries.single()
        assertEquals(60, e.period)
        assertEquals(8, e.digits)
        val masked = "{\"u\":\"otpauth:\\/\\/totp\\/A:b?secret\\u003dJBSWY3DPEHPK3PXP\\u0026digits=8\\u0026period=60\\u0026algorithm=SHA256\"}"
        val m = Backup.readUris(masked).entries.single()
        assertEquals(listOf("A", "b", "8", "60", "SHA256"), listOf(m.issuer, m.name, "${m.digits}", "${m.period}", m.algo))
        val csv = "x,otpauth://totp/C?period=30&secret=GEZDGNBVGY3TQOJQ,\n"
        assertEquals("GEZDGNBVGY3TQOJQ", Backup.readUris(csv).entries.single().secret)
    }

    @Test
    fun sealBindsPurpose() {
        val k = Crypt.aes(Crypt.random(32))
        val blob = Crypt.seal(k, "geheim".toByteArray(), "a")
        assertEquals("geheim", String(Crypt.open(k, blob, "a")))
        assertThrows(Exception::class.java) { Crypt.open(k, blob, "b") }
    }
}
