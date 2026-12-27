package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ChangelogTest {
    @Test fun echterChangelog() {
        val all = Changelog.parse(File("../../CHANGELOG.md").readText())
        assertEquals("0.1.9", all.first().version)
        assertEquals("0.1.0", all.last().version)
        assertEquals(3, all.first().points.size)
        assertEquals(15, all.first().fixes.size)
        // Englisch hat dieselben Versionen und gleich viele Punkte
        val en = Changelog.parse(File("../../CHANGELOG.en.md").readText())
        assertEquals(all.map { it.version to it.points.size + it.fixes.size }, en.map { it.version to it.points.size + it.fixes.size })
    }
}
