package dev.hiarni.gimbo.auth

import android.provider.Settings.Global
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import java.text.Collator
import androidx.compose.ui.layout.layout

/** [sec] baut die Karten einmal je Sekunde neu, [ms] malt nur die Ringe. */
@Stable
class Clock(start: Long = System.currentTimeMillis()) {
    var ms by mutableLongStateOf(start)
    var sec by mutableLongStateOf(start / 1000)
}

/** Nur solange die App zu sehen ist (auch im geteilten Bildschirm ohne Fokus) und nur mit Zeit-Codes. Bei abgeschalteten Animationen (Bedienungshilfen, Akkusparen) einmal je Sekunde. */
@Composable
fun rememberClock(active: Boolean): Clock {
    val clock = remember { Clock() }
    val owner = LocalLifecycleOwner.current
    val ctx = LocalContext.current
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val smooth = Global.getFloat(ctx.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
            while (true) {
                // Erst stellen, dann warten: nach der Rückkehr steht sonst kurz ein abgelaufener Code da
                val n = System.currentTimeMillis()
                clock.ms = n
                if (n / 1000 != clock.sec) clock.sec = n / 1000
                // 10 Bilder je Sekunde reichen für einen Ring, der sich in 30 s einmal dreht (unter 1 Pixel je Schritt)
                if (smooth) delay(100) else delay(1000 - System.currentTimeMillis() % 1000)
            }
        }
    }
    return clock
}

/** Kamera, Bild, Datei und Zwischenablage liegen in der Activity. */
class HomeActions(
    val copy: (Entry, String) -> Unit,
    val edit: (Entry) -> Unit,
    val add: (AddWay) -> Unit,
    val settings: () -> Unit,
    val reorder: () -> Unit,
    val snack: (String, String?, (() -> Unit)?) -> Unit,
    val install: () -> Unit = {},
)

enum class AddWay { Scan, Image, Manual, Import, Move }

/** Codes dürfen breiter stehen als andere Seiten: auf Tablets drei, vier Spalten. */
private val HOME = 1200.dp

fun ordered(list: List<Entry>, sort: Int): List<Entry> {
    val sorted = when (sort) {
        1 -> Collator.getInstance().let { c -> list.sortedWith(compareBy<Entry, String>(c) { it.title }.thenBy(c) { it.name }) } // Ö bei O, nicht hinter Z
        2 -> list.sortedWith(compareByDescending<Entry> { it.uses }.thenByDescending { it.lastUsed })
        else -> list
    }
    return sorted.filter { it.pinned } + sorted.filter { !it.pinned }
}

/** Vorhandene Gruppen, nach Alphabet. */
fun groupsOf(list: List<Entry>): List<String> = list.map { it.group.trim() }.filter { it.isNotEmpty() }.distinct().sortedWith(Collator.getInstance())

/** Reihenfolge aus „Anordnen“ auf den aktuellen Stand legen: was inzwischen dazukam oder sich änderte, bleibt. */
fun applyOrder(current: List<Entry>, order: List<Entry>): List<Entry> {
    val byId = current.associateBy { it.id }
    val sorted = order.mapNotNull { byId[it.id] }
    val ids = sorted.mapTo(HashSet()) { it.id }
    return sorted + current.filter { it.id !in ids }
}

/** Suche und Listenposition. Liegt außerhalb der Übersicht, damit beides nach dem Bearbeiten eines Kontos noch da ist. */
class HomeState {
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    val grid = LazyGridState()
    fun endSearch() { searching = false; query = "" }

    /** Stelle halten: sonst folgt die Liste dem obersten Konto, wenn es nach dem Umbenennen woanders einsortiert wird. */
    fun stay() = grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
}

