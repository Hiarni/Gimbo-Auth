package dev.hiarni.gimbo.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth

class SettingsActions(
    val setLock: (Vault.Lock) -> Unit,
    val bio: Bio,
    val backupNow: () -> Unit,
    val chooseAutoBackup: () -> Unit,
    val restore: () -> Unit,
    val version: String,
    val update: () -> Unit = {},
    val changelog: List<ChangelogEntry> = emptyList(),
    val licenses: () -> Unit = {},
)

private val LOCK_TIMES = listOf(0, 30, 60, 300, 900)

private fun lockTimeText(s: Int) = when (s) {
    0 -> t("sofort", "right away")
    in 1..59 -> t("nach $s Sekunden", "after $s seconds")
    60 -> t("nach 1 Minute", "after 1 minute")
    else -> t("nach ${s / 60} Minuten", "after ${s / 60} minutes")
}

@Composable
fun SettingsScreen(a: SettingsActions, onBack: () -> Unit) {
    val s = Vault.settings
    var askNoLock by remember { mutableStateOf(false) }
    var askPassword by remember { mutableStateOf(false) }
    var askAutoOff by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        Header(t("Einstellungen", "Settings"), onBack)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).page().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupTitle(t("Sicherheit", "Security"))
            SettingRow(
                Ic.Lock, t("Sperre", "Lock"),
                when (Vault.lock) {
                    Vault.Lock.Pin -> t("PIN · Codes nur nach Entsperren", "PIN · codes only after unlocking")
                    Vault.Lock.Password -> t("Passwort · Codes nur nach Entsperren", "Password · codes only after unlocking")
                    Vault.Lock.Device -> if (a.bio.phone) t("Handy-Sperre · Fingerabdruck, Gesicht oder PIN/Muster des Handys", "Phone lock · fingerprint, face or the phone's PIN/pattern")
                    else t("Das Handy hat keine Displaysperre mehr: Gimbo Auth öffnet ohne Abfrage. Richte am Handy eine ein oder wähle PIN.", "The phone has no screen lock anymore: Gimbo Auth opens without asking. Set one up on the phone or choose a PIN.")
                    Vault.Lock.None -> t("Aus · wer das Handy hat, sieht die Codes", "Off · whoever has the phone sees the codes")
                },
                warn = Vault.lock == Vault.Lock.None || (Vault.lock == Vault.Lock.Device && !a.bio.phone),
                action = if (Vault.lock == Vault.Lock.Pin || Vault.lock == Vault.Lock.Password) t("Ändern", "Change") else null,
                onClick = { a.setLock(Vault.lock) },
                below = {
                    val order = listOf(Vault.Lock.None, Vault.Lock.Device, Vault.Lock.Pin, Vault.Lock.Password)
                    Choice(listOf(t("Aus", "Off"), t("Handy-Sperre", "Phone lock"), "PIN", t("Passwort", "Password")), order.indexOf(Vault.lock)) { i ->
                        val l = order[i]
                        if (l == Vault.lock && (l == Vault.Lock.None || l == Vault.Lock.Device)) Unit
                        else if (l == Vault.Lock.None) askNoLock = true
                        else a.setLock(l)
                    }
                },
            )
            when (Vault.lock) {
                // Ohne Sperre schaltet Fingerabdruck/Gesicht direkt die Handy-Sperre ein
                Vault.Lock.None -> SettingRow(
                    Ic.Key, t("Fingerabdruck oder Gesicht", "Fingerprint or face"),
                    if (a.bio.phone) t("Entsperren wie dein Handy: Finger, Gesicht oder Handy-PIN", "Unlock like your phone: finger, face or phone PIN")
                    else t("Am Handy ist keine Displaysperre eingerichtet", "No screen lock is set up on this phone"),
                ) { AuthSwitch(t("Fingerabdruck oder Gesicht", "Fingerprint or face"), false, enabled = a.bio.phone) { on -> if (on) a.setLock(Vault.Lock.Device) } }
                Vault.Lock.Pin, Vault.Lock.Password -> SettingRow(
                    Ic.Key, t("Fingerabdruck", "Fingerprint"),
                    if (a.bio.available) {
                        if (Vault.lock == Vault.Lock.Pin) t("Entsperren mit dem Finger (oder sicherem Gesicht), die PIN bleibt als Ersatz", "Unlock with your finger (or secure face), the PIN stays as a fallback")
                        else t("Entsperren mit dem Finger (oder sicherem Gesicht), das Passwort bleibt als Ersatz", "Unlock with your finger (or secure face), the password stays as a fallback")
                    }
                    else t("Kein sicherer Fingerabdruck eingerichtet. Für die Gesichtserkennung die Handy-Sperre wählen.", "No secure fingerprint set up. For face unlock choose the phone lock."),
                ) { AuthSwitch(t("Fingerabdruck", "Fingerprint"), Vault.bio, enabled = a.bio.available) { on -> if (on) a.bio.enroll { } else Vault.bioOff() } }
                Vault.Lock.Device -> Unit
            }
            if (Vault.lock != Vault.Lock.None) {
                SettingRow(Ic.Restore, t("Automatisch sperren", "Lock automatically"), t("Im Hintergrund ${lockTimeText(s.autoLock)}", "In the background ${lockTimeText(s.autoLock)}"), below = {
                    val i = LOCK_TIMES.indexOf(s.autoLock).coerceAtLeast(0)
                    Choice(listOf(t("Sofort", "Now"), "30 s", "1 min", "5 min", "15 min"), i) { n -> Vault.editSettings { it.copy(autoLock = LOCK_TIMES[n]) } }
                })
            }
            SettingRow(Ic.Camera, t("Bildschirmfotos erlauben", "Allow screenshots"), t("Aus: keine Bildschirmfotos, und die App-Übersicht zeigt keine Codes", "Off: no screenshots, and the recent apps view shows no codes")) {
                AuthSwitch(t("Bildschirmfotos erlauben", "Allow screenshots"), s.shots) { on -> Vault.editSettings { it.copy(shots = on) } }
            }

            GroupTitle(t("Darstellung", "Appearance"))
            SettingRow(Ic.Palette, t("Design", "Theme"), t("Hell, dunkel oder wie das Handy", "Light, dark or like the phone"), below = {
                Choice(listOf(t("System", "System"), t("Hell", "Light"), t("Dunkel", "Dark")), s.theme) { n -> Vault.editSettings { it.copy(theme = n) } }
            })
            SettingRow(Ic.Eye, t("Codes verbergen", "Hide codes"), t("Erst nach einem Tipp zeigen, ein zweiter kopiert", "Show only after a tap, a second one copies")) {
                AuthSwitch(t("Codes verbergen", "Hide codes"), s.hide) { on -> Vault.editSettings { it.copy(hide = on) } }
            }
            SettingRow(Ic.Refresh, t("Nächsten Code zeigen", "Show next code"), t("In den letzten 5 Sekunden steht der folgende Code schon darunter", "In the last 5 seconds the following code already shows below")) {
                AuthSwitch(t("Nächsten Code zeigen", "Show next code"), s.next) { on -> Vault.editSettings { it.copy(next = on) } }
            }
            SettingRow(Ic.Mail, t("Kontoname zeigen", "Show account name"), t("Unter dem Anbieter, z. B. die E-Mail-Adresse", "Below the service, e.g. the email address")) {
                AuthSwitch(t("Kontoname zeigen", "Show account name"), s.showName) { on -> Vault.editSettings { it.copy(showName = on) } }
            }
            SettingRow(
                Ic.Globe, t("Fehlende Logos aus dem Netz", "Missing logos from the web"),
                t("Für neue Konten ohne eingebautes Logo das Symbol einmal von der Website des Dienstes laden. Nur diese erfährt davon.",
                    "For new accounts without a built-in logo, load the icon once from the service's website. Only that site learns about it."),
            ) { AuthSwitch(t("Fehlende Logos aus dem Netz", "Missing logos from the web"), s.webLogos) { on -> Vault.editSettings { it.copy(webLogos = on) } } }

            GroupTitle(t("Sicherung", "Backup"))
            SettingRow(
                Ic.Key, t("Sicherungs-Passwort", "Backup password"),
                if (Vault.hasBackupKey) t("Festgelegt · damit lässt sich jede Sicherung öffnen", "Set · it opens every backup")
                else t("Nötig für Sicherungen; ohne es lässt sich keine Sicherung öffnen", "Needed for backups; without it no backup can be opened"),
                if (Vault.hasBackupKey) t("Ändern", "Change") else t("Festlegen", "Set"), { askPassword = true },
            )
            SettingRow(
                Ic.Backup, t("Jetzt sichern", "Back up now"),
                t("Verschlüsselte Datei auf dem Handy, USB oder in Drive, OneDrive, Nextcloud …", "Encrypted file on the phone, USB or in Drive, OneDrive, Nextcloud …"),
                t("Sichern", "Back up"), { if (Vault.hasBackupKey) a.backupNow() else askPassword = true },
            )
            SettingRow(
                Ic.Cloud, t("Automatisch sichern", "Back up automatically"),
                when {
                    s.backupUri.isBlank() -> t("Aus · nach jeder Änderung in eine Datei deiner Wahl, auch in der Cloud", "Off · after every change into a file of your choice, also in the cloud")
                    s.backupError -> t("Letzter Versuch fehlgeschlagen · Ziel neu wählen", "Last attempt failed · choose the target again")
                    s.backupAt > 0 -> t("An · zuletzt ${fmtWhen(s.backupAt)}", "On · last ${fmtWhen(s.backupAt)}")
                    else -> t("An · sichert bei der nächsten Änderung", "On · backs up at the next change")
                },
                warn = s.backupError,
                action = if (s.backupUri.isNotBlank()) t("Ziel", "Target") else null, onClick = { if (Vault.hasBackupKey) a.chooseAutoBackup() else askPassword = true },
            ) {
                AuthSwitch(t("Automatisch sichern", "Back up automatically"), s.backupUri.isNotBlank()) { on ->
                    if (!on) askAutoOff = true else if (Vault.hasBackupKey) a.chooseAutoBackup() else askPassword = true
                }
            }
            SettingRow(
                Ic.Restore, t("Wiederherstellen oder importieren", "Restore or import"),
                t("Gimbo-Auth-Sicherung oder otpauth-Liste (Aegis, 2FAS, Bitwarden …); Vorhandenes bleibt", "Gimbo Auth backup or otpauth list (Aegis, 2FAS, Bitwarden …); existing entries stay"),
                t("Öffnen", "Open"), a.restore,
            )

            GroupTitle(t("Updates", "Updates"))
            val up = Updater.state
            val info = Updater.infoOf(up)
            SettingRow(
                Ic.Download, "Gimbo Auth ${a.version}",
                when (up) {
                    UpdateState.Checking -> t("Suche nach Updates …", "Checking for updates …")
                    UpdateState.UpToDate -> t("Aktuell", "Up to date")
                    is UpdateState.Available -> t("Update ${up.info.version} ist da", "Update ${up.info.version} is here")
                    is UpdateState.Downloading -> t("Lädt … ${(up.progress * 100).toInt()} %", "Downloading … ${(up.progress * 100).toInt()} %")
                    is UpdateState.Installing -> t("Wird installiert …", "Installing …")
                    is UpdateState.Confirm -> t("Wartet auf deine Bestätigung", "Waiting for your confirmation")
                    is UpdateState.Failed -> up.message
                    UpdateState.Idle -> t("Updates kommen signiert von GitHub", "Updates come signed from GitHub")
                },
                warn = up is UpdateState.Failed,
                action = when {
                    up is UpdateState.Checking || up is UpdateState.Downloading || up is UpdateState.Installing -> null
                    info != null -> t("Installieren", "Install")
                    else -> t("Suchen", "Check")
                },
                onClick = a.update,
            )
            SettingRow(
                Ic.Refresh, t("Automatisch nach Updates suchen", "Check for updates automatically"),
                t("Beim Öffnen, höchstens alle 3 Stunden. Fragt nur GitHub, kein Hintergrund.", "When opening, at most every 3 hours. Only asks GitHub, nothing in the background."),
            ) { AuthSwitch(t("Automatisch nach Updates suchen", "Check for updates automatically"), s.updates) { on -> Vault.editSettings { it.copy(updates = on) } } }
            // Was das Update bringt (aus den Release-Notizen), darunter der eingebaute Changelog
            info?.notes?.takeIf { it.isNotEmpty() }?.let { notes ->
                Card(Modifier.padding(horizontal = 16.dp)) {
                    Column {
                        Text(t("Neu in ${info.version}", "New in ${info.version}"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        notes.forEach { Text("• $it", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp) }
                    }
                }
            }
            if (a.changelog.isNotEmpty()) ChangelogCard(a.changelog)

            GroupTitle(t("Über", "About"))
            SettingRow(
                Ic.Info, "Gimbo Auth",
                t("Quelloffen (GPL-3.0) · keine Werbung, kein Tracking, der Tresor geht nie ins Netz", "Open source (GPL-3.0) · no ads, no tracking, the vault never goes online"),
                "GitHub", { uri.openUri("https://github.com/Hiarni/Gimbo-Auth") },
            )
            SettingRow(
                Ic.Code, t("Open-Source-Lizenzen", "Open-source licenses"),
                t("Gimbo Auth und alle enthaltenen Bibliotheken", "Gimbo Auth and all included libraries"),
                t("Ansehen", "View"), a.licenses,
            )
        }
    }
    if (askNoLock) Confirm(
        t("Sperre ausschalten?", "Turn off the lock?"),
        t("Dann sieht jeder, der dein entsperrtes Handy in der Hand hat, alle Codes. Verschlüsselt bleibt der Tresor trotzdem.",
            "Then anyone holding your unlocked phone sees all codes. The vault stays encrypted anyway."),
        t("Ausschalten", "Turn off"), { askNoLock = false; a.setLock(Vault.Lock.None) },
    ) { askNoLock = false }
    if (askAutoOff) Confirm(
        t("Automatisch sichern aus?", "Turn off automatic backup?"),
        t("Die zuletzt geschriebene Datei bleibt, wird aber nicht mehr aktualisiert.", "The last written file stays but is no longer updated."),
        t("Ausschalten", "Turn off"), { askAutoOff = false; Vault.editSettings { it.copy(backupUri = "", backupAt = 0, backupError = false) } },
    ) { askAutoOff = false }
    if (askPassword) BackupPasswordDialog(change = Vault.hasBackupKey) { askPassword = false }
}

