package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpTest {
    private fun b32(ascii: String) = Base32.encode(ascii.toByteArray())

    /** RFC 6238, Anhang B (8 Stellen, SHA-1/256/512). */
    @Test
    fun totpRfc6238() {
        val keys = mapOf(
            "SHA1" to b32("12345678901234567890"),
            "SHA256" to b32("12345678901234567890123456789012"),
            "SHA512" to b32("1234567890123456789012345678901234567890123456789012345678901234"),
        )
        val table = listOf(
            59L to listOf("94287082", "46119246", "90693936"),
            1111111109L to listOf("07081804", "68084774", "25091201"),
            1111111111L to listOf("14050471", "67062674", "99943326"),
            1234567890L to listOf("89005924", "91819424", "93441116"),
            2000000000L to listOf("69279037", "90698825", "38618901"),
            20000000000L to listOf("65353130", "77737706", "47863826"),
        )
        for ((time, codes) in table) for ((i, algo) in ALGOS.withIndex()) {
            val e = Entry(secret = keys.getValue(algo), algo = algo, digits = 8)
            assertEquals("$algo @ $time", codes[i], Otp.code(e, time * 1000))
        }
    }

    /** RFC 4226, Anhang D. */
    @Test
    fun hotpRfc4226() {
        val want = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        want.forEachIndexed { c, code -> assertEquals(code, Otp.code(Entry(secret = b32("12345678901234567890"), hotp = true, counter = c.toLong()), 0)) }
    }

    @Test
    fun tenDigitsAndGrouping() {
        val code = Otp.hotp("12345678901234567890".toByteArray(), 0, 10)
        assertEquals(10, code.length)
        assertEquals("123 456", Otp.group("123456"))
        assertEquals("1234 5678", Otp.group("12345678"))
        assertEquals("123 4567", Otp.group("1234567"))
    }

    @Test
    fun remainingAndStep() {
        assertEquals(1f, Otp.remaining(30_000, 30), 0.0001f)
        assertEquals(0.5f, Otp.remaining(45_000, 30), 0.0001f)
        assertEquals(1L, Otp.step(59_999, 30))
        assertEquals(2L, Otp.step(60_000, 30))
    }

    @Test
    fun base32() {
        for (s in listOf("", "f", "fo", "foo", "foob", "fooba", "foobar", "x".repeat(200))) {
            val b = s.toByteArray()
            if (b.isEmpty()) continue
            assertTrue(b.contentEquals(Base32.decode(Base32.encode(b))))
        }
        assertEquals("foobar", String(Base32.decode("mzxw 6ytb-oi======")))
        assertThrows(IllegalArgumentException::class.java) { Base32.decode("ABC1") }
        assertThrows(IllegalArgumentException::class.java) { Base32.decode("  ") }
        assertTrue(Base32.valid("JBSWY3DPEHPK3PXP"))
        assertFalse(Base32.valid("JBS"))
    }

    @Test
    fun otpauthUri() {
        val e = OtpUri.parse("otpauth://totp/ACME%20Co:john.doe@email.com?secret=HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ&issuer=ACME%20Co&algorithm=SHA256&digits=8&period=60").entries.single()
        assertEquals("ACME Co", e.issuer)
        assertEquals("john.doe@email.com", e.name)
        assertEquals("SHA256", e.algo)
        assertEquals(8, e.digits)
        assertEquals(60, e.period)
        assertFalse(e.hotp)
        // ohne issuer-Parameter: aus dem Label; Kleinbuchstaben im Schlüssel
        val f = OtpUri.parse("otpauth://hotp/Bank:me?secret=jbswy3dpehpk3pxp&counter=7").entries.single()
        assertEquals("Bank", f.issuer)
        assertEquals("me", f.name)
        assertEquals("JBSWY3DPEHPK3PXP", f.secret)
        assertTrue(f.hotp)
        assertEquals(7L, f.counter)
        val g = OtpUri.parse(OtpUri.build(e)).entries.single()
        assertEquals(e.copy(id = g.id), g)
        // Kaputtes wird abgelehnt
        for (bad in listOf("otpauth://totp/x", "otpauth://foo/x?secret=JBSWY3DP", "https://example.com", "otpauth://totp/x?secret=JBSWY3DP&digits=4", "otpauth://totp/x?secret=JBSWY3DP&algorithm=MD5"))
            assertThrows(bad, IllegalArgumentException::class.java) { OtpUri.parse(bad) }
    }

    /** Export aus Google Authenticator (Beispiel aus der Protobuf-Beschreibung des Formats). */
    @Test
    fun googleMigration() {
        val list = OtpUri.parse("otpauth-migration://offline?data=CjEKCkhlbGxvId6tvu8SGEV4YW1wbGU6YWxpY2VAZ29vZ2xlLmNvbRoHRXhhbXBsZSABKAEwAhABGAEgAA%3D%3D")
        val e = list.entries.single()
        assertEquals("Example", e.issuer)
        assertEquals("alice@google.com", e.name)
        assertEquals("JBSWY3DPEHPK3PXP", e.secret)
        assertEquals("SHA1", e.algo)
        assertEquals(6, e.digits)
        assertFalse(e.hotp)
        assertThrows(IllegalArgumentException::class.java) { OtpUri.parse("otpauth-migration://offline?data=CgM%3D") }
    }

    @Test
    fun entryJson() {
        val e = Entry(issuer = "A", name = "b", secret = "JBSWY3DPEHPK3PXP", group = "Arbeit", color = 3, icon = "t:🔑", pinned = true, uses = 4)
        assertEquals(e, Entry.fromJson(e.toJson()))
        assertEquals(listOf(e), Entry.listFromJson(Entry.listToJson(listOf(e))))
    }
}
