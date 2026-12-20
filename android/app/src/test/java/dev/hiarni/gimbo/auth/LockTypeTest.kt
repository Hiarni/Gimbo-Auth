package dev.hiarni.gimbo.auth

import dev.hiarni.gimbo.auth.Vault.Lock
import org.junit.Assert.assertEquals
import org.junit.Test

/** Welche Sperre entsteht: ein Fehler hier würde den Tresor still ohne Abfrage öffnen. */
class LockTypeTest {
    @Test fun alleKombinationen() {
        // PIN und Passwort nur mit Geheimnis, sonst keine Sperre (z. B. „Sperre aus“ über setLock(type, null))
        assertEquals(Lock.Pin, lockType(Lock.Pin, true))
        assertEquals(Lock.Password, lockType(Lock.Password, true))
        assertEquals(Lock.None, lockType(Lock.Pin, false))
        assertEquals(Lock.None, lockType(Lock.Password, false))
        // Die Handy-Sperre braucht kein Geheimnis und bleibt auch mit einem die Handy-Sperre
        assertEquals(Lock.Device, lockType(Lock.Device, false))
        assertEquals(Lock.Device, lockType(Lock.Device, true))
        assertEquals(Lock.None, lockType(Lock.None, false))
        assertEquals(Lock.None, lockType(Lock.None, true))
    }

    @Test fun namenInLockJsonBleiben() {
        // lock.json speichert den Namen: umbenennen hieße, dass eine bestehende Sperre als „keine“ gelesen wird
        assertEquals(listOf("None", "Pin", "Password", "Device"), Lock.entries.map { it.name })
    }
}
