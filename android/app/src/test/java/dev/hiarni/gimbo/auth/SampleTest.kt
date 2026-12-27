package dev.hiarni.gimbo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleTest {
    @Test fun langesBildschirmfotoBleibtLesbar() {
        assertEquals(2, sampleForQr(1080, 20_000)) // 500 px breiter Code bleibt 250 px breit
        assertEquals(1, sampleForQr(1080, 2400))
        for ((w, h) in listOf(12_000 to 9_000, 1 to 50_000, 100_000 to 100_000)) sampleForQr(w, h).let { assertTrue((w / it).toLong() * (h / it) <= 8_000_000) }
        assertEquals(4, sampleForSide(4000, 3000, 512))
    }
}
