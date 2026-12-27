package dev.hiarni.gimbo.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Automatische Sperre: die Abwesenheit zählt über das Fenster hinaus. */
class AwayTest {
    @Test fun sperrtErstNachAblauf() {
        Away.left(1_000, true)
        assertFalse(Away.back(30_999, 30_000))
        Away.left(1_000, true)
        assertTrue(Away.back(31_000, 30_000))
    }

    @Test fun aufschubFuerDateiauswahl() {
        Away.left(1_000, true, 300_000)
        assertFalse(Away.back(60_000, 0))
        Away.left(1_000, true, 300_000)
        assertTrue(Away.back(301_000, 0))
        Away.left(1_000, true) // der Aufschub gilt nur einmal
        assertTrue(Away.back(2_000, 0))
    }

    @Test fun nurWasOffenWarUndNurEinmal() {
        Away.left(1_000, false)
        assertFalse(Away.back(999_000, 0))
        Away.left(1_000, true)
        assertTrue(Away.back(2_000, 0))
        assertFalse(Away.back(999_000, 0)) // zurück und nicht wieder weggegangen
    }
}