/** Mindestens 8 Zeichen, weil die Datei das Handy verlässt. */
@Composable
fun BackupPasswordDialog(change: Boolean, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val ok = p1.length >= 8 && p1 == p2
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        modifier = Modifier.fieldDialog(), properties = FieldDialog,
        shape = RoundedCornerShape(28.dp), containerColor = c.surface,
        title = { Text(if (change) t("Sicherungs-Passwort ändern", "Change backup password") else t("Sicherungs-Passwort", "Backup password"), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("Verschlüsselt jede Sicherung. Merk es dir gut: ohne dieses Passwort lässt sich keine Sicherung öffnen, auch nicht von uns.",
                        "Encrypts every backup. Remember it well: without this password no backup can be opened, not even by us.") +
                        if (change) t(" Ältere Sicherungen brauchen weiter das alte Passwort.", " Older backups still need the old password.") else "",
                    fontSize = 13.sp, color = c.onSurfaceVariant,
                )
                Field(p1, { p1 = it }, t("Passwort (mind. 8 Zeichen)", "Password (min. 8 characters)"), secret = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
                Field(p2, { p2 = it }, t("Wiederholen", "Repeat"), secret = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password),
                    error = if (p2.isNotEmpty() && p1 != p2) t("Nicht gleich", "Doesn't match") else null)
                if (busy) { Spacer(Modifier.height(4.dp)); CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            TextButton({ busy = true; Vault.setBackupPassword(p1.toCharArray()) { onClose() } }, enabled = ok && !busy) {
                Text(t("Festlegen", "Set"), color = if (ok) MaterialTheme.colorScheme.primary else c.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClose, enabled = !busy) { Text(t("Abbrechen", "Cancel"), color = c.onSurface) } },
    )
}

@Composable
fun RestorePasswordDialog(app: String, wrong: Boolean, busy: Boolean, onOk: (CharArray) -> Unit, onCancel: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var p by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        modifier = Modifier.fieldDialog(), properties = FieldDialog,
        shape = RoundedCornerShape(28.dp), containerColor = c.surface,
        title = { Text(if (app.isEmpty()) t("Sicherung öffnen", "Open backup") else t("Export aus $app öffnen", "Open $app export"), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (app.isEmpty()) t("Das Sicherungs-Passwort von damals eingeben.", "Enter the backup password used back then.")
                    else t("Das Passwort eingeben, mit dem $app die Datei verschlüsselt hat.", "Enter the password $app used to encrypt the file."), fontSize = 13.sp, color = c.onSurfaceVariant)
                Field(p, { p = it }, if (app.isEmpty()) t("Sicherungs-Passwort", "Backup password") else t("Passwort", "Password"), secret = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password),
                    error = if (wrong) t("Falsches Passwort oder beschädigte Datei", "Wrong password or damaged file") else null, onDone = { if (p.isNotEmpty() && !busy) onOk(p.toCharArray()) })
                if (busy) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = { TextButton({ onOk(p.toCharArray()) }, enabled = p.isNotEmpty() && !busy) { Text(t("Öffnen", "Open"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onCancel, enabled = !busy) { Text(t("Abbrechen", "Cancel"), color = c.onSurface) } },
    )
}
