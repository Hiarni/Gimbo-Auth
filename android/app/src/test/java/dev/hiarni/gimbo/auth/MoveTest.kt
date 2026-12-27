package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class MoveTest {
    private fun moved(vararg issuers: String) = issuers.map { Entry(issuer = it, secret = "JBSWY3DPEHPK3PXP") }.let { list -> MOVE_SERVICES.filter { it.moved(list) }.map { it.host } }

    @Test fun hakenNurBeimRichtigenDienst() {
        assertEquals(listOf("github.com"), moved("GitHub"))
        assertEquals(listOf("dropbox.com"), moved("dropbox.com"))
        assertEquals(emptyList<String>(), moved("Microsoft")) // privat oder Arbeit? Ohne Adresse unklar, also kein Haken
        assertEquals(listOf("amazon.com"), moved("Amazon").map { it.replace("amazon.de", "amazon.com") })
        assertEquals(emptyList<String>(), moved("Amazon Web Services"))
        assertEquals(emptyList<String>(), moved("Googleplex", "Box", ""))
    }

    @Test fun microsoftNurBeiPrivaterAdresse() {
        fun host(name: String) = MOVE_SERVICES.filter { it.moved(listOf(Entry(issuer = "Microsoft", name = name, secret = "JBSWY3DPEHPK3PXP"))) }.map { it.host }
        assertEquals(listOf("account.live.com"), host("ich@Outlook.de"))
        assertEquals(emptyList<String>(), host("ich@firma.example"))
    }

    @Test fun linkZeigtWasDazukommt() {
        val list = (1..7).map { Entry(issuer = "Dienst$it", name = "a\n\nb", secret = "JBSWY3DPEHPK3PXP") }
        val lines = linkNames(list).lines()
        assertEquals(6, lines.size) // Zeilenumbrüche aus dem Link verschieben nichts
        assertTrue(lines[0].contains("Dienst1") && lines[5].contains("2"))
    }

    @Test fun mehrereKontenNieOhneRueckfrage() {
        val e = Entry(issuer = "A", name = "b", secret = "JBSWY3DPEHPK3PXP")
        assertTrue(asksFirst(Found(listOf(e, e.copy(id = "2")))))
        assertTrue(asksFirst(Found(listOf(e), 1)))
        assertTrue(asksFirst(Found(listOf(e), part = 1, parts = 2)))
        assertFalse(asksFirst(Found(listOf(e)))) // ein einzelnes öffnet den Editor und wird erst dort gespeichert
        assertFalse(asksFirst(Found(emptyList(), 2)))
    }

    @Test fun nurHttps() = assertTrue(MOVE_SERVICES.all { it.url.startsWith("https://") } && MoveApp.entries.all { it.steps.size >= 2 })
}
