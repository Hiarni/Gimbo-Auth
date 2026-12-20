package dev.hiarni.gimbo.auth

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LicenseTest {
    @Test fun lizenztextUmbrechen() {
        val r = reflowLicense(File("../../LICENSE").readText())
        // Absätze werden eine Zeile, Abschnitte und Aufzählungen bleiben eigene Zeilen
        assertTrue(r.lines().any { it.trim() == "The GNU General Public License is a free, copyleft license for software and other kinds of works." })
        assertTrue(r.lines().any { it.trim() == "0. Definitions." })
        assertTrue(r.lines().any { it.startsWith("a) The work must carry prominent notices") && it.endsWith("relevant date.") })
        assertTrue(!r.contains("\n\n\n"))
        val apache = reflowLicense(File("../../LICENSES/Apache-2.0.txt").readText())
        assertTrue(apache.lines().any { it.startsWith("(a) You must give any other recipients of the Work or Derivative Works a copy of this License; and") })
    }
}