/** Ob der gewählte Gruppenfilter eines der neu dazugekommenen Konten ausblendet. */
fun hiddenByGroup(before: List<Entry>, after: List<Entry>, group: String): Boolean {
    val old = before.mapTo(HashSet()) { it.id }
    return group.isNotEmpty() && after.any { it.id !in old && it.group.trim() != group }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(entries: List<Entry>, s: Settings, a: HomeActions, fixedClock: Clock? = null, state: HomeState = remember { HomeState() }) {
    val c = MaterialTheme.colorScheme
    val searching = state.searching
    val query = state.query
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(setOf<String>()) }
    val groups = remember(entries) { groupsOf(entries) }
    val group = s.group.takeIf { it in groups } ?: ""
    // „Häufig genutzt“: Kopieren zählt mit, aber die Karte springt nicht unter dem Finger weg. Neu sortiert beim nächsten Öffnen
    val order = remember(s.sort, entries.map { it.id to it.pinned }) { ordered(entries, s.sort) }
    val shown = remember(entries, s.sort, group, query) {
        (if (s.sort == 2) applyOrder(entries, order) else ordered(entries, s.sort)).filter { e ->
            // Die Suche gilt für alle Gruppen
            (group.isEmpty() || query.isNotBlank() || e.group.trim() == group) &&
                (query.isBlank() || listOf(e.issuer, e.name, e.group).any { it.contains(query.trim(), ignoreCase = true) })
        }
    }
    val clock = fixedClock ?: rememberClock(shown.any { !it.hotp })
    val low = isLow()
    BackHandler(adding || searching) { if (adding) adding = false else state.endSearch() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (searching) SearchBar(query, { state.query = it }, state::endSearch)
            else Header(t("Codes", "Codes"), max = HOME) {
                if (entries.isNotEmpty()) RoundAction(Ic.Search, t("Suchen", "Search")) { state.searching = true }
                Box {
                    RoundAction(Ic.Grid, t("Ansicht", "View")) { menu = true }
                    ViewMenu(menu, s, entries.size > 1, { menu = false }, a.reorder)
                }
                RoundAction(Ic.Settings, t("Einstellungen", "Settings"), onClick = a.settings)
                // Handy quer: „+“ oben statt schwebend, unten läge er auf den Codes der rechten Spalte
                if (low && entries.isNotEmpty()) RoundAction(Ic.Plus, t("Hinzufügen", "Add"), primary = true) { adding = true }
            }
            if (!searching) Box(Modifier.page(HOME)) { UpdateCard(Updater.state, a.install) }
            if (groups.isNotEmpty() && !searching) {
                LazyRow(Modifier.page(HOME), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Pill(t("Alle", "All"), group.isEmpty(), choice = true) { Vault.editSettings { it.copy(group = "") } } }
                    items(groups) { g -> Pill(g, g == group, choice = true) { Vault.editSettings { it.copy(group = g) } } }
                }
            }
            when {
                entries.isEmpty() -> Empty(a.add)
                shown.isEmpty() -> Text(
                    t("Nichts gefunden", "Nothing found"), color = c.onSurfaceVariant, fontSize = 14.sp,
                    modifier = Modifier.page(HOME).padding(24.dp),
                )
                else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    val side = sidePad(maxWidth, HOME)
                    val pad = PaddingValues(side, 0.dp, side, if (low) 24.dp else 110.dp)
                    // Liste und Kompakt werden auf breiten Bildschirmen mehrspaltig statt Karten über die volle Breite
                    val min = if (s.layout == 2) when (s.size) { 0 -> 140.dp; 2 -> 172.dp; else -> 160.dp }
                    else when (s.size) { 0 -> 300.dp; 2 -> 400.dp; else -> 340.dp }
                    LazyVerticalGrid(
                        GridCells.Adaptive(min), Modifier.fillMaxSize(), state = state.grid, contentPadding = pad,
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(if (s.layout == 1) 6.dp else 10.dp),
                    ) {
                        items(shown, key = { it.id }) { e ->
                            EntryCard(
                                e, s, clock, revealed = !s.hide || e.id in revealed, a = a,
                                onReveal = { revealed = revealed + e.id },
                            )
                        }
                    }
                }
            }
        }
        if (entries.isNotEmpty() && !low) Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(22.dp)) {
            Box(
                Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(c.primary).clickable(onClickLabel = t("Hinzufügen", "Add")) { adding = true },
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Plus, t("Hinzufügen", "Add"), tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        if (adding) AddSheet({ adding = false }) { adding = false; a.add(it) }
    }
}

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    // Zurück aus dem Editor läuft die Suche weiter, aber ohne dass die Tastatur wieder aufspringt
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    Row(Modifier.page(HOME).padding(16.dp, if (isLow()) 10.dp else 22.dp, 16.dp, if (isLow()) 8.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.outlineVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Search, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(t("Anbieter, Konto oder Gruppe", "Service, account or group"), color = c.onSurfaceVariant, fontSize = 15.sp)
                BasicTextField(
                    query, onQuery, singleLine = true, textStyle = TextStyle(color = c.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        RoundAction(Ic.Close, t("Suche schließen", "Close search"), onClick = onClose)
    }
}

@Composable
private fun ViewMenu(open: Boolean, s: Settings, canReorder: Boolean, onClose: () -> Unit, onReorder: () -> Unit) {
    val c = MaterialTheme.colorScheme
    DropdownMenu(open, onClose, shape = RoundedCornerShape(18.dp), containerColor = c.surface) {
        @Composable
        fun item(text: String, icon: ImageVector, on: Boolean, click: () -> Unit) = DropdownMenuItem(
            text = { Text(text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) },
            leadingIcon = { Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else c.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
            trailingIcon = { if (on) Icon(Ic.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
            onClick = click, modifier = Modifier.semantics { selected = on },
        )
        Text(t("Ansicht", "View").uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp, 6.dp))
        listOf(t("Liste", "List") to Ic.List, t("Kompakt", "Compact") to Ic.Drag, t("Kacheln", "Tiles") to Ic.Grid).forEachIndexed { i, (n, ic) ->
            item(n, ic, s.layout == i) { Vault.editSettings { it.copy(layout = i) }; onClose() }
        }
        HorizontalDivider(color = c.outlineVariant)
        Text(t("Größe", "Size").uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp, 6.dp))
        listOf(t("Klein", "Small") to 15.dp, t("Normal", "Normal") to 18.dp, t("Groß", "Large") to 22.dp).forEachIndexed { i, (n, d) ->
            DropdownMenuItem(
                text = { Text(n, fontWeight = if (s.size == i) FontWeight.SemiBold else FontWeight.Normal) },
                leadingIcon = { Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { Text("A", fontSize = d.value.sp, fontWeight = FontWeight.SemiBold, color = if (s.size == i) c.primary else c.onSurfaceVariant) } },
                trailingIcon = { if (s.size == i) Icon(Ic.Check, null, tint = c.primary, modifier = Modifier.size(18.dp)) },
                onClick = { Vault.editSettings { it.copy(size = i) }; onClose() }, modifier = Modifier.semantics { selected = s.size == i },
            )
        }
        HorizontalDivider(color = c.outlineVariant)
        Text(t("Sortieren", "Sort").uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp, 6.dp))
        listOf(t("Eigene Reihenfolge", "Own order"), t("A bis Z", "A to Z"), t("Häufig genutzt", "Most used")).forEachIndexed { i, n ->
            item(n, Ic.Sort, s.sort == i) { Vault.editSettings { it.copy(sort = i) }; onClose() }
        }
        if (canReorder) {
            HorizontalDivider(color = c.outlineVariant)
            item(t("Anordnen …", "Arrange …"), Ic.Drag, false) { onClose(); onReorder() }
        }
    }
}

@Composable
private fun Empty(add: (AddWay) -> Unit) = Centered({
    Orb(Ic.Shield, 64.dp)
    BigText(t("Noch keine Konten", "No accounts yet"), t("Scanne den QR-Code, den dir ein Dienst beim Einrichten der Zwei-Faktor-Anmeldung zeigt.", "Scan the QR code a service shows you when you set up two-factor sign-in."))
}) {
    AuthButton(t("QR-Code scannen", "Scan QR code")) { add(AddWay.Scan) }
    AuthButton(t("Von Hand eingeben", "Enter manually"), primary = false) { add(AddWay.Manual) }
    AuthButton(t("Sicherung oder Export laden", "Load backup or export"), primary = false) { add(AddWay.Import) }
    AuthButton(t("Von anderer App umziehen", "Move from another app"), primary = false) { add(AddWay.Move) }
}

@Composable
fun AddSheet(onDismiss: () -> Unit, onPick: (AddWay) -> Unit) {
    val c = MaterialTheme.colorScheme
    // Abdunkeln bis an den Rand, auch unter Statusleiste und Aussparung; unter dem Blatt dessen Farbe weiter
    val ins = SafeBars
    val dens = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val sheetMax = with(dens) { SHEET.toPx() }
    Box(
        Modifier.fillMaxSize().drawBehind {
            val l = ins.getLeft(dens, dir).toFloat(); val t = ins.getTop(dens).toFloat()
            val r = ins.getRight(dens, dir).toFloat(); val b = ins.getBottom(dens).toFloat()
            drawRect(Color.Black.copy(alpha = 0.4f), Offset(-l, -t), Size(size.width + l + r, size.height + t + b))
            val w = minOf(sheetMax, size.width)
            drawRect(c.background, Offset((size.width - w) / 2, size.height), Size(w, b))
        }.clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.widthIn(max = SHEET).fillMaxWidth().clip(RoundedCornerShape(28.dp, 28.dp, 0.dp, 0.dp)).background(c.background).clickable(enabled = false) {}
                .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp, 18.dp, 16.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(t("Konto hinzufügen", "Add account"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.onBackground, modifier = Modifier.padding(8.dp, 0.dp, 0.dp, 6.dp))
            for ((way, ic, title, sub) in listOf(
                Quad(AddWay.Scan, Ic.Qr, t("QR-Code scannen", "Scan QR code"), t("Mit der Kamera, auch Exporte aus Google Authenticator", "With the camera, also exports from Google Authenticator")),
                Quad(AddWay.Image, Ic.Image, t("QR-Code aus Bild", "QR code from image"), t("Bildschirmfoto oder Foto mit dem Code", "Screenshot or photo of the code")),
                Quad(AddWay.Manual, Ic.Keyboard, t("Von Hand eingeben", "Enter manually"), t("Mit dem Schlüssel, den der Dienst als Text zeigt", "With the key the service shows as text")),
                Quad(AddWay.Import, Ic.Restore, t("Sicherung oder Export laden", "Load backup or export"), t("Gimbo Auth, Aegis, 2FAS, Bitwarden, Ente, Proton", "Gimbo Auth, Aegis, 2FAS, Bitwarden, Ente, Proton")),
                Quad(AddWay.Move, Ic.Sort, t("Von anderer App umziehen", "Move from another app"), t("Anleitung für Google, Microsoft, Authy und weitere", "Guide for Google, Microsoft, Authy and more")),
            )) {
                Card(onClick = { onPick(way) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                            Icon(ic, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
                            Text(sub, fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Immer der ganze Code: wird es zu eng (8 Stellen, große Schrift), schrumpft er, statt nach der ersten Gruppe abzubrechen. */
@Composable
private fun CodeText(code: String, style: TextStyle, modifier: Modifier = Modifier) =
    Text(code, modifier, style = style, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, style.fontSize, 0.5.sp))

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryCard(e: Entry, s: Settings, clock: Clock, revealed: Boolean, a: HomeActions, onReveal: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val sec = clock.sec
    val step = if (e.hotp) e.counter else Otp.step(sec * 1000, e.period)
    val code = remember(e.secret, e.algo, e.digits, e.hotp, step) { Otp.code(e, sec * 1000) }
    val left = if (e.hotp) e.period else (e.period - sec % e.period).toInt()
    val ending = !e.hotp && left <= 5
    val next = if (ending && s.next && revealed) remember(e.secret, e.algo, e.digits, step) { Otp.code(e, sec * 1000, 1) } else null
    val shown = if (revealed) Otp.group(code) else Otp.group("•".repeat(e.digits))
    val tap = { if (revealed) a.copy(e, code) else onReveal() }
    val compact = s.layout == 1
    val tile = s.layout == 2
    val k = s.scale

    Box {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(if (compact) 18.dp else 24.dp)).background(c.surface)
                .border(1.dp, if (e.pinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else c.outlineVariant, RoundedCornerShape(if (compact) 18.dp else 24.dp))
                .combinedClickable(onClickLabel = if (revealed) t("Code kopieren", "Copy code") else t("Code zeigen", "Show code"), onLongClick = { menu = true }, onClick = tap)
                .padding((if (compact) 12 else 16).dp * k),
        ) {
            // Gleich breite Ziffern (tnum), damit der Code beim Wechsel nicht springt
            val codeStyle = TextStyle(
                fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, fontFeatureSettings = "tnum",
                fontSize = (if (compact) 22f else if (tile) 26f else 30f).sp * k, color = if (ending) Coral else c.onSurface,
            )
            if (tile) Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(e, 38.dp * k)
                    Spacer(Modifier.weight(1f))
                    Indicator(e, clock, left, a, k)
                }
                Spacer(Modifier.height(12.dp * k))
                Titles(e, s)
                Spacer(Modifier.height(6.dp * k))
                CodeText(shown, codeStyle)
                if (next != null) NextCode(next)
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(e, (if (compact) 34 else 46).dp * k)
                Spacer(Modifier.width((if (compact) 12 else 14).dp * k))
                Column(Modifier.weight(1f)) {
                    Titles(e, s, compact)
                    if (!compact) {
                        Spacer(Modifier.height(4.dp))
                        CodeText(shown, codeStyle)
                        if (next != null) NextCode(next)
                    }
                }
                if (compact) {
                    // Höchstens die Hälfte, sonst bliebe bei kleinem Handy oder großer Schrift vom Namen nur „…“
                    CodeText(shown, codeStyle, Modifier.padding(start = 8.dp).layout { m, cs ->
                        val p = m.measure(cs.copy(minWidth = 0, maxWidth = cs.maxWidth / 2))
                        layout(p.width, p.height) { p.place(0, 0) }
                    })
                }
                Spacer(Modifier.width(10.dp))
                Indicator(e, clock, left, a, k)
            }
        }
        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(18.dp), containerColor = c.surface) {
            DropdownMenuItem({ Text(t("Code kopieren", "Copy code")) }, { menu = false; a.copy(e, code) }, leadingIcon = { Icon(Ic.Copy, null, Modifier.size(20.dp)) })
            DropdownMenuItem({ Text(t("Bearbeiten", "Edit")) }, { menu = false; a.edit(e) }, leadingIcon = { Icon(Ic.Edit, null, Modifier.size(20.dp)) })
            DropdownMenuItem(
                { Text(if (e.pinned) t("Nicht mehr oben halten", "Unpin") else t("Oben halten", "Pin to top")) },
                { menu = false; Vault.update(Vault.entries.map { if (it.id == e.id) it.copy(pinned = !it.pinned) else it }) },
                leadingIcon = { Icon(Ic.Pin, null, Modifier.size(20.dp)) },
            )
            DropdownMenuItem({ Text(t("Löschen", "Delete"), color = Coral) }, { menu = false; askDelete = true }, leadingIcon = { Icon(Ic.Trash, null, Modifier.size(20.dp), tint = Coral) })
        }
    }
    if (askDelete) Confirm(
        t("„${e.title}“ löschen?", "Delete “${e.title}”?"),
        t("Ohne den Eintrag kannst du dich dort womöglich nicht mehr anmelden. Schalte die Zwei-Faktor-Anmeldung vorher beim Dienst ab.",
            "Without it you may no longer be able to sign in there. Turn off two-factor sign-in at the service first."),
        t("Löschen", "Delete"), {
            askDelete = false
            val at = Vault.entries.indexOfFirst { it.id == e.id }
            val old = Vault.entries.getOrNull(at) ?: e
            Vault.update(Vault.entries.filter { it.id != e.id })
            a.snack(t("Gelöscht", "Deleted"), t("Rückgängig", "Undo")) { Vault.undoDelete(old, at) }
        },
    ) { askDelete = false }
}

@Composable
private fun Titles(e: Entry, s: Settings, compact: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (e.pinned) {
            Icon(Ic.Pin, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(e.title, fontSize = (if (compact) 14f else 15f).sp * (1 + (s.scale - 1) / 2), fontWeight = FontWeight.SemiBold, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (s.showName && e.sub.isNotBlank()) Text(e.sub, fontSize = 12.sp * (1 + (s.scale - 1) / 2), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun NextCode(code: String) =
    Text(t("Danach ", "Next ") + Otp.group(code), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFeatureSettings = "tnum"))

@Composable
private fun Indicator(e: Entry, clock: Clock, left: Int, a: HomeActions, k: Float) {
    if (e.hotp) Box(
        Modifier.size(34.dp * k).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).clickable(onClickLabel = t("Nächster Code", "Next code")) {
            Vault.update(Vault.entries.map { if (it.id == e.id) it.copy(counter = it.counter + 1) else it })
            a.snack(t("Neuer Code", "New code"), null, null)
        },
        contentAlignment = Alignment.Center,
    ) { Icon(Ic.Refresh, t("Nächster Code", "Next code"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
    else TimerRing(e.period, { clock.ms }, 30.dp * k, left)
}

/** „Fertig“ speichert die Reihenfolge und stellt auf „Eigene Reihenfolge“. */
@Composable
fun ReorderScreen(entries: List<Entry>, onDone: (List<Entry>) -> Unit, onBack: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var list by remember { mutableStateOf(entries.filter { it.pinned } + entries.filter { !it.pinned }) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val state = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = sidePad(maxWidth, PAGE)
        Column(Modifier.fillMaxSize()) {
            Header(t("Anordnen", "Arrange"), onBack) { RoundAction(Ic.Check, t("Fertig", "Done")) { onDone(list) } }
            Text(
                t("Am Griff rechts ziehen. Oben gehaltene Konten bleiben immer oben.", "Drag by the handle on the right. Pinned accounts always stay on top."),
                fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.page().padding(24.dp, 0.dp, 24.dp, 10.dp),
            )
            // shortcut: kein automatisches Blättern beim Ziehen an den Rand, erst nötig bei sehr langen Listen
            LazyColumn(Modifier.weight(1f), state, PaddingValues(side, 0.dp, side, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { e ->
                    val dragging = e.id == dragId
                    Row(
                        Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer { translationY = if (dragging) offset else 0f; shadowElevation = if (dragging) 12f else 0f }
                            .fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, if (dragging) MaterialTheme.colorScheme.primary else c.outlineVariant, RoundedCornerShape(20.dp))
                            .padding(14.dp, 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(e, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (e.sub.isNotBlank()) Text(e.sub, fontSize = 12.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(
                            Modifier.size(44.dp).pointerInput(e.id) {
                                detectDragGestures(
                                    onDragStart = { dragId = e.id; offset = 0f },
                                    onDragEnd = { dragId = null; offset = 0f },
                                    onDragCancel = { dragId = null; offset = 0f },
                                ) { ch, d ->
                                    ch.consume()
                                    offset += d.y
                                    val info = state.layoutInfo.visibleItemsInfo
                                    val cur = info.firstOrNull { it.key == e.id } ?: return@detectDragGestures
                                    val mid = cur.offset + cur.size / 2 + offset
                                    val target = info.firstOrNull { it.key != e.id && mid.toInt() in it.offset until it.offset + it.size }
                                    if (target != null) {
                                        val from = list.indexOfFirst { it.id == e.id }
                                        // Die Liste hält sonst ihr oberstes Element fest und blättert beim Tausch mit ihm weg
                                        if (minOf(cur.index, target.index) == state.firstVisibleItemIndex) state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
                                        list = list.toMutableList().apply { add(target.index, removeAt(from)) }
                                        offset += cur.offset - target.offset
                                    }
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Ic.Drag, t("Ziehen", "Drag"), tint = c.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}
