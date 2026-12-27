package dev.hiarni.gimbo.auth

import java.util.Base64
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Beim Import darf nichts still fehlen oder still falsch werden. */
class ImportTest {
    private fun entry(name: String, algo: Int): ByteArray {
        val secret = "Hello12345".toByteArray(); val n = name.toByteArray()
        val b = byteArrayOf(10, secret.size.toByte()) + secret + byteArrayOf(18, n.size.toByte()) + n + byteArrayOf(32, algo.toByte(), 40, 1, 48, 2)
        return byteArrayOf(10, b.size.toByte()) + b
    }

    private fun uri(b: ByteArray) = "otpauth-migration://offline?data=" + Base64.getUrlEncoder().encodeToString(b)

    @Test fun mehrereCodesUndNichtUnterstuetztes() {
        // Drei QR-Codes, das ist der erste; ein Konto mit MD5 kann die App nicht
        val f = OtpUri.parse(uri(entry("a", 1) + entry("md5", 4) + entry("b", 1) + byteArrayOf(16, 1, 24, 3, 32, 0)))
        assertEquals(listOf("a", "b"), f.entries.map { it.name })
        assertEquals(1, f.skipped)
        assertEquals(1, f.part)
        assertEquals(3, f.parts)
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            assertEquals("2 Konten hinzugefügt, 1 nicht unterstützt. Das war QR-Code 1 von 3, bitte alle scannen.", addedText(f, 2))
            assertEquals("2 Konten hinzugefügt", addedText(Found(f.entries), 2))
        } finally { Locale.setDefault(old) }
    }

    @Test fun unlesbareWerteWerdenAbgelehnt() {
        val base = "otpauth://totp/A?secret=JBSWY3DPEHPK3PXP"
        for (x in listOf("&digits=abc", "&period=60x", "&digits=5")) assertThrows(IllegalArgumentException::class.java) { OtpUri.parse(base + x) }
        assertThrows(IllegalArgumentException::class.java) { OtpUri.parse("otpauth://hotp/A?secret=JBSWY3DPEHPK3PXP&counter=-5") }
        assertEquals(30, OtpUri.parse("$base&period=").entries.single().period) // leer wie nicht angegeben
    }
}
