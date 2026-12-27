package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Test

/** „Anordnen“ darf nur die Reihenfolge ändern, nie Einträge verlieren oder alte Stände zurückschreiben. */
class OrderTest {
    private fun e(id: String, icon: String = "") = Entry(id = id, issuer = id, secret = "JBSWY3DPEHPK3PXP", icon = icon)

    @Test fun nurReihenfolge() {
        val now = listOf(e("a"), e("b", icon = "i:neu"), e("c"))
        val order = listOf(e("c"), e("a"), e("b"))
        // Das Logo, das nach dem Öffnen von „Anordnen“ kam, bleibt
        assertEquals(listOf(e("c"), e("a"), e("b", icon = "i:neu")), applyOrder(now, order))
    }

    @Test fun inzwischenWiederhergestelltBleibt() {
        // „Rückgängig“ nach dem Löschen, während „Anordnen“ offen war: der Eintrag fehlt in der Liste, bleibt aber erhalten
        val now = listOf(e("a"), e("x"), e("b"))
        assertEquals(listOf(e("b"), e("a"), e("x")), applyOrder(now, listOf(e("b"), e("a"))))
    }

    @Test fun umlauteStehenBeiIhremBuchstaben() {
        val old = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMAN)
            assertEquals(listOf("Österreichische Post", "paypal", "Zalando"), ordered(listOf(e("Zalando"), e("Österreichische Post"), e("paypal")), 1).map { it.id })
            assertEquals(listOf("Ärzte", "Privat"), groupsOf(listOf(e("1").copy(group = "Privat"), e("2").copy(group = " Ärzte "), e("3"))))
        } finally { java.util.Locale.setDefault(old) }
    }

    @Test fun symbolZeigtGanzesEmoji() {
        assertEquals("🔑", initial(" 🔑 Tresor"))
        assertEquals("G", initial("github"))
        assertEquals("", initial(" "))
    }

    @Test fun inzwischenGeloeschtKommtNichtZurueck() {
        assertEquals(listOf(e("b")), applyOrder(listOf(e("b")), listOf(e("a"), e("b"))))
    }
}
