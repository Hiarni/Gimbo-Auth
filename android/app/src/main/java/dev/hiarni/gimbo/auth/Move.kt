package dev.hiarni.gimbo.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Andere Authenticator-App: [file] = gibt eine Datei her, [qr] = zeigt QR-Codes, keins von beiden = Dienst für Dienst neu einrichten. */
enum class MoveApp(val title: String, val icon: String = "", val file: Boolean = false, val qr: Boolean = false) {
    Google("Google Authenticator", icon = "b:googleauthenticator", qr = true),
    Aegis("Aegis", icon = "b:aegisauthenticator", file = true),
    TwoFas("2FAS", file = true),
    Bitwarden("Bitwarden Authenticator", icon = "b:bitwarden", file = true),
    Proton("Proton Authenticator", icon = "b:proton", file = true),
    Ente("Ente Auth", icon = "b:ente", file = true),
    Microsoft("Microsoft Authenticator"),
    Authy("Authy"),
    ;

    val byHand get() = !file && !qr

    val sub get() = when {
        byHand -> t("Hat keinen Export, Schritt für Schritt neu einrichten", "Has no export, set up again step by step")
        qr -> t("QR-Code scannen", "Scan QR code")
        this == Aegis || this == TwoFas -> t("Datei laden, auch mit Passwort", "Load file, also with a password")
        else -> t("Datei laden, ohne Passwort exportiert", "Load file, exported without a password")
    }

    // Menünamen aus den Sprachdateien der Apps (Stand Ende 2026)
    val steps get() = when (this) {
        Google -> listOf(
            t("In Google Authenticator im Menü „Konten übertragen › Konten exportieren“ wählen", "In Google Authenticator choose “Transfer accounts › Export accounts” from the menu"),
            t("Den QR-Code hier scannen. Zeigt Google mehrere, alle nacheinander.", "Scan the QR code here. If Google shows several, scan them all, one after another."),
        )
        Aegis -> listOf(
            t("In Aegis unter Einstellungen „Importieren und exportieren › Exportieren“ wählen", "In Aegis settings choose “Import & Export › Export”"),
            t("Die Datei hier laden. Ist sie verschlüsselt, fragt Gimbo Auth nach dem Passwort.", "Load the file here. If it's encrypted, Gimbo Auth asks for the password."),
        )
        TwoFas -> listOf(
            t("In 2FAS unter Einstellungen „2FAS Backup › Export“ wählen", "In 2FAS settings choose “2FAS Backup › Export”"),
            t("Die Datei hier laden. Ist sie verschlüsselt, fragt Gimbo Auth nach dem Passwort.", "Load the file here. If it's encrypted, Gimbo Auth asks for the password."),
        )
        Bitwarden -> listOf(
            t("In Bitwarden Authenticator unter Einstellungen „Exportieren“ wählen (JSON oder CSV)", "In Bitwarden Authenticator settings choose “Export” (JSON or CSV)"),
            t("Die Datei hier laden", "Load the file here"),
        )
        Proton -> listOf(
            t("In Proton Authenticator unter Einstellungen „Exportieren“ und dann „Daten ohne Passwort exportieren“ wählen", "In Proton Authenticator settings choose “Export”, then export without a password"),
            t("Die Datei hier laden", "Load the file here"),
        )
        Ente -> listOf(
            t("In Ente Auth in den Einstellungen die Codes als Klartext exportieren", "In Ente Auth settings, export your codes as plain text"),
            t("Die Datei hier laden", "Load the file here"),
        )
        Microsoft, Authy -> listOf(
            t("Unten einen Dienst öffnen und anmelden", "Open a service below and sign in"),
            t("Dort die Authenticator-App neu einrichten", "Set up the authenticator app again there"),
            t("QR-Code scannen. Am selben Handy: den Einrichtungs-Link antippen oder ein Bildschirmfoto des QR-Codes laden.", "Scan the QR code. On the same phone: tap the setup link or load a screenshot of the QR code."),
            t("Den alten Eintrag erst löschen, wenn der neue Code funktioniert", "Only delete the old entry once the new code works"),
        )
    }
}

/** Dienst mit seiner Seite für die Zwei-Faktor-Anmeldung. [names]: so heißt er als Anbieter im Konto. */
class MoveService(val title: String, val url: String, val names: List<String>, val note: String = "", val only: (Entry) -> Boolean = { true }) {
    val host get() = url.substringAfter("://").substringBefore('/').removePrefix("www.")

    /** Ganze Wörter, sonst gälte „Box“ auch bei „Dropbox“. */
    fun moved(entries: List<Entry>) = entries.any { e -> only(e) && e.issuer.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).any { it in names } }
}

private val PRIVATE_MAIL = Regex("@(outlook|hotmail|live|msn)\\.", RegexOption.IGNORE_CASE)

