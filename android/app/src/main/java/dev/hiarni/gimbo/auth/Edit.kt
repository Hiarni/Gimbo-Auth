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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.BreakIterator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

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

/** Emoji mit Hautfarbe oder Flaggen zählen als ein Zeichen. */
/** Erstes Zeichen für das Symbol, auch ein ganzes Emoji. */
fun initial(title: String) = graphemes(title.trim(), 1).uppercase()

fun graphemes(s: String, n: Int): String {
    val bi = BreakIterator.getCharacterInstance().apply { setText(s) }
    var end = 0
    repeat(n) { val e = bi.next(); if (e == BreakIterator.DONE) return s; end = e }
    return s.substring(0, end)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditScreen(
    start: Entry?, fresh: Boolean, groups: List<String>, pickImage: ((String) -> Unit) -> Unit,
    onSave: (Entry) -> Unit, onDelete: () -> Unit,
    /** Nur für die README-Bilder: so weit heruntergescrollt starten (Pixel). */
    startScroll: Int = 0,
    onBack: () -> Unit,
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
    var picking by remember { mutableStateOf(false) }

    val secretOk = Base32.valid(secret)
    val periodOk = period.toIntOrNull()?.let { it in 1..3600 } == true
    val counterOk = counter.toLongOrNull()?.let { it >= 0 } == true
    val titleOk = issuer.isNotBlank() || name.isNotBlank()
    val ok = secretOk && titleOk && (if (hotp) counterOk else periodOk)
    // Dienste verlangen beim Einrichten oft gleich den aktuellen Code
    val clock = rememberClock(secretOk && !hotp)
    val draft = Entry(
        id = start?.id ?: java.util.UUID.randomUUID().toString(), issuer = issuer.trim(), name = name.trim(),
        secret = if (secretOk) Base32.clean(secret) else "AAAAAAAA", hotp = hotp, algo = algo, digits = digits,
        period = period.toIntOrNull()?.coerceIn(1, 3600) ?: 30, counter = counter.toLongOrNull()?.coerceAtLeast(0) ?: 0,
        group = group.trim(), color = color, icon = icon, pinned = start?.pinned ?: false, uses = start?.uses ?: 0, lastUsed = start?.lastUsed ?: 0,
    )

    val save = {
        tried = true
        if (hotp && !counterOk || !hotp && !periodOk) more = true // der Fehler steht unter „Erweitert“
        if (ok) onSave(draft)
    }
    // Handy quer: Speichern oben in der Kopfzeile, die Leiste unten nähme ein Viertel der Höhe
    val low = isLow()
    Column(Modifier.fillMaxSize()) {
        Header(if (fresh) t("Neues Konto", "New account") else t("Bearbeiten", "Edit"), onBack) {
            if (!fresh) RoundAction(Ic.Trash, t("Löschen", "Delete")) { askDelete = true }
            if (low) RoundAction(Ic.Check, if (fresh) t("Hinzufügen", "Add") else t("Speichern", "Save"), onClick = save)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(startScroll)).imePadding().page().padding(16.dp, 0.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                groups.forEach { g -> Pill(g, g == group.trim(), choice = true) { group = if (g == group.trim()) "" else g } }
            }

            Label(t("Farbe", "Color"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatch(null, t("Automatisch", "Automatic"), color == -1) { color = -1 }
                PALETTE.forEachIndexed { i, col -> Swatch(col, t("Farbe ${i + 1}", "Color ${i + 1}"), color == i) { color = i } }
            }

            Label(t("Symbol", "Icon"))
            Row(Modifier.fillMaxWidth()) {
                val auto = rememberLogo(remember(issuer) { Brands.match(issuer)?.slug })
                Labeled(t("Automatisch", "Automatic")) {
                    IconChoice(icon == "", t("Automatisch", "Automatic"), { icon = ""; text = "" }) {
                        if (auto != null) Icon(auto, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        else Text("A", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Labeled(t("Buchstabe", "Letter")) {
                    IconChoice(icon == "l:", t("Buchstabe", "Letter"), { icon = "l:"; text = "" }) {
                        Text(initial(draft.title).ifBlank { "A" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                }
                val chosen = rememberLogo(if (icon.startsWith("b:")) icon.substring(2) else null)
                Labeled(t("Logo", "Logo")) {
                    IconChoice(icon.startsWith("b:"), t("Logo wählen", "Choose logo"), { picking = true }) {
                        Icon(chosen ?: Ic.Search, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Labeled(t("Bild-Datei", "Image file")) {
                    IconChoice(icon.startsWith("i:"), t("Eigenes Bild aus einer Datei", "Own picture from a file"), { pickImage { b64 -> icon = "i:$b64"; text = "" } }) {
                        Icon(Ic.Image, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                if (hotp) Field(counter, { counter = it.filter(Char::isDigit) }, t("Zähler", "Counter"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number), error = if (!counterOk) t("Zahl ab 0", "Number from 0") else null)
                else Field(period, { period = it.filter(Char::isDigit).take(4) }, t("Gültig für (Sekunden)", "Valid for (seconds)"),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number), error = if (!periodOk) "1–3600" else null)
            }
        }
        if (!low) Column(Modifier.page().padding(20.dp, 8.dp, 20.dp, 20.dp)) {
            AuthButton(if (fresh) t("Hinzufügen", "Add") else t("Speichern", "Save"), onClick = save)
        }
    }
    if (picking) LogoPicker(
        issuer, { slug -> icon = "b:$slug"; text = ""; picking = false }, { b64 -> icon = "i:$b64"; text = ""; picking = false },
        onFile = { picking = false; pickImage { b64 -> icon = "i:$b64"; text = "" } },
    ) { picking = false }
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
private fun Swatch(col: Color?, label: String, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(col ?: c.outlineVariant)
            .border(if (on) 3.dp else 0.dp, if (on) c.onSurface else Color.Transparent, CircleShape)
            .selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label },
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
            .selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RowScope.Labeled(caption: String, content: @Composable () -> Unit) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        Spacer(Modifier.height(4.dp))
        Text(caption, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LogoPicker(issuer: String, onPick: (String) -> Unit, onPicture: (String) -> Unit, onFile: () -> Unit, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var q by remember { mutableStateOf(issuer.trim()) }
    val found = remember(q) { Brands.search(q) }
    var site by remember { mutableStateOf(WebIcon.guess(issuer) ?: "") }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog(onClose, FieldDialog) {
        Column(Modifier.fieldDialog().fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surface).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(t("Logo wählen", "Choose logo"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.onSurface)
            Spacer(Modifier.height(12.dp))
            Field(q, { q = it }, t("Suchen (z. B. GitHub)", "Search (e.g. GitHub)"))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(if (isLow()) 150.dp else 230.dp)) {
                if (found.isEmpty()) Text(
                    if (q.isBlank()) t("Namen eingeben", "Type a name")
                    else t("Kein Logo gefunden. Ein eigenes Bild geht immer.", "No logo found. Your own picture always works."),
                    fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.align(Alignment.Center),
                ) else LazyVerticalGrid(GridCells.Adaptive(76.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(found, key = { it.slug }) { b ->
                        Column(
                            Modifier.clip(RoundedCornerShape(14.dp)).clickable { onPick(b.slug) }.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val bg = Color(b.color)
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(bg)
                                    .then(if (bg.luminance() > 0.85f) Modifier.border(1.dp, c.outlineVariant, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) { rememberLogo(b.slug)?.let { Icon(it, null, tint = onTint(bg), modifier = Modifier.size(23.dp)) } }
                            Spacer(Modifier.height(4.dp))
                            Text(b.title, fontSize = 11.sp, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            // Nicht dabei (z. B. Microsoft, die eigene Bank): Symbol direkt von der Website des Dienstes
            Spacer(Modifier.height(10.dp))
            Text(t("Nicht dabei? Von der Website laden", "Not there? Load from the website"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(site, { site = it; failed = false }, t("Adresse, z. B. microsoft.com", "Address, e.g. microsoft.com"), Modifier.weight(1f),
                    error = if (failed) t("Kein Symbol gefunden", "No icon found") else null,
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Spacer(Modifier.width(10.dp))
                if (loading) CircularProgressIndicator(Modifier.size(28.dp), color = c.primary, strokeWidth = 3.dp)
                else TextButton({
                    val d = WebIcon.clean(site)
                    if (d == null) failed = true else {
                        loading = true
                        scope.launch {
                            val b64 = withContext(Dispatchers.IO) { runCatching { WebIcon.fetch(d)?.toIcon() }.getOrNull() }
                            loading = false
                            if (b64 != null) onPicture(b64) else failed = true
                        }
                    }
                }, enabled = site.isNotBlank()) { Text(t("Laden", "Load"), color = c.primary, fontWeight = FontWeight.SemiBold) }
            }
            Text(t("Lädt das Symbol einmal direkt von dieser Website, nur sie erfährt davon.", "Loads the icon once straight from that website; only that site learns about it."),
                fontSize = 11.sp, color = c.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(c.primaryContainer)
                    .clickable(onClick = onFile).padding(14.dp, 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.Image, null, tint = c.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Eigenes Bild aus einer Datei", "Own picture from a file"), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.primary)
                    Text("PNG, JPG, WebP, ICO, GIF", fontSize = 11.sp, color = c.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Logos: Simple Icons (CC0)", "Logos: Simple Icons (CC0)"), fontSize = 11.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClose) { Text(t("Schließen", "Close"), color = c.primary, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
