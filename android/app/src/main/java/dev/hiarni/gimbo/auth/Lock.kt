package dev.hiarni.gimbo.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * BiometricPrompt braucht die Activity. [available]: sichere Biometrie für PIN/Passwort. [phone]: das Handy hat eine
 * Sperre; [phoneUnlock] öffnet damit, [phoneConfirm] fragt beim Einschalten einmal nach.
 */
class Bio(
    val available: Boolean,
    val enroll: ((Boolean) -> Unit) -> Unit,
    val unlock: () -> Unit,
    val phone: Boolean = false,
    val phoneUnlock: () -> Unit = {},
    val phoneConfirm: (() -> Unit) -> Unit = {},
)

/** [extra]: Knopf links unten (z. B. Fingerabdruck). */
@Composable
fun PinPad(pin: String, onPin: (String) -> Unit, onOk: () -> Unit, okEnabled: Boolean, max: Int = 12) {
    val c = MaterialTheme.colorScheme
    // Handy quer oder klein: vier Reihen à 72 dp passen nicht in die Höhe
    val low = isSmall()
    val key = if (low) 54.dp else 72.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pin.isEmpty()) Text(" ", fontSize = 12.sp)
            repeat(pin.length) { Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) }
        }
        Spacer(Modifier.height(if (low) 10.dp else 26.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "<", "0", "ok")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (low) 18.dp else 22.dp)) {
                row.forEach { k ->
                    val label = when (k) { "<" -> t("Löschen", "Delete"); "ok" -> t("Bestätigen", "Confirm"); else -> k }
                    val enabled = when (k) { "<" -> pin.isNotEmpty(); "ok" -> okEnabled; else -> pin.length < max }
                    Box(
                        Modifier.size(key).clip(CircleShape)
                            .background(if (k == "ok" && okEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else if (k.length == 1 && k[0].isDigit()) c.surface else Color.Transparent)
                            .clickable(enabled = enabled, onClickLabel = label) {
                                when (k) { "<" -> onPin(pin.dropLast(1)); "ok" -> onOk(); else -> onPin(pin + k) }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (k) {
                            "<" -> Icon(Ic.Backspace, label, tint = if (enabled) c.onSurface else c.onSurfaceVariant.copy(alpha = 0.3f), modifier = Modifier.size(24.dp))
                            "ok" -> Icon(Ic.Check, label, tint = if (enabled) MaterialTheme.colorScheme.primary else c.onSurfaceVariant.copy(alpha = 0.3f), modifier = Modifier.size(28.dp))
                            else -> Text(k, fontSize = if (low) 24.sp else 28.sp, fontWeight = FontWeight.Medium, color = c.onSurface)
                        }
                    }
                }
            }
            Spacer(Modifier.height(if (low) 6.dp else 12.dp))
        }
    }
}

@Composable
fun PhoneLockScreen(bio: Bio) {
    LaunchedEffect(Unit) { bio.phoneUnlock() }
    Centered({
        Orb(Ic.Lock, 56.dp)
        BigText("Gimbo Auth", t("Mit Fingerabdruck, Gesicht oder der Sperre deines Handys entsperren", "Unlock with fingerprint, face or your phone's lock"))
    }) { AuthButton(t("Entsperren", "Unlock"), onClick = bio.phoneUnlock) }
}

