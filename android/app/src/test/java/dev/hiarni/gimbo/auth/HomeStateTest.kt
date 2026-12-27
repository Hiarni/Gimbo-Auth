package dev.hiarni.gimbo.auth

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File

/** Übersicht nach dem Bearbeiten: echte Liste gezeichnet, Bilder werden verworfen. */
class HomeStateTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        snapshotHandler = object : SnapshotHandler {
            override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler {
                override fun handle(image: BufferedImage) = Unit
                override fun close() = Unit
            }
            override fun close() = Unit
        },
    )

    private fun e(name: String, group: String = "") = Entry(id = name, issuer = name, secret = "JBSWY3DPEHPK3PXP", group = group)
    private val list = (10..49).map { e("Konto $it") }

    private fun show(entries: List<Entry>, state: HomeState) = paparazzi.snapshot {
        AuthTheme(1) { HomeScreen(entries, Settings(sort = 1), HomeActions({ _, _ -> }, {}, {}, {}, {}, { _, _, _ -> }), Clock(1_765_432_812_000L), state) }
    }

    @Test fun listeBleibtNachUmbenennenStehen() {
        Brands.opener = { File("src/main/assets/brands", it).inputStream() }
        val renamed = list.map { if (it.id == "Konto 20") it.copy(issuer = "Zoom") else it }
        fun after(stay: Boolean): Int {
            val state = HomeState()
            state.grid.requestScrollToItem(10)
            show(list, state)
            assertEquals(10, state.grid.firstVisibleItemIndex)
            if (stay) state.stay()
            show(renamed, state)
            return state.grid.firstVisibleItemIndex
        }
        assertTrue(after(stay = false) > 20) // ohne: die Liste springt dem Konto ans Ende hinterher
        assertEquals(10, after(stay = true))
    }

    @Test fun gruppenfilterVerdecktNeueKonten() {
        val old = listOf(e("a", "Arbeit"))
        assertTrue(hiddenByGroup(old, old + e("b"), "Arbeit"))
        assertFalse(hiddenByGroup(old, old + e("b", " Arbeit "), "Arbeit"))
        assertFalse(hiddenByGroup(old, old + e("b"), ""))
        assertFalse(hiddenByGroup(old + e("c"), old + e("c"), "Arbeit"))
    }
}
