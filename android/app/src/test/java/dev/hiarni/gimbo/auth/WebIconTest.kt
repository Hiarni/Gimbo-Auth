package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URL

class WebIconTest {
    @Test fun adressen() {
        assertEquals("www.microsoft.com", WebIcon.clean("https://www.Microsoft.com/de-de?x=1"))
        assertEquals("github.com", WebIcon.clean("github.com"))
        assertNull(WebIcon.clean("keine adresse"))
        assertNull(WebIcon.clean("localhost"))
        assertEquals("microsoft.com", WebIcon.guess("Microsoft"))
        assertEquals("login.example.org", WebIcon.guess("login.example.org"))
        assertNull(WebIcon.guess("Meine Bank"))
        assertNull(WebIcon.guess("ab"))
        // nie ins eigene Netz
        assertNull(WebIcon.clean("10.0.0.10"))
        assertNull(WebIcon.clean("192.168.1.1"))
        assertNull(WebIcon.clean("nas.local"))
        assertNull(WebIcon.clean("router.fritz.box"))
        assertNull(WebIcon.clean("server.internal"))
        assertEquals("microsoft.com", WebIcon.base("login.www.microsoft.com"))
        assertEquals("bbc.co.uk", WebIcon.base("www.bbc.co.uk"))
    }

    @Test(timeout = 5000) fun praeparierteSeiteBremstNicht() {
        assertEquals(emptyList<URL>(), WebIcon.links("<link ".repeat(64_000), URL("https://example.com/")))
        assertEquals(emptyList<URL>(), WebIcon.links("<link " + "a".repeat(384_000), URL("https://example.com/")))
    }

    @Test fun symboleAusDerSeite() {
        val html = """
            <html><head>
            <link rel="icon" href="/favicon-16.png" sizes="16x16">
            <link rel='icon' type='image/svg+xml' href='/logo.svg'>
            <link href="https://cdn.example.com/icon-192.png" rel="icon" sizes="192x192">
            <link rel="apple-touch-icon" href="apple.png">
            <link rel="stylesheet" href="/x.css">
            <link rel="icon" href="http://unsicher.example.com/a.png" sizes="512x512">
            <link rel="icon" href="data:image/png;base64,AAAA">
            <link rel="icon" href="https://tracker.fremd.net/i.png" sizes="256x256">
            <link data-rel="icon" href="/falsch.png">
            </head></html>
        """.trimIndent()
        val got = WebIcon.links(html, URL("https://example.com/start/"))
        assertEquals(
            // cdn.example.com gehört zur selben Website und darf, fremde Server nicht
            listOf("https://example.com/start/apple.png", "https://cdn.example.com/icon-192.png", "https://example.com/favicon-16.png"),
            got.map { it.toString() },
        )
    }
}