@Composable
fun LockScreen(bio: Bio, pinMode: Boolean = Vault.lock == Vault.Lock.Pin, bioOn: Boolean = Vault.bio, onBroken: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var left by remember { mutableLongStateOf(Vault.waitLeft()) }
    val wait = (left + 999) / 1000
    LaunchedEffect(wait > 0) { while (Vault.waitLeft() > 0) { left = Vault.waitLeft(); delay(500) }; left = 0 }
    LaunchedEffect(Unit) { if (bioOn && bio.available && Vault.waitLeft() == 0L) bio.unlock() }
    val tryIt: () -> Unit = {
        if (!busy && wait == 0L) {
            busy = true
            val secret = pin.toCharArray()
            scope.launch {
                val ok = Vault.openWithSecret(secret)
                secret.fill(' ')
                busy = false
                // App schon wieder weg (gleich nach OK gewischt): nicht im Hintergrund offen lassen
                if (ok == true && !owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) Vault.lock()
                if (ok == null) onBroken()
                else if (!ok) { wrong = true; pin = ""; left = Vault.waitLeft() }
            }
        }
    }
    val info: @Composable () -> Unit = {
        Orb(Ic.Lock, 56.dp)
        Spacer(Modifier.height(18.dp))
        Text("Gimbo Auth", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                wait > 0 -> t("Zu viele Versuche. Noch ${fmtWait(wait)} warten.", "Too many attempts. Wait ${fmtWait(wait)}.")
                wrong -> t("Stimmt nicht. Noch einmal.", "That's not it. Try again.")
                pinMode -> t("PIN eingeben", "Enter PIN")
                else -> t("Passwort eingeben", "Enter password")
            },
            fontSize = 14.sp, color = if (wrong || wait > 0) Coral else c.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
    val input: @Composable () -> Unit = {
        if (busy) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        else if (pinMode) PinPad(pin, { pin = it; wrong = false }, tryIt, pin.length >= 4 && wait == 0L)
        else Column(Modifier.widthIn(max = SHEET).padding(horizontal = 24.dp)) {
            Field(
                pin, { pin = it; wrong = false }, t("Passwort", "Password"), secret = true,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), onDone = { if (pin.isNotEmpty()) tryIt() },
            )
            Spacer(Modifier.height(12.dp))
            AuthButton(t("Entsperren", "Unlock"), enabled = pin.isNotEmpty() && wait == 0L, onClick = tryIt)
        }
    }
    val bioLink: @Composable () -> Unit = {
        if (bioOn && bio.available) Row(
            Modifier.clip(CircleShape).clickable(enabled = wait == 0L) { bio.unlock() }.padding(16.dp, 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Key, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(t("Mit Fingerabdruck entsperren", "Unlock with fingerprint"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
    // Handy quer: Tastenfeld rechts neben den Text, untereinander wäre es unten abgeschnitten
    if (isSide()) Row(Modifier.fillMaxSize().imePadding().page(1000.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        CenteredScroll(Modifier.weight(1f)) {
            info()
            Spacer(Modifier.height(14.dp))
            bioLink()
        }
        CenteredScroll(Modifier.weight(1f)) { input() }
    } else FillScroll(Modifier.fillMaxSize().imePadding()) {
        Spacer(Modifier.weight(0.6f))
        info()
        Spacer(Modifier.height(26.dp))
        input()
        Spacer(Modifier.weight(0.4f))
        bioLink()
        Spacer(Modifier.height(28.dp))
    }
}

fun fmtWait(s: Long) = if (s >= 60) "%d:%02d min".format(s / 60, s % 60) else "$s s"

/** Zweimal eingeben; [onDone] bekommt das Geheimnis, das danach überschrieben wird. */
@Composable
fun SetSecretScreen(type: Vault.Lock, onDone: (CharArray) -> Unit, onBack: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var first by remember { mutableStateOf<String?>(null) }
    var value by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }
    val pinMode = type == Vault.Lock.Pin
    val minLen = if (pinMode) 4 else 6
    val submit = {
        if (first == null) { first = value; value = ""; mismatch = false }
        else if (first == value) onDone(value.toCharArray())
        else { mismatch = true; first = null; value = "" }
    }
    val hint: @Composable () -> Unit = {
        Text(
            when {
                mismatch -> t("Die beiden Eingaben waren verschieden. Bitte neu.", "The two entries did not match. Please start over.")
                first == null -> if (pinMode) t("Mindestens 4 Ziffern, 6 oder mehr sind sicherer.", "At least 4 digits, 6 or more are safer.")
                else t("Mindestens 6 Zeichen.", "At least 6 characters.")
                else -> t("Zur Bestätigung noch einmal.", "Once more to confirm.")
            },
            fontSize = 14.sp, color = if (mismatch) Coral else c.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            t("Ohne PIN/Passwort kommt niemand an die Codes, auch du nicht: Lege darum auch eine Sicherung an.",
                "Without the PIN/password nobody can reach the codes, not even you: so also create a backup."),
            fontSize = 12.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
    val input: @Composable () -> Unit = {
        if (pinMode) PinPad(value, { value = it; mismatch = false }, submit, value.length >= minLen)
        else Column(Modifier.widthIn(max = SHEET)) {
            Field(value, { value = it; mismatch = false }, if (first == null) t("Passwort", "Password") else t("Passwort wiederholen", "Repeat password"),
                secret = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
            Spacer(Modifier.height(12.dp))
            AuthButton(if (first == null) t("Weiter", "Next") else t("Festlegen", "Set"), enabled = value.length >= minLen, onClick = submit)
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Header(if (pinMode) t("PIN festlegen", "Set PIN") else t("Passwort festlegen", "Set password"), onBack)
        if (isSide()) Row(Modifier.weight(1f).page(1000.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            CenteredScroll(Modifier.weight(1f)) { hint() }
            Spacer(Modifier.width(32.dp))
            CenteredScroll(Modifier.weight(1f)) { input() }
        } else Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.widthIn(max = SHEET), horizontalAlignment = Alignment.CenterHorizontally) { hint() }
            Spacer(Modifier.height(if (isSmall()) 14.dp else 30.dp))
            input()
        }
    }
}

/** [onChoose]: Art der Sperre (None = ohne). */
@Composable
fun WelcomeScreen(phone: Boolean = true, onChoose: (Vault.Lock) -> Unit) = Centered({
    val c = MaterialTheme.colorScheme
    // Klein: lieber gleich den ersten Knopf zeigen als das Zeichen
    if (!isSmall()) Orb(Ic.Shield, 64.dp)
    BigText(t("Willkommen bei Gimbo Auth", "Welcome to Gimbo Auth"), t("Deine Zwei-Faktor-Codes, verschlüsselt auf diesem Handy.", "Your two-factor codes, encrypted on this phone."))
    Spacer(Modifier.height(18.dp))
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((ic, s) in listOf(
                Ic.Lock to t("AES-256 verschlüsselt, Schlüssel im Sicherheitschip des Handys", "AES-256 encrypted, key in the phone's security chip"),
                Ic.Cloud to t("Deine Codes gehen nie ins Netz, nichts verlässt das Handy ohne dich", "Your codes never go online, nothing leaves the phone without you"),
                Ic.Backup to t("Sicherung als verschlüsselte Datei, lokal oder in deine Cloud", "Backup as an encrypted file, local or to your cloud"),
            )) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ic, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(s, fontSize = 13.sp, color = c.onSurface)
            }
        }
    }
}) {
    AuthButton(t("Mit PIN schützen", "Protect with PIN")) { onChoose(Vault.Lock.Pin) }
    // Geht nur, wenn das Handy eine Sperre hat
    if (phone) AuthButton(t("Mit Fingerabdruck oder Gesicht", "With fingerprint or face"), primary = false) { onChoose(Vault.Lock.Device) }
    AuthButton(t("Mit Passwort schützen", "Protect with password"), primary = false) { onChoose(Vault.Lock.Password) }
    AuthButton(t("Ohne Sperre", "No lock"), primary = false) { onChoose(Vault.Lock.None) }
}

@Composable
fun BioOfferScreen(bio: Bio, onDone: () -> Unit) = Centered({
    Orb(Ic.Key, 64.dp)
    BigText(t("Mit Fingerabdruck entsperren?", "Unlock with fingerprint?"), t("Schneller als die PIN (auch mit sicherer Gesichtserkennung, wo das Handy sie hat). Die PIN bleibt als Ersatz, und neue Fingerabdrücke am Handy schalten es aus Sicherheitsgründen ab.", "Faster than the PIN (also with secure face unlock where the phone has it). The PIN stays as a fallback, and new fingerprints on the phone switch it off for safety."))
}) {
    AuthButton(t("Einschalten", "Turn on")) { bio.enroll { onDone() } }
    AuthButton(t("Später", "Later"), primary = false, onClick = onDone)
}

/** Tresor unlesbar (z. B. Schlüsselspeicher zurückgesetzt): nichts überschreiben ohne Rückfrage. */
@Composable
fun BrokenScreen(onRetry: () -> Unit, onReset: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Centered({
        Orb(Ic.Info, 56.dp)
        BigText(
            t("Tresor nicht lesbar", "Vault can't be read"),
            t("Oft hilft ein neuer Versuch oder ein Neustart des Handys. Passt der Schlüssel im Sicherheitschip nicht mehr (z. B. nach einem Zurücksetzen), beginne neu und lade deine Sicherung.",
                "Often another try or restarting the phone helps. If the key in the security chip no longer matches (e.g. after a reset), start over and load your backup."),
        )
    }) {
        AuthButton(t("Erneut versuchen", "Try again"), onClick = onRetry)
        AuthButton(t("Neu beginnen", "Start over"), primary = false) { ask = true }
    }
    if (ask) Confirm(
        t("Neu beginnen?", "Start over?"),
        t("Der alte, unlesbare Tresor wird ersetzt. Lade danach deine Sicherung.", "The old unreadable vault gets replaced. Load your backup afterwards."),
        t("Neu beginnen", "Start over"), { ask = false; onReset() },
    ) { ask = false }
}
