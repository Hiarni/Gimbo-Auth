package dev.hiarni.gimbo.auth

import androidx.compose.ui.graphics.vector.PathParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class BrandsTest {
    companion object {
        @BeforeClass @JvmStatic fun setUp() { Brands.opener = { File("src/main/assets/brands", it).inputStream() } }
    }

    @Test fun matchesIssuers() {
        assertEquals("github", Brands.match("GitHub")?.slug)
        assertEquals("google", Brands.match("Google Mail")?.slug)
        assertEquals("google", Brands.match("accounts.google.com")?.slug)
        assertEquals("epicgames", Brands.match("Epic Games")?.slug)
        assertEquals("x", Brands.match("Twitter")?.slug)
        assertEquals("protonmail", Brands.match("Proton Mail")?.slug)
        assertNull(Brands.match(""))
        assertNull(Brands.match("Meine Bank"))
        // Alltagswörter treffen nur als ganzer Name
        for (n in listOf("Signal Iduna", "First Direct", "Adobe Express")) assertNull(n, Brands.match(n))
        assertEquals("signal", Brands.match("Signal")?.slug)
        assertEquals("signal", Brands.match("www.signal.org")?.slug)
    }

    @Test fun searchAndPaths() {
        val r = Brands.search("git")
        assertTrue(r.take(5).any { it.slug == "github" })
        assertTrue(Brands.search("").isEmpty())
        val p = Brands.path("github")
        assertNotNull(p)
        assertTrue(p!!.startsWith("M"))
        assertNull(Brands.path("gibtsnicht"))
        assertEquals(0xFF181717, Brands.get("github")!!.color)
    }

    @Test fun normMatchesScript() {
        assertEquals("1and1", Brands.norm("1&1"))
        assertEquals("googleplus", Brands.norm("Google+"))
        assertEquals("ao", Brands.norm("Äö")) // wie NFKD im Erzeugungs-Skript
    }

    @Test fun entryIcons() {
        fun e(issuer: String, icon: String) = Entry(id = "1", issuer = issuer, name = "", secret = "JBSWY3DPEHPK3PXP", icon = icon)
        assertEquals("steam", e("Steam", "").brand()?.slug)
        assertNull(e("Steam", "l:").brand())
        assertEquals("discord", e("Irgendwas", "b:discord").brand()?.slug)
        assertNull(e("Steam", "g:game").brand())
    }

    /** Compose liest zusammengeschriebene Bogen-Schalter („0 00-4.8“) falsch: jeder Pfad muss dasselbe ergeben wie mit lauter einzelnen Zahlen. */
    @Test fun alleLogosRichtigGelesen() {
        val number = Regex("[+-]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?")
        fun spaced(path: String) = Regex("([MLHVCSQTAZ])([^MLHVCSQTAZ]*)", RegexOption.IGNORE_CASE).replace(path) { m ->
            val (cmd, args) = m.destructured
            val out = mutableListOf<String>()
            var i = 0
            while (true) {
                while (i < args.length && (args[i].isWhitespace() || args[i] == ',')) i++
                if (i == args.length) break
                val flag = cmd in "Aa" && out.size % 7 in 3..4
                val n = if (flag) args.substring(i, i + 1).also { require(it in "01") } else requireNotNull(number.matchAt(args, i)).value
                out += n
                i += n.length
            }
            "$cmd ${out.joinToString(" ")} "
        }
        fun nodes(path: String) = runCatching { PathParser().parsePathString(path).toNodes() }.getOrNull()
        val slugs = File("src/main/assets/brands/index.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t') }
        assertTrue(slugs.size > 3000)
        val wrong = slugs.filter { slug -> Brands.path(slug)!!.let { nodes(it) == null || nodes(it) != nodes(spaced(it)) } }
        assertEquals("${wrong.size} Logos falsch: ${wrong.take(10)}", 0, wrong.size)
    }
}
