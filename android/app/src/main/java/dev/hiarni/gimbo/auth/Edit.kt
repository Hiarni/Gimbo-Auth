package dev.hiarni.gimbo.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.BreakIterator

/** Feld im Auth-Look (runde Ecken, Lila beim Tippen). */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, error: String? = null,
    secret: Boolean = false, keyboard: KeyboardOptions = KeyboardOptions.Default, mono: Boolean = false,
    trailing: (@Composable () -> Unit)? = null, onDone: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = error != null,
        supportingText = error?.let { { Text(it) } }, keyboardOptions = keyboard, trailingIcon = trailing,
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary, focusedLabelColor = MaterialTheme.colorScheme.primary, cursorColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = c.outlineVariant, unfocusedContainerColor = c.surface, focusedContainerColor = c.surface,
        ),
    )
}

/** Die ersten [n] sichtbaren Zeichen (Emoji mit Hautfarbe oder Flaggen zählen als eins). */
fun graphemes(s: String, n: Int): String {
    val bi = BreakIterator.getCharacterInstance().apply { setText(s) }
    var end = 0
    repeat(n) { val e = bi.next(); if (e == BreakIterator.DONE) return s; end = e }
    return s.substring(0, end)
}

/**
 * Eintrag anlegen oder bearbeiten. Oben eine Vorschau mit dem echten Code, darunter Name, Schlüssel, Gruppe,
 * Aussehen (Farbe, Symbol, Emoji, eigenes Bild) und aufklappbar die technischen Werte.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditScreen(
    start: Entry?, fresh: Boolean, groups: List<String>, pickImage: ((String) -> Unit) -> Unit,
    onSave: (Entry) -> Unit, onDelete: () -> Unit, onBack: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var issuer by remember { mutableStateOf(start?.issuer ?: "") }
    var name by remember { mutableStateOf(start?.name ?: "") }
    var secret by remember { mutableStateOf(start?.secret ?: "") }
    var showSecret by remember { mutableStateOf(fresh) }
    var group by remember { mutableStateOf(start?.group ?: "") }
    var color by remember { mutableStateOf(start?.color ?: -1) }
    var icon by remember { mutableStateOf(start?.icon ?: "") }
    var text by remember { mutableStateOf(if (start?.icon?.startsWith("t:") == true) start.icon.substring(2) else "") }
    var hotp by remember { mutableStateOf(start?.hotp ?: false) }
    var algo by remember { mutableStateOf(start?.algo ?: "SHA1") }
    var digits by remember { mutableStateOf(start?.digits ?: 6) }
    var period by remember { mutableStateOf((start?.period ?: 30).toString()) }
    var counter by remember { mutableStateOf((start?.counter ?: 0).toString()) }
    var more by remember { mutableStateOf(start != null && (start.hotp || start.algo != "SHA1" || start.digits != 6 || start.period != 30)) }
    var tried by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    val secretOk = Base32.valid(secret)
    val periodOk = period.toIntOrNull()?.let { it in 1..3600 } == true
    val counterOk = counter.toLongOrNull()?.let { it >= 0 } == true
    val titleOk = issuer.isNotBlank() || name.isNotBlank()
    val ok = secretOk && titleOk && (if (hotp) counterOk else periodOk)
    // Die Vorschau läuft mit: Dienste verlangen beim Einrichten oft gleich den aktuellen Code
    val clock = rememberClock(secretOk && !hotp)
    val draft = Entry(
        id = start?.id ?: java.util.UUID.randomUUID().toString(), issuer = issuer.trim(), name = name.trim(),
        secret = if (secretOk) Base32.clean(secret) else "AAAAAAAA", hotp = hotp, algo = algo, digits = digits,
        period = period.toIntOrNull()?.coerceIn(1, 3600) ?: 30, counter = counter.toLongOrNull()?.coerceAtLeast(0) ?: 0,
        group = group.trim(), color = color, icon = icon, pinned = start?.pinned ?: false, uses = start?.uses ?: 0, lastUsed = start?.lastUsed ?: 0,
    )

    Column(Modifier.fillMaxSize()) {
        Header(if (fresh) t("Neues Konto", "New account") else t("Bearbeiten", "Edit"), onBack) {
            if (!fresh) RoundAction(Ic.Trash, t("Löschen", "Delete")) { askDelete = true }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(16.dp, 0.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Vorschau, wie die Karte in der Übersicht aussehen wird
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(draft, 54.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(draft.title.takeIf { titleOk } ?: t("Anbieter", "Service"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
                        if (draft.sub.isNotBlank()) Text(draft.sub, fontSize = 12.sp, color = c.onSurfaceVariant)
                        Text(
                            if (secretOk) Otp.group(Otp.code(draft, clock.sec * 1000)) else Otp.group("•".repeat(digits)),
                            style = TextStyle(fontFeatureSettings = "tnum"), letterSpacing = 1.5.sp, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = if (secretOk) c.onSurface else c.onSurfaceVariant,
                        )
                    }
                }
            }
            Field(issuer, { issuer = it }, t("Anbieter (z. B. GitHub)", "Service (e.g. GitHub)"), keyboard = KeyboardOptions(KeyboardCapitalization.Words),
                error = if (tried && !titleOk) t("Anbieter oder Konto angeben", "Enter a service or account") else null)
            Field(name, { name = it }, t("Konto (z. B. E-Mail)", "Account (e.g. email)"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Email))
            Field(
                secret, { secret = it }, t("Schlüssel", "Key"), mono = true, secret = !showSecret,
                keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                error = if ((tried || secret.length > 3) && !secretOk) t("Kein gültiger Schlüssel (Buchstaben A–Z und Ziffern 2–7)", "Not a valid key (letters A–Z and digits 2–7)") else null,
                trailing = { Icon(Ic.Eye, t("Zeigen", "Show"), Modifier.clickable { showSecret = !showSecret }.padding(8.dp), tint = if (showSecret) MaterialTheme.colorScheme.primary else c.onSurfaceVariant) },
            )
            Field(group, { group = it }, t("Gruppe (optional, z. B. Arbeit)", "Group (optional, e.g. Work)"), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
            if (groups.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.forEach { g -> Pill(g, g == group.trim()) { group = if (g == group.trim()) "" else g } }
            }

            Label(t("Farbe", "Color"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatch(null, color == -1) { color = -1 }
                PALETTE.forEachIndexed { i, col -> Swatch(col, color == i) { color = i } }
            }

            Label(t("Symbol", "Icon"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IconChoice(icon == "", t("Buchstabe", "Letter"), { icon = ""; text = "" }) {
                    Text(draft.title.take(1).uppercase().ifBlank { "A" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                IconChoice(icon.startsWith("i:"), t("Eigenes Bild", "Own picture"), { pickImage { b64 -> icon = "i:$b64"; text = "" } }) {
                    Icon(Ic.Image, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Ic.glyphs.forEach { (key, vec) ->
                    IconChoice(icon == "g:$key", key, { icon = "g:$key"; text = "" }) { Icon(vec, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
            }
            Field(
                text, { v -> text = graphemes(v.trim(), 2); icon = if (text.isEmpty()) (if (icon.startsWith("t:")) "" else icon) else "t:$text" },
                t("Oder Emoji / bis zu 2 Zeichen", "Or emoji / up to 2 characters"),
            )

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { more = !more }.padding(8.dp, 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("Erweitert", "Advanced"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface, modifier = Modifier.weight(1f))
                Text(if (more) "−" else "+", fontSize = 20.sp, color = c.onSurfaceVariant)
            }
            if (more) {
                Text(t("Nur ändern, wenn der Dienst es ausdrücklich verlangt.", "Only change if the service explicitly asks for it."), fontSize = 12.sp, color = c.onSurfaceVariant)
                Label(t("Art", "Type"))
                Choice(listOf(t("Zeit (TOTP)", "Time (TOTP)"), t("Zähler (HOTP)", "Counter (HOTP)")), if (hotp) 1 else 0) { hotp = it == 1 }
                Label(t("Verfahren", "Algorithm"))
                Choice(ALGOS.map { it.replace("SHA", "SHA-") }, ALGOS.indexOf(algo)) { algo = ALGOS[it] }
                Label(t("Stellen", "Digits"))
                Choice(listOf("6", "7", "8"), listOf(6, 7, 8).indexOf(digits)) { digits = it + 6 }
                if (hotp) Field(counter, { counter = it.filter(Char::isDigit) }, t("Zähler", "Counter"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                else Field(period, { period = it.filter(Char::isDigit).take(4) }, t("Gültig für (Sekunden)", "Valid for (seconds)"),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number), error = if (!periodOk) "1–3600" else null)
            }
        }
        Column(Modifier.padding(20.dp, 8.dp, 20.dp, 20.dp)) {
            AuthButton(if (fresh) t("Hinzufügen", "Add") else t("Speichern", "Save")) {
                tried = true
                if (ok) onSave(draft)
            }
        }
    }
    if (askDelete) Confirm(
        t("„${draft.title}“ löschen?", "Delete “${draft.title}”?"),
        t("Ohne den Eintrag kannst du dich dort womöglich nicht mehr anmelden. Schalte die Zwei-Faktor-Anmeldung vorher beim Dienst ab.",
            "Without it you may no longer be able to sign in there. Turn off two-factor sign-in at the service first."),
        t("Löschen", "Delete"), { askDelete = false; onDelete() },
    ) { askDelete = false }
}

@Composable
private fun Label(s: String) = Text(s, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Swatch(col: Color?, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(col ?: c.outlineVariant)
            .border(if (on) 3.dp else 0.dp, if (on) c.onSurface else Color.Transparent, CircleShape)
            .clickable(onClickLabel = if (col == null) t("Automatisch", "Automatic") else null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (col == null) Text("A", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
        else if (on) Icon(Ic.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun IconChoice(on: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (on) c.primary else c.onSurfaceVariant.copy(alpha = 0.55f))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

