package dev.hiarni.gimbo.auth

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO

// README-Bild der App: Liste (hell), Kacheln (dunkel), Bearbeiten (hell), Sperre (dunkel) nebeneinander,
// Deutsch (docs/app.png) und Englisch (docs/en/app.png). Schreibt nur bei ./gradlew :app:recordPaparazziDebug.
class PhoneShots {
    private val shots = LinkedHashMap<String, BufferedImage>()

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.NoActionBar",
        snapshotHandler = object : SnapshotHandler {
            override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler {
                override fun handle(image: BufferedImage) {
                    shots[snapshot.name!!] = image
                }

                override fun close() = Unit
            }

            override fun close() = Unit
        },
    )

    /** Eigenes Bild als Symbol (Verlauf mit Kreis), wie es die App aus einem Foto macht. */
    private fun picture(): String {
        val img = BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.paint = GradientPaint(0f, 0f, java.awt.Color(0x22, 0xC1, 0xC3), 128f, 128f, java.awt.Color(0x2D, 0x5B, 0xFD))
        g.fillRect(0, 0, 128, 128)
        g.color = java.awt.Color(255, 255, 255, 220)
        g.fillRoundRect(30, 38, 68, 20, 8, 8)
        g.fillRoundRect(30, 66, 68, 20, 8, 8)
        g.color = java.awt.Color(0x3D, 0xDC, 0x84)
        g.fillOval(84, 44, 8, 8)
        g.fillOval(84, 72, 8, 8)
        g.dispose()
        return Crypt.b64(ByteArrayOutputStream().also { ImageIO.write(img, "PNG", it) }.toByteArray())
    }

    private fun sample(): List<Entry> {
        fun e(issuer: String, name: String, secret: String, group: String = "", color: Int = -1, icon: String = "", pinned: Boolean = false, hotp: Boolean = false) =
            Entry(issuer = issuer, name = name, secret = secret, group = group, color = color, icon = icon, pinned = pinned, hotp = hotp)
        return listOf(
            e("GitHub", "hiarni", "JBSWY3DPEHPK3PXP", t("Arbeit", "Work"), pinned = true),
            e("Google", "max.muster@example.com", "GEZDGNBVGY3TQOJQ", t("Privat", "Personal")),
            e("Heimserver", "admin", "MFRGGZDFMZTWQ2LK", t("Privat", "Personal"), icon = "i:${picture()}"),
            e(t("Meine Bank", "My bank"), "max.muster", "KRSXG5CTMVRXEZLU", t("Finanzen", "Finance"), 6, "g:bank"),
            e("Microsoft", "max@firma.example", "ONSWG4TFORXXK3TP", t("Arbeit", "Work"), 8, "g:work"),
            e("Steam", "maxplays", "NBSWY3DPO5XXE3DE", t("Privat", "Personal")),
            e("Nextcloud", "max", "MZXW6YTBOI", t("Privat", "Personal")),
            e("VPN", t("Büro", "Office"), "GEZDGNBVGY3TQOJQGEZDGNBV", t("Arbeit", "Work"), 1, "g:key", hotp = true),
        )
    }

    @Test fun deutsch() = shoot(Locale.GERMAN, "app.png")

    @Test fun english() = shoot(Locale.ENGLISH, "en/app.png")

    /** Nur zum Ansehen (nicht in der README): Größen klein, normal, groß als Liste und Kacheln, nach build/. */
    @Test fun groessen() {
        Brands.opener = { File("src/main/assets/brands", it).inputStream() }
        listOf("github", "google", "steam", "nextcloud").forEach { logo(it) }
        Locale.setDefault(Locale.GERMAN)
        val list = sample()
        val clock = Clock(1_765_432_812_000L)
        for (size in 0..2) paparazzi.snapshot("g$size") { Phone { HomeScreen(list, Settings(size = size), none, clock) } }
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT))
        for (size in listOf(0, 2)) paparazzi.snapshot("k$size") { Phone { HomeScreen(list, Settings(layout = 2, size = size), none, clock) } }
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5)
        if (!System.getProperty("paparazzi.test.record").toBoolean()) return
        val out = File("build/vorschau-groessen.png")
        ImageIO.write(combine(shots.values.toList()), "PNG", out)
        println("Vorschau geschrieben: ${out.absolutePath}")
    }

    private val none = HomeActions({ _, _ -> }, {}, {}, {}, {}, { _, _, _ -> })

    private fun shoot(locale: Locale, file: String) {
        Brands.opener = { File("src/main/assets/brands", it).inputStream() }
        listOf("github", "google", "steam", "nextcloud").forEach { logo(it) } // vorab, sonst lädt die Oberfläche sie erst nach dem Bild
        Locale.setDefault(locale)
        val list = sample()
        val clock = Clock(1_765_432_812_000L) // noch 18 s bis zum nächsten Code
        paparazzi.snapshot("1") { Phone { HomeScreen(list, Settings(), none, clock) } }
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT))
        paparazzi.snapshot("2") { Phone { HomeScreen(list, Settings(layout = 2, group = t("Privat", "Personal")), none, clock) } }
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5)
        paparazzi.snapshot("3") {
            Phone { EditScreen(list[3], false, listOf(t("Arbeit", "Work"), t("Finanzen", "Finance"), t("Privat", "Personal")), {}, {}, {}, startScroll = 760, onBack = {}) }
        }
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT))
        paparazzi.snapshot("4") { Phone { LockScreen(Bio(true, {}, {}), pinMode = true, bioOn = true) {} } }
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5)
        if (!System.getProperty("paparazzi.test.record").toBoolean()) return
        val docs = File(System.getProperty("gimbo.docs") ?: return)
        val out = File(docs, file).apply { parentFile!!.mkdirs() }
        ImageIO.write(combine(shots.values.toList()), "PNG", out)
        println("Screenshot geschrieben: $out")
    }

    @Composable
    private fun Phone(content: @Composable () -> Unit) = AuthTheme {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            StatusBar()
            Box(Modifier.weight(1f)) { content() }
            GestureBar()
        }
    }

    /** Nachgebaute Statusleiste (Paparazzis eigene ist schwarz und halbiert die Auflösung). */
    @Composable
    private fun StatusBar() {
        val c = MaterialTheme.colorScheme.onBackground
        Row(Modifier.fillMaxWidth().height(38.dp).padding(start = 36.dp, end = 34.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("9:41", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c, modifier = Modifier.weight(1f))
            Icon(Wifi, null, tint = c, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Icon(Battery, null, tint = c, modifier = Modifier.size(15.dp))
        }
    }

    @Composable
    private fun GestureBar() {
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(108.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)))
        }
    }

    private fun path(d: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black)).build()

    private val Wifi = path("M1,9l2,2c4.97,-4.97 13.03,-4.97 18,0l2,-2C16.93,2.93 7.08,2.93 1,9zM9,17l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0zM5,13l2,2c2.76,-2.76 7.24,-2.76 10,0l2,-2C15.14,9.14 8.87,9.14 5,13z")
    private val Battery = path("M15.67,4H14V2h-4v2H8.33C7.6,4 7,4.6 7,5.33v15.33C7,21.4 7.6,22 8.33,22h7.33c0.74,0 1.34,-0.6 1.34,-1.33V5.33C17,4.6 16.4,4 15.67,4z")

    // Vier Handys nebeneinander auf dunklem Grund mit runden Ecken (wie bei Gimbo Air)
    private fun combine(images: List<BufferedImage>): BufferedImage {
        val w = images[0].width
        val h = images[0].height
        val gap = 96
        val pad = 112
        val result = BufferedImage(pad * 2 + images.size * w + (images.size - 1) * gap, pad * 2 + h, BufferedImage.TYPE_INT_ARGB)
        val g = result.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.color = java.awt.Color(0x10, 0x0D, 0x26)
        g.fillRoundRect(0, 0, result.width, result.height, 128, 128)
        images.forEachIndexed { i, img ->
            val x = pad + i * (w + gap)
            val shape = RoundRectangle2D.Float(x.toFloat(), pad.toFloat(), w.toFloat(), h.toFloat(), 88f, 88f)
            g.clip = shape
            g.drawImage(img, x, pad, w, h, null)
            g.clip = null
            g.color = java.awt.Color(255, 255, 255, 40)
            g.draw(shape)
        }
        g.dispose()
        return result
    }
}
