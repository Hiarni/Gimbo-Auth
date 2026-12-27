package dev.hiarni.gimbo.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import androidx.compose.runtime.saveable.rememberSaveable

private sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data object Reorder : Screen
    data object Scan : Screen
    data class Edit(val entry: Entry?, val fresh: Boolean) : Screen
    data class SetLock(val type: Vault.Lock, val setup: Boolean) : Screen
    data object BioOffer : Screen
    data object Licenses : Screen
    data object Move : Screen
    data class Guide(val app: MoveApp) : Screen
}

private class Snack(val text: String, val action: String?, val run: (() -> Unit)?)

/**
 * Wie lange die App weg war. Prozessweit, nicht je Fenster: der offene Tresor überlebt das Fenster auch (Zurück-Taste bis
 * Android 11). Zeiten in elapsedRealtime, damit Zurückstellen der Uhr nichts nützt.
 */
object Away {
    private var at = 0L
    private var open = false
    private var grace = 0L

    /** [grace]: Aufschub, z. B. für eine Dateiauswahl. Hier gemerkt, damit ihn auch ein neu gebautes Fenster kennt. */
    fun left(now: Long, unlocked: Boolean, grace: Long = 0) { at = now; open = unlocked; this.grace = grace }

    /** Nur sperren, was beim Weggehen offen war: die Handy-PIN-Bestätigung (Android 10) kann vor onStart ankommen. */
    fun back(now: Long, limitMs: Long): Boolean = (at > 0 && open && now - at >= maxOf(limitMs, grace)).also { at = 0 }
}

class MainActivity : FragmentActivity() {
    /** Eigene Auswahl (Bild, Datei, Einstellungen) geöffnet: dann nicht sofort sperren, höchstens nach 5 Minuten. */
    var expectReturn = false
    /** Beim Bearbeiten (Schlüssel aus dem Browser holen) ebenfalls höchstens 5 Minuten Aufschub, damit Eingaben bleiben. */
    private var editing = false
    private val resumed = mutableIntStateOf(0)
    private var snackSink: (String) -> Unit = {}
    /** Einrichtungs-Link (otpauth://) aus Browser oder anderer App, wartet auf den offenen Tresor. */
    private val link = mutableStateOf<String?>(null)

