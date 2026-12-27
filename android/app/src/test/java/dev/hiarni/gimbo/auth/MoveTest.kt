package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveTest {
    private fun moved(vararg issuers: String) = issuers.map { Entry(issuer = it, secret = "JBSWY3DPEHPK3PXP") }.let { list -> MOVE_SERVICES.filter { it.moved(list) }.map { it.host } }

    @Test fun hakenNurBeimRichtigenDienst() {
        assertEquals(listOf("github.com"), moved("GitHub"))
        assertEquals(listOf("dropbox.com"), moved("dropbox.com"))
        assertEquals(listOf("account.live.com"), moved("Microsoft"))
        assertEquals(emptyList<String>(), moved("Googleplex", "Box", ""))
    }

    @Test fun nurHttps() = assertTrue(MOVE_SERVICES.all { it.url.startsWith("https://") } && MoveApp.entries.all { it.steps.size >= 2 })
}
