package dev.hiarni.gimbo.auth

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Der Tresor darf nie als „nicht vorhanden“ gelten oder überschrieben werden, solange noch eine Fassung da ist. */
class VaultFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun abgebrochenesSchreibenZaehltAlsVorhanden() {
        assertFalse(vaultExists(tmp.root))
        File(tmp.root, "vault.bin.bak").writeText("alt")
        assertTrue(vaultExists(tmp.root))
    }

    @Test fun schluesselnameUeberlebtDieSperrdatei() {
        fun again(alias: String) = aliasOf(org.json.JSONObject(putAlias(org.json.JSONObject().put("type", "Pin"), alias, "geraet").toString()), "geraet")
        assertEquals("geraet", again("geraet"))
        assertEquals("geraet.17", again("geraet.17"))
    }

    @Test fun guardedSchlucktKeinenAbbruch() {
        assertEquals("ersatz", guarded({ throw java.security.ProviderException("x") }) { "ersatz" })
        org.junit.Assert.assertThrows(kotlinx.coroutines.CancellationException::class.java) { guarded<Unit>({ throw kotlinx.coroutines.CancellationException("weg") }) { } }
    }

    @Test fun zweimalNeuBeginnenBehaeltBeide() {
        File(tmp.root, "vault.bin").writeText("eins"); File(tmp.root, "lock.json").writeText("l1")
        setAside(tmp.root, 1)
        assertFalse(vaultExists(tmp.root))
        File(tmp.root, "vault.bin.bak").writeText("zwei")
        setAside(tmp.root, 2)
        assertFalse(vaultExists(tmp.root))
        assertEquals("eins", File(tmp.root, "vault.bin.1.alt").readText())
        assertEquals("l1", File(tmp.root, "lock.json.1.alt").readText())
        assertEquals("zwei", File(tmp.root, "vault.bin.bak.2.alt").readText())
    }
}