    // Ein BiometricPrompt je Activity, früh angelegt (später geht es nicht mehr)
    private lateinit var prompt: BiometricPrompt
    private var onCipher: ((Cipher) -> Unit)? = null
    private var onPlain: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        clipWindow = java.lang.ref.WeakReference(this)
        Vault.init(this)
        Vault.appContext = applicationContext
        val assets = applicationContext.assets
        Brands.opener = { assets.open("brands/$it") }
        Thread { Brands.preload() }.apply { priority = Thread.MIN_PRIORITY }.start() // Logo-Liste vorab, ohne die Oberfläche aufzuhalten
        // Schutz gegen Overlays, die Tipps auf die Ziffern umlenken (Tapjacking)
        window.decorView.filterTouchesWhenObscured = true
        secure(!Vault.settings.shots)
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val plain = onPlain
                onPlain = null
                // Ab Android 10 ist die Abfrage ein System-Dialog ohne onStop/onStart: Aufschub der Sperre hier beenden
                expectReturn = false
                if (plain != null) { onCipher = null; plain(); return }
                result.cryptoObject?.cipher?.let { c -> onCipher?.invoke(c) }
                onCipher = null
            }

            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                onCipher = null
                onPlain = null
                expectReturn = false
                if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_CANCELED) snackSink(msg.toString())
            }
        })
        if (savedInstanceState == null) takeLink(intent)
        setContent {
            val theme = Vault.settings.theme
            val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            // Statusleisten-Symbole passend zum gewählten Design
            LaunchedEffect(dark) {
                val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(bar, bar)
            }
            AuthTheme(theme) { App(resumed.intValue) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLink(intent)
    }

    /** Aus der App-Übersicht neu gestartet, schickt Android den alten Link noch einmal: nicht wieder anbieten. */
    private fun takeLink(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW || i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        link.value = i.dataString
        intent = Intent(Intent.ACTION_MAIN) // den Schlüssel nicht länger als nötig im Fenster halten
    }

    fun secure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        if (Away.back(android.os.SystemClock.elapsedRealtime(), Vault.settings.autoLock * 1000L)) Vault.lock()
        expectReturn = false
    }

    override fun onResume() {
        super.onResume()
        // Durchsichtige Auswahl (Foto-Auswahl ab Android 13) löst kein onStop/onStart aus: hier zurücksetzen
        expectReturn = false
        resumed.intValue++
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        Away.left(android.os.SystemClock.elapsedRealtime(), Vault.unlocked, if (expectReturn || editing) 300_000 else 0)
        if (!expectReturn && !editing && Vault.settings.autoLock == 0) Vault.lock()
    }

    val bioAvailable get() = BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    val phoneSecure get() = getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Hat das Handy gar keine Sperre mehr, gibt es nichts zu prüfen: dann direkt weiter. */
    fun authenticatePhone(title: String, ok: () -> Unit) {
        if (!phoneSecure) { expectReturn = false; ok(); return }
        onCipher = null
        onPlain = ok
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Gimbo Auth")
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).setConfirmationRequired(false).build(),
        )
    }

    fun authenticate(cipher: Cipher, title: String, ok: (Cipher) -> Unit) {
        onPlain = null
        onCipher = ok
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Gimbo Auth")
                .setNegativeButtonText(if (Vault.unlocked) t("Abbrechen", "Cancel") else t(if (Vault.lock == Vault.Lock.Pin) "PIN nutzen" else "Passwort nutzen", if (Vault.lock == Vault.Lock.Pin) "Use PIN" else "Use password"))
                .setAllowedAuthenticators(BIOMETRIC_STRONG).build(),
            BiometricPrompt.CryptoObject(cipher),
        )
    }

    fun snack(s: String) = snackSink(s)

    @Composable
    private fun App(resumedCount: Int) {
        val scope = rememberCoroutineScope()
        // Aus der Umzugshilfe heraus geht es nach jedem Konto dorthin zurück, auch wenn Android die App hinter dem Browser beendet hat
        var moving by rememberSaveable { mutableStateOf<MoveApp?>(null) }
        var screen by remember { mutableStateOf<Screen>(moving?.let { Screen.Guide(it) } ?: Screen.Home) }
        var snack by remember { mutableStateOf<Snack?>(null) }
        var broken by remember { mutableStateOf(false) }
        var restore by remember { mutableStateOf<Source?>(null) }
        var restoreWrong by remember { mutableStateOf(false) }
        var restoreBusy by remember { mutableStateOf(false) }
        var ask by remember { mutableStateOf<Found?>(null) }
        var imageTarget by remember { mutableStateOf<((String) -> Unit)?>(null) }
        fun home() { screen = moving?.let { Screen.Guide(it) } ?: Screen.Home }
        val show: (String, String?, (() -> Unit)?) -> Unit = { s, a, r -> snack = Snack(s, a, r) }
        snackSink = { show(it, null, null) }
        Updater.onConfirm = {
            // Nur im Vordergrund: aus dem Hintergrund zeigt Android die Bestätigung nicht, und der Aufschub verhinderte die Sperre
            runOnUiThread { if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) expectReturn = true }
        }
        Vault.onWriteError = { show(t("Speichern fehlgeschlagen. Ist der Speicher voll?", "Saving failed. Is the storage full?"), null, null) }
        editing = screen is Screen.Edit
        val bioAvailable = remember(resumedCount) { bioAvailable }
        // Höchstens alle 3 Stunden, nur bei offener App
        val unlocked = Vault.unlocked
        LaunchedEffect(unlocked, Vault.settings.updates) {
            if (unlocked && Vault.settings.updates) withContext(Dispatchers.IO) { Updater.checkIfDue(applicationContext) }
        }
        fun install() {
            // Nach einem Fehlschlag erst neu suchen: die gemerkte Version kann auf GitHub schon ersetzt sein
            if (Updater.state is UpdateState.Failed) {
                scope.launch { withContext(Dispatchers.IO) { Updater.check(applicationContext) }; if (Updater.state is UpdateState.Available) install() }
                return
            }
            (Updater.state as? UpdateState.Confirm)?.let { c ->
                expectReturn = true
                runCatching { startActivity(c.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { expectReturn = false }
                return
            }
            if (!packageManager.canRequestPackageInstalls()) {
                expectReturn = true
                show(t("Erlaube Gimbo Auth das Installieren, dann noch einmal tippen", "Allow Gimbo Auth to install, then tap again"), null, null)
                runCatching { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }
                return
            }
            // Kein Aufschub der Sperre beim Laden: nur kurz vor Androids Bestätigung (Updater.onConfirm)
            scope.launch(Dispatchers.IO) { Updater.install(applicationContext) }
        }
        val shots = Vault.settings.shots
        LaunchedEffect(shots) { secure(!shots) }
        // Nach dem Sperren beginnt die Übersicht frisch
        val overview = remember(unlocked) { HomeState() }

        /** Nach einem Import zur Übersicht, aber einen inzwischen geöffneten Editor samt Eingaben stehen lassen. */
        fun leaveUnlessEditing() { if (screen !is Screen.Edit) home() }

        fun added(found: Found) {
            val list = found.entries
            val before = Vault.entries
            val (merged, n) = Backup.merge(before, list)
            if (!Vault.update(merged)) { show(t("Gesperrt, nichts übernommen", "Locked, nothing added"), null, null); return }
            if (n > 0) { // sonst bliebe das neue Konto von Suche oder Gruppenfilter verdeckt
                overview.endSearch()
                if (hiddenByGroup(before, merged, Vault.settings.group)) Vault.editSettings { it.copy(group = "") }
            }
            // Fehlende Logos neuer Konten einmal von der Website holen (nur bei „automatisch“)
            if (Vault.settings.webLogos) {
                val fresh = merged.filter { m -> before.none { it.id == m.id } && m.icon.isEmpty() && Brands.match(m.issuer) == null }
                scope.launch {
                    for (e in fresh) {
                        val site = WebIcon.clean(e.issuer) ?: continue // nur echte Adressen, nie raten
                        val b64 = withContext(Dispatchers.IO) { runCatching { WebIcon.fetch(site)?.toIcon() }.getOrNull() } ?: continue
                        Vault.update(Vault.entries.map { if (it.id == e.id && it.icon.isEmpty()) it.copy(icon = "i:$b64") else it })
                    }
                }
            }
            show(addedText(found, n), null, null)
        }

        // Ein Konto zum Anschauen in den Editor, mehrere (Google-Export) gleich übernehmen
        fun handleText(text: String) {
            val found = runCatching { OtpUri.parse(text) }.getOrNull()
            val one = found?.entries?.singleOrNull()?.takeIf { found.skipped == 0 && found.parts == 1 }
            when {
                found == null -> { home(); show(t("Das ist kein QR-Code für die Zwei-Faktor-Anmeldung", "That's not a two-factor QR code"), null, null) }
                one != null && Vault.entries.none { it.secret == one.secret && it.hotp == one.hotp } -> screen = Screen.Edit(one, true)
                else -> { home(); added(found) }
            }
        }

        // Ein Link landet wie ein QR-Code im Editor und wird erst dort gespeichert: eine Webseite kann nichts still hinzufügen
        val waiting = link.value
        // Ersteinrichtung und PIN-Wechsel erst zu Ende bringen
        val setup = screen is Screen.SetLock || screen == Screen.BioOffer
        LaunchedEffect(waiting, unlocked, setup) {
            if (waiting == null || !unlocked || setup) return@LaunchedEffect
            link.value = null
            val found = runCatching { OtpUri.parse(waiting) }.getOrNull()
            when {
                screen is Screen.Edit -> show(t("Erst das offene Konto speichern, dann den Link noch einmal antippen", "Save the open account first, then tap the link again"), null, null)
                found != null && asksFirst(found) -> ask = found
                else -> handleText(waiting)
            }
        }

        val pickQrImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val from = screen
            if (uri != null) scope.launch {
                val text = withContext(Dispatchers.Default) { loadBitmap(uri, ::sampleForQr)?.let { Qr.fromBitmap(it) } }
                if (screen !== from) return@launch // inzwischen anderswo: einen offenen Editor nicht verdrängen
                if (text == null) { home(); show(t("Kein QR-Code im Bild gefunden", "No QR code found in the picture"), null, null) } else handleText(text)
            }
        }
        val changelog = remember(androidx.compose.ui.platform.LocalConfiguration.current) { Changelog.load(this@MainActivity) }
        val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val target = imageTarget
            if (uri != null && target != null) scope.launch {
                val b64 = withContext(Dispatchers.Default) { loadBitmap(uri) { w, h -> sampleForSide(w, h, 512) }?.toIcon() }
                if (b64 != null) target(b64) else show(t("Bild konnte nicht gelesen werden (SVG geht nicht, PNG/JPG/ICO schon)", "Couldn't read the picture (SVG doesn't work, PNG/JPG/ICO do)"), null, null)
            }
        }
        val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) scope.launch {
                val bytes = Vault.backupBytes()
                val ok = bytes != null && Vault.writeBackup(uri, bytes)
                show(if (ok) t("Gesichert: ${Vault.entries.size} Konten", "Backed up: ${Vault.entries.size} accounts") else t("Sichern fehlgeschlagen", "Backup failed"), null, null)
            }
        }
        val chooseAuto = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) scope.launch {
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                val ok = Vault.startAutoBackup(uri)
                show(if (ok) t("Automatische Sicherung ist an", "Automatic backup is on") else t("Ziel lässt sich nicht beschreiben", "Can't write to that target"), null, null)
            }
        }
        val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(20 shl 20) } }.getOrNull()
                }
                // Erkennen und Lesen neben der Oberfläche: Dateien dürfen einige MB haben, Aegis legt eigene Symbole mit hinein
                val src = bytes?.let { withContext(Dispatchers.Default) { runCatching { Import.source(it) }.getOrNull() } }
                when {
                    src == null -> show(t("Datei konnte nicht gelesen werden", "Couldn't read the file"), null, null)
                    src.locked -> { restoreWrong = false; restore = src }
                    else -> {
                        val found = withContext(Dispatchers.Default) { runCatching { src.read(CharArray(0)) }.getOrNull() }
                        // Beschädigt ist nicht leer: sonst hielte man den Umzug für erledigt
                        if (found == null) show(t("Datei konnte nicht gelesen werden", "Couldn't read the file"), null, null)
                        else { leaveUnlessEditing(); added(found) }
                    }
                }
            }
        }
        fun launch(f: () -> Unit) { expectReturn = true; runCatching(f).onFailure { expectReturn = false; show(t("Keine passende App gefunden", "No suitable app found"), null, null) } }
        val stamp = { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date()) }

        val bio = Bio(
            available = bioAvailable,
            enroll = { done ->
                val c = runCatching { Vault.bioEnrollCipher() }.getOrNull()
                if (c == null) { show(t("Fingerabdruck lässt sich nicht einrichten", "Fingerprint can't be set up"), null, null); done(false) }
                else authenticate(c, t("Fingerabdruck einschalten", "Turn on fingerprint")) { ok -> Vault.bioEnroll(ok); done(true) }
            },
            unlock = {
                val c = runCatching { Vault.bioUnlockCipher() }
                if (c.isFailure) show(t("Fingerabdruck gerade nicht verfügbar, bitte die PIN nutzen", "Fingerprint not available right now, please use your PIN"), null, null)
                else if (c.getOrNull() == null) show(t("Fingerabdrücke am Handy geändert: zur Sicherheit aus. Mit PIN entsperren und neu einschalten.", "Fingerprints on the phone changed: switched off for safety. Unlock with your PIN and turn it on again."), null, null)
                else authenticate(c.getOrThrow()!!, t("Gimbo Auth entsperren", "Unlock Gimbo Auth")) { ok -> if (!Vault.bioUnlock(ok)) show(t("Entsperren fehlgeschlagen", "Unlock failed"), null, null) }
            },
            phone = phoneSecure,
            phoneUnlock = {
                authenticatePhone(t("Gimbo Auth entsperren", "Unlock Gimbo Auth")) {
                    if (runCatching { Vault.openAfterPhoneAuth() }.isFailure) broken = true
                }
            },
            phoneConfirm = { done ->
                // Bestätigung kann (bis Android 9) eine eigene Seite öffnen: die App soll dabei nicht sperren
                expectReturn = true
                authenticatePhone(t("Handy-Sperre einschalten", "Turn on phone lock")) { done() }
            },
        )

        /** Neuen Tresor anlegen; streikt der Schlüsselspeicher, melden statt abstürzen. */
        suspend fun setUp(type: Vault.Lock = Vault.Lock.None, secret: CharArray? = null, replace: Boolean = false): Boolean = guarded({
            Vault.create(type, secret, replace)
            // Während der PIN-Berechnung weggegangen: nicht im Hintergrund offen lassen (die Handy-Sperre meldet sich vor onStart)
            if (secret != null && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) Vault.lock()
            true
        }) {
            show(t("Einrichten fehlgeschlagen. Starte das Handy neu und versuche es noch einmal.", "Setup failed. Restart the phone and try again."), null, null)
            false
        }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val inner = Modifier.fillMaxSize().windowInsetsPadding(SafeBars)
            when {
                broken -> Box(inner) {
                    BrokenScreen({ broken = false }) {
                        scope.launch { if (setUp(replace = true)) { broken = false; screen = Screen.Home } }
                    }
                }
                !Vault.exists -> Box(inner) {
                    val s = screen as? Screen.SetLock
                    if (s == null || !s.setup) WelcomeScreen(phoneSecure) { type ->
                        when (type) {
                            Vault.Lock.None -> scope.launch { setUp() }
                            Vault.Lock.Device -> bio.phoneConfirm { scope.launch { setUp(Vault.Lock.Device) } }
                            else -> screen = Screen.SetLock(type, true)
                        }
                    } else {
                        BackHandler { screen = Screen.Home }
                        SetSecretScreen(s.type, { secret ->
                            scope.launch {
                                val ok = setUp(s.type, secret)
                                secret.fill(' ')
                                if (ok) screen = if (bioAvailable) Screen.BioOffer else Screen.Home
                            }
                        }) { screen = Screen.Home }
                    }
                }
                // Gesperrt geht vor allem anderen, auch vor „PIN ändern“: sonst ließe sich eine PIN ohne Schlüssel „setzen“
                !Vault.unlocked -> Box(inner) {
                    when (Vault.lock) {
                        Vault.Lock.None -> LaunchedEffect(Unit) { if (runCatching { Vault.openWithoutLock() }.isFailure) broken = true }
                        Vault.Lock.Device -> PhoneLockScreen(bio)
                        else -> LockScreen(bio) { broken = true }
                    }
                }
                else -> Box(inner) {
                    when (val s = screen) {
                        Screen.Home -> HomeScreen(
                            Vault.entries, Vault.settings,
                            HomeActions(
                                copy = { e, code -> copy(code); Vault.update(Vault.entries.map { if (it.id == e.id) it.copy(uses = it.uses + 1, lastUsed = System.currentTimeMillis()) else it }, backup = false) },
                                edit = { screen = Screen.Edit(it, false) },
                                add = { way ->
                                    when (way) {
                                        AddWay.Scan -> screen = Screen.Scan
                                        AddWay.Image -> launch { pickQrImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                        AddWay.Manual -> screen = Screen.Edit(null, true)
                                        AddWay.Import -> launch { openFile.launch(arrayOf("*/*")) }
                                        AddWay.Move -> screen = Screen.Move
                                    }
                                },
                                settings = { screen = Screen.Settings },
                                reorder = { screen = Screen.Reorder },
                                snack = show,
                                install = ::install,
                            ),
                            state = overview,
                        )
                        Screen.Settings -> {
                            BackHandler { screen = Screen.Home }
                            SettingsScreen(
                                SettingsActions(
                                    setLock = { type ->
                                        when (type) {
                                            Vault.Lock.None -> scope.launch { if (Vault.setLock(Vault.Lock.None, null)) show(t("Sperre aus", "Lock off"), null, null) else show(t("Sperre nicht geändert", "Lock not changed"), null, null) }
                                            Vault.Lock.Device -> if (!phoneSecure) show(t("Richte zuerst am Handy eine Displaysperre ein (PIN, Muster, Fingerabdruck oder Gesicht)", "First set up a screen lock on the phone (PIN, pattern, fingerprint or face)"), null, null)
                                            else bio.phoneConfirm {
                                                scope.launch { if (Vault.setLock(Vault.Lock.Device, null)) show(t("Handy-Sperre an", "Phone lock on"), null, null) else show(t("Sperre nicht geändert", "Lock not changed"), null, null) }
                                            }
                                            else -> screen = Screen.SetLock(type, false)
                                        }
                                    },
                                    bio = bio,
                                    backupNow = { launch { saveBackup.launch("gimbo-auth-${stamp()}.gimboauth") } },
                                    chooseAutoBackup = { launch { chooseAuto.launch("gimbo-auth-auto.gimboauth") } },
                                    restore = { launch { openFile.launch(arrayOf("*/*")) } },
                                    version = BuildConfig.VERSION_NAME,
                                    update = {
                                        if (Updater.infoOf(Updater.state) != null) install()
                                        else scope.launch(Dispatchers.IO) { Updater.check(applicationContext) }
                                    },
                                    changelog = changelog,
                                    licenses = { screen = Screen.Licenses },
                                ),
                            ) { screen = Screen.Home }
                        }
                        Screen.Reorder -> {
                            BackHandler { screen = Screen.Home }
                            ReorderScreen(Vault.entries, { list ->
                                Vault.update(applyOrder(Vault.entries, list))
                                Vault.editSettings { it.copy(sort = 0) }
                                screen = Screen.Home
                            }) { screen = Screen.Home }
                        }
                        Screen.Scan -> {
                            BackHandler { home() }
                            ScanScreen(::handleText, { launch { pickQrImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }) { home() }
                        }
                        is Screen.Edit -> {
                            BackHandler { home() }
                            val groups = groupsOf(Vault.entries)
                            key(s) { EditScreen(
                                s.entry, s.fresh, groups,
                                pickImage = { target -> imageTarget = target; launch { pickIcon.launch(arrayOf("image/*")) } },
                                onSave = { e ->
                                    if (!s.fresh) overview.stay()
                                    if (s.fresh) added(Found(listOf(e)))
                                    else Vault.update(Vault.entries.map {
                                        // Symbol im Editor nicht geändert: was inzwischen dazukam (Logo aus dem Netz), bleibt
                                        if (it.id != e.id) it else if (e.icon == s.entry?.icon) e.copy(icon = it.icon) else e
                                    })
                                    home()
                                },
                                onDelete = {
                                    val at = Vault.entries.indexOfFirst { it.id == s.entry?.id }
                                    val old = Vault.entries.getOrNull(at)
                                    Vault.update(Vault.entries.filter { it.id != s.entry?.id })
                                    screen = Screen.Home
                                    if (old != null) show(t("Gelöscht", "Deleted"), t("Rückgängig", "Undo")) { Vault.undoDelete(old, at) }
                                },
                            ) { home() } }
                        }
                        Screen.BioOffer -> BioOfferScreen(bio) { screen = Screen.Home }
                        Screen.Move -> {
                            BackHandler { screen = Screen.Home }
                            MoveScreen({ moving = it; home() }) { screen = Screen.Home }
                        }
                        is Screen.Guide -> {
                            fun back() { moving = null; screen = Screen.Move }
                            BackHandler { back() }
                            MoveGuideScreen(
                                s.app, Vault.entries, scan = { screen = Screen.Scan },
                                image = { launch { pickQrImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                                file = { launch { openFile.launch(arrayOf("*/*")) } },
                                open = { url -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { show(t("Kein Browser gefunden", "No browser found"), null, null) } },
                            ) { back() }
                        }
                        Screen.Licenses -> {
                            BackHandler { screen = Screen.Settings }
                            LicensesScreen { screen = Screen.Settings }
                        }
                        is Screen.SetLock -> {
                            BackHandler { screen = Screen.Settings }
                            SetSecretScreen(s.type, { secret ->
                                scope.launch {
                                    val ok = Vault.setLock(s.type, secret)
                                    secret.fill(' ')
                                    if (ok) { screen = if (bioAvailable) Screen.BioOffer else Screen.Home; show(t("Sperre geändert", "Lock changed"), null, null) }
                                    else show(t("Sperre nicht geändert", "Lock not changed"), null, null)
                                }
                            }) { screen = Screen.Settings }
                        }
                    }
                }
            }

            if (Vault.unlocked) ask?.let { f ->
                Confirm(
                    t("Konten hinzufügen?", "Add accounts?"),
                    linkNames(f.entries) + "\n\n" + t("Das kommt aus einem Link. Nur zustimmen, wenn du das gerade selbst gestartet hast.", "This comes from a link. Only agree if you just started this yourself."),
                    t("Hinzufügen", "Add"), { ask = null; leaveUnlessEditing(); added(f) },
                ) { ask = null }
            }

            // Erst nach dem Entsperren nach dem Sicherungs-Passwort fragen
            if (Vault.unlocked) restore?.let { src ->
                RestorePasswordDialog(src.app, restoreWrong, restoreBusy, { pw ->
                    restoreBusy = true
                    scope.launch {
                        val found = withContext(Dispatchers.Default) { runCatching { src.read(pw) }.getOrNull() }
                        pw.fill(' ')
                        restoreBusy = false
                        if (found == null) restoreWrong = true
                        else { restore = null; leaveUnlessEditing(); added(found) }
                    }
                }) { restore = null }
            }

            // „Rückgängig“ wirkt nur bei offenem Tresor: über dem Sperrbildschirm nicht zeigen, die Zeit läuft erst danach
            val sn = snack?.takeIf { it.action == null || Vault.unlocked }
            LaunchedEffect(sn) { if (sn != null) { delay(if (sn.action != null || sn.text.length > 60) 5000 else 3000); if (snack === sn) snack = null } }
            AnimatedVisibility(sn != null, Modifier.align(Alignment.BottomStart), enter = fadeIn(), exit = fadeOut()) {
                if (sn != null) Row(
                    Modifier.windowInsetsPadding(SafeBars).padding(16.dp, 0.dp, 100.dp, 30.dp).widthIn(max = SHEET).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF27223F)).padding(16.dp, 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(sn.text, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    if (sn.action != null) {
                        Spacer(Modifier.width(10.dp))
                        Text(sn.action, color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.clickable { snack = null; sn.run?.invoke() })
                    }
                }
            }
        }
    }

    /** Als vertraulich markiert: Android 13+ zeigt ihn nicht in der Vorschau. */
    private fun copy(code: String) {
        val clip = ClipData.newPlainText(CLIP_LABEL, code)
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(clip)
        if (android.os.Build.VERSION.SDK_INT < 33) snack(t("Code kopiert", "Code copied")) // ab 13 meldet Android es selbst
        // Nach 60 s leeren (der Code ist dann ohnehin abgelaufen)
        clipStop()
        clipStamp = cm.primaryClipDescription?.timestamp ?: 0
        clipAt = android.os.SystemClock.elapsedRealtime()
        clipHandler.postDelayed(clipCheck, 60_000)
    }

    /** Hängt an der App, nicht am Fenster: überlebt Schließen und Neuaufbau des Fensters. */
    private companion object {
        val clipHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var clipStamp = -1L // Zeitstempel unseres Eintrags, -1 = nichts vorgemerkt
        var clipAt = 0L
        var clipWindow: java.lang.ref.WeakReference<MainActivity>? = null
        val clipCheck = Runnable { clipClearIfDue() }

        /**
         * Ab Android 10 sieht nur die App im Vordergrund die Zwischenablage, darum im Hintergrund beim nächsten Öffnen nachholen.
         * Nur Etikett und Zeitstempel prüfen, nie den Inhalt: Lesen meldet Android 12+ als „eingefügt“, und was eine andere
         * App inzwischen kopiert hat, hat einen anderen Zeitstempel.
         */
        fun clipClearIfDue() {
            if (clipStamp < 0 || android.os.SystemClock.elapsedRealtime() - clipAt < 60_000) return
            if (android.os.Build.VERSION.SDK_INT >= 29 && clipWindow?.get()?.hasWindowFocus() != true) return // bis 9 auch im Hintergrund
            val cm = Vault.appContext.getSystemService(ClipboardManager::class.java)
            val d = runCatching { cm.primaryClipDescription }.getOrNull()
            if (d != null && d.label == CLIP_LABEL && d.timestamp == clipStamp) runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
            clipStop()
        }

        fun clipStop() {
            clipHandler.removeCallbacks(clipCheck)
            clipStamp = -1
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) clipClearIfDue() // erst mit Fokus ist die Zwischenablage wieder lesbar
    }

    /** Verkleinert laden, damit große Fotos keinen Speicher fressen. */
    private fun loadBitmap(uri: Uri, sampleFor: (Int, Int) -> Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        val sample = sampleFor(o.outWidth, o.outHeight)
        contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }.getOrNull()
}

/** Links mit mehreren Konten (oder einem Teil eines Exports) erst nach Rückfrage; ein einzelnes öffnet nur den Editor. */
fun asksFirst(f: Found) = f.entries.isNotEmpty() && (f.parts > 1 || f.entries.size + f.skipped > 1)

/** Welche Konten ein Link mitbringt, damit man vor dem Zustimmen sieht, was dazukommt. */
fun linkNames(list: List<Entry>, max: Int = 5): String =
    list.take(max).joinToString("\n") { e -> "• " + listOf(e.title, e.sub).filter { it.isNotBlank() }.joinToString(", ") { it.replace(Regex("\\s+"), " ").take(40) } } +
        if (list.size > max) t("\nund ${list.size - max} weitere", "\nand ${list.size - max} more") else ""

/** Was beim Hinzufügen herauskam: [n] neue Konten, dazu Übergangenes und bei Google-Exporten die noch fehlenden QR-Codes. */
fun addedText(f: Found, n: Int): String {
    val size = f.entries.size
    val base = when {
        size == 0 -> t("Keine Konten gefunden", "No accounts found")
        n == 0 -> t("Schon vorhanden", "Already there")
        n == size -> if (n == 1) t("„${f.entries[0].title}“ hinzugefügt", "Added “${f.entries[0].title}”") else t("$n Konten hinzugefügt", "$n accounts added")
        else -> t("$n hinzugefügt, ${size - n} schon vorhanden", "$n added, ${size - n} already there")
    }
    return base + (if (f.skipped > 0) t(", ${f.skipped} nicht unterstützt", ", ${f.skipped} not supported") else "") +
        if (f.parts > 1) t(". Das war QR-Code ${f.part} von ${f.parts}, bitte alle scannen.", ". That was QR code ${f.part} of ${f.parts}, please scan them all.") else ""
}

/** Verkleinerung (Zweierpotenz), sodass die längere Seite nicht unter [max] fällt. */
fun sampleForSide(w: Int, h: Int, max: Int): Int {
    var s = 1
    while (maxOf(w, h) / (s * 2) >= max) s *= 2
    return s
}

/** Höchstens 8 Megapixel. Nach der Fläche, nicht der längeren Seite: sonst wird der QR-Code in langen Bildschirmfotos zu klein. */
fun sampleForQr(w: Int, h: Int): Int {
    var s = 1
    while ((w / s).toLong() * (h / s) > 8_000_000) s *= 2
    return s
}

/** Schutz gegen riesige Dateien beim Import. */
fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
        require(out.size() <= limit) { "too big" }
    }
    return out.toByteArray()
}

private const val CLIP_LABEL = "Gimbo Auth"