// Nur Adressen, die nachweislich über die Anmeldung zur Sicherheitsseite führen
val MOVE_SERVICES get() = listOf(
    // Der Anbieter heißt privat und bei der Arbeit gleich: Haken nur bei einer Adresse, die sicher privat ist
    MoveService(t("Microsoft (privat)", "Microsoft (personal)"), "https://account.live.com/proofs/manage/additional", listOf("microsoft"), t("„Andere Authenticator-App“ wählen", "Choose “a different authenticator app”")) {
        PRIVATE_MAIL.containsMatchIn(it.name)
    },
    MoveService(t("Microsoft (Arbeit, Schule)", "Microsoft (work, school)"), "https://mysignins.microsoft.com/security-info", emptyList(), t("„Andere Authenticator-App“ wählen, falls erlaubt", "Choose “a different authenticator app” if allowed")),
    MoveService("Google", "https://myaccount.google.com/two-step-verification/authenticator", listOf("google", "gmail")),
    MoveService("GitHub", "https://github.com/settings/security", listOf("github")),
    MoveService("Amazon", t("https://www.amazon.de/a/settings/approval", "https://www.amazon.com/a/settings/approval"), listOf("amazon")) { !it.issuer.contains("web services", true) },
    MoveService("PayPal", "https://www.paypal.com/myaccount/security/", listOf("paypal")),
    MoveService("Instagram", "https://accountscenter.instagram.com/password_and_security/two_factor", listOf("instagram")),
    MoveService("Dropbox", "https://www.dropbox.com/account/security", listOf("dropbox")),
    MoveService("LinkedIn", "https://www.linkedin.com/psettings/two-step-verification", listOf("linkedin")),
)

@Composable
private fun MoveRow(title: String, sub: String, icon: String, state: ImageVector?, stateLabel: String? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Card(Modifier.padding(horizontal = 16.dp), onClick = onClick, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(remember(title, icon) { Entry(id = title, issuer = title, secret = "", icon = icon) }, 38.dp)
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
                Text(sub, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            if (state != null) Icon(state, stateLabel, tint = if (stateLabel != null) c.primary else c.onSurfaceVariant, modifier = Modifier.size(20.dp))
            else Text(t("Öffnen", "Open"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.primary)
        }
    }
}

@Composable
private fun MovePage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
    Header(title, onBack)
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).page().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun MoveScreen(onPick: (MoveApp) -> Unit, onBack: () -> Unit) = MovePage(t("Umziehen", "Move"), onBack) {
    for ((title, apps) in listOf(
        t("Alle Konten auf einmal", "All accounts at once") to MoveApp.entries.filter { !it.byHand },
        t("Dienst für Dienst", "One service at a time") to MoveApp.entries.filter { it.byHand },
    )) {
        GroupTitle(title)
        for (app in apps) MoveRow(app.title, app.sub, app.icon, Ic.Chevron) { onPick(app) }
    }
}

@Composable
fun MoveGuideScreen(app: MoveApp, entries: List<Entry>, scan: () -> Unit, image: () -> Unit, file: () -> Unit, open: (String) -> Unit, onBack: () -> Unit) =
    MovePage(app.title.substringBefore(' '), onBack) {
        val c = MaterialTheme.colorScheme
        Card(Modifier.padding(horizontal = 16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.byHand) Text(t("${app.title} gibt die Codes nicht heraus. Richte sie deshalb bei jedem Dienst neu ein:", "${app.title} doesn't hand out its codes. So set them up again at each service:"), fontSize = 14.sp, lineHeight = 19.sp, color = c.onSurface)
                app.steps.forEachIndexed { i, s ->
                    Row {
                        Text("${i + 1}", fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = c.primary, modifier = Modifier.widthIn(min = 20.dp).padding(end = 6.dp))
                        Text(s, fontSize = 14.sp, lineHeight = 19.sp, color = c.onSurfaceVariant)
                    }
                }
                if (app.file) Text(t("Danach die exportierte Datei löschen: ohne Passwort stehen alle Schlüssel lesbar darin.", "Delete the exported file afterwards: without a password it contains all keys in plain text."), fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (app.file) AuthButton(t("Datei laden", "Load file"), onClick = file)
            else {
                AuthButton(t("QR-Code scannen", "Scan QR code"), onClick = scan)
                AuthButton(t("QR-Code aus Bild", "QR code from image"), primary = false, onClick = image)
            }
        }
        if (app.byHand) {
            val services = MOVE_SERVICES
            val done = services.count { it.moved(entries) }
            GroupTitle(t("Häufige Dienste", "Common services") + if (done > 0) t(" · $done umgezogen", " · $done moved") else "")
            for (s in services) {
                val moved = s.moved(entries)
                MoveRow(s.title, if (moved) t("In Gimbo Auth vorhanden", "Already in Gimbo Auth") else s.note.ifEmpty { s.host }, "", if (moved) Ic.Check else null, if (moved) t("Umgezogen", "Moved") else null) { open(s.url) }
            }
            Text(t("Andere Dienste: dort in den Einstellungen unter Sicherheit nach „Authenticator-App“ oder „Zwei-Faktor“ suchen.", "Other services: look for “authenticator app” or “two-factor” in their security settings."),
                fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(24.dp, 4.dp))
        }
    }
