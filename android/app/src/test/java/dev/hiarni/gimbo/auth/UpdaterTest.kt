package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.Locale

class UpdaterTest {
    @Test fun versionen() {
        assertTrue(Updater.newer("0.4.0", "0.5.0"))
        assertTrue(Updater.newer("0.9.0", "0.10.0"))
        assertTrue(Updater.newer("0.4", "0.4.1"))
        assertFalse(Updater.newer("0.4.0", "0.4.0"))
        assertFalse(Updater.newer("1.0.0", "0.9.9"))
    }

    @Test fun neuerungenAusDenNotizen() {
        Locale.setDefault(Locale.GERMAN)
        val body = "* Sichtbar\n<!--\n- Ordner kopieren · Copy folders\n- S1 · F2 sind gut · S1 and F2 are good\n-->"
        assertEquals(listOf("Ordner kopieren", "S1 · F2 sind gut"), Updater.notes(body))
    }

    private fun keys(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    /** Wie das Signier-Werkzeug (.NET): Signatur als r||s, nicht DER. */
    private fun sig(k: KeyPair, name: String, sha: String) = name + " " + Base64.getEncoder().encodeToString(
        Signature.getInstance("SHA256withECDSAinP1363Format").run { initSign(k.private); update("$name\n$sha".toByteArray()); sign() },
    )

    @Test fun nurSigniertePaketeDieserVersion() {
        val k = keys()
        val pub = Base64.getEncoder().encodeToString(k.public.encoded)
        val sha = "a".repeat(64)
        val apk = "Gimbo-Auth-v9.9.9.apk"
        val block = { line: String -> "Notizen\n\n<!-- gimbo-signature\n$line\n-->\n" }
        // viele Signaturen, damit auch r oder s mit führender 0 bzw. gesetztem Vorzeichenbit vorkommen
        repeat(40) { assertTrue(Updater.trusted("v9.9.9", apk, sha, block(sig(k, apk, sha)), pub)) }
        assertFalse("fehlt", Updater.trusted("v9.9.9", apk, sha, "Notizen", pub))
        assertFalse("ohne Prüfsumme", Updater.trusted("v9.9.9", apk, null, block(sig(k, apk, sha)), pub))
        assertFalse("andere Prüfsumme", Updater.trusted("v9.9.9", apk, sha, block(sig(k, apk, "b".repeat(64))), pub))
        assertFalse("fremder Schlüssel", Updater.trusted("v9.9.9", apk, sha, block(sig(keys(), apk, sha)), pub))
        val alt = "Gimbo-Auth-v1.0.0.apk"
        assertFalse("altes Paket", Updater.trusted("v9.9.9", alt, sha, block(sig(k, alt, sha)), pub))
        assertFalse("Unsinn", Updater.trusted("v9.9.9", apk, sha, block("$apk AAAA"), pub))
    }
}
