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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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

private sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data object Reorder : Screen
    data object Scan : Screen
    data class Edit(val entry: Entry?, val fresh: Boolean) : Screen
    data class SetLock(val type: Vault.Lock, val setup: Boolean) : Screen
    data object BioOffer : Screen
}

private class Snack(val text: String, val action: String?, val run: (() -> Unit)?)

class MainActivity : FragmentActivity() {
    private var awayAt = 0L
    /** Eigene Auswahl (Bild, Datei, Einstellungen) geöffnet: dann nicht sofort sperren, höchstens nach 5 Minuten. */
    var expectReturn = false
    /**
     * Ein Konto wird gerade bearbeitet: Wer den Schlüssel aus dem Browser kopiert, soll die Eingaben nicht verlieren,
     * darum wie bei einer Auswahl höchstens 5 Minuten Aufschub.
     */
    private var editing = false
    private val resumed = mutableIntStateOf(0)
    private var snackSink: (String) -> Unit = {}

    // Ein BiometricPrompt je Activity, früh angelegt; das Ergebnis geht an den gerade wartenden Auftrag
    private lateinit var prompt: BiometricPrompt
    private var onCipher: ((Cipher) -> Unit)? = null
    /** Bestätigung ohne Schlüssel (Handy-Sperre). */
    private var onPlain: (() -> Unit)? = null
    /** War der Tresor beim Weggehen (onStop) offen? */
    private var wasOpen = false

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
        setContent {
            val theme = Vault.settings.theme
            val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            // Symbole der Statusleiste passend zum gewählten Design (sonst weiß auf hell, wenn das Handy dunkel ist)
            LaunchedEffect(dark) {
                val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(bar, bar)
            }
            AuthTheme(theme) { App(resumed.intValue) }
        }
    }

    fun secure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        val limit = maxOf(Vault.settings.autoLock, if (expectReturn || editing) 300 else 0) * 1000L
        // Nur sperren, was beim Weggehen offen war: Kommt die Bestätigung der Handy-PIN (Android 10) schon vor onStart an,
        // wäre der Tresor sonst gleich wieder zu
        if (awayAt > 0 && wasOpen && System.currentTimeMillis() - awayAt >= limit) Vault.lock()
        awayAt = 0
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
        awayAt = System.currentTimeMillis()
        wasOpen = Vault.unlocked
        if (!expectReturn && !editing && Vault.settings.autoLock == 0) Vault.lock()
    }

    val bioAvailable get() = BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /** Hat das Handy selbst eine Sperre (PIN, Muster, Passwort; Fingerabdruck und Gesicht hängen daran)? */
    val phoneSecure get() = getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /**
     * Handy-Sperre: Fingerabdruck, Gesicht (auch die einfache Gesichtserkennung vieler Handys) oder PIN/Muster des Handys.
     * Hat das Handy gar keine Sperre mehr, gibt es nichts zu prüfen: dann direkt weiter.
     */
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
        var screen by remember { mutableStateOf<Screen>(Screen.Home) }
        var snack by remember { mutableStateOf<Snack?>(null) }
        var broken by remember { mutableStateOf(false) }
        var restoreBytes by remember { mutableStateOf<ByteArray?>(null) }
        var restoreWrong by remember { mutableStateOf(false) }
        var restoreBusy by remember { mutableStateOf(false) }
        var imageTarget by remember { mutableStateOf<((String) -> Unit)?>(null) }
        val show: (String, String?, (() -> Unit)?) -> Unit = { s, a, r -> snack = Snack(s, a, r) }
        snackSink = { show(it, null, null) }
        Updater.onConfirm = {
            // Nur wenn die App gerade zu sehen ist: Aus dem Hintergrund zeigt Android die Bestätigung ohnehin nicht,
            // und ein Aufschub würde dann die Sperre beim Zurückkommen verhindern
            runOnUiThread { if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) expectReturn = true }
        }
        Vault.onWriteError = { show(t("Speichern fehlgeschlagen. Ist der Speicher voll?", "Saving failed. Is the storage full?"), null, null) }
        editing = screen is Screen.Edit
        val bioAvailable = remember(resumedCount) { bioAvailable }
        // Nach dem Entsperren höchstens alle 3 Stunden bei GitHub nach einem Update fragen (nur bei offener App)
        val unlocked = Vault.unlocked
        LaunchedEffect(unlocked, Vault.settings.updates) {
            if (unlocked && Vault.settings.updates) withContext(Dispatchers.IO) { Updater.checkIfDue(applicationContext) }
        }
        fun install() {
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

        // ------------------------------------------------ Hinzufügen

        fun added(list: List<Entry>) {
            val before = Vault.entries
            val (merged, n) = Backup.merge(before, list)
            if (!Vault.update(merged)) { show(t("Gesperrt, nichts übernommen", "Locked, nothing added"), null, null); return }
            // Auf Wunsch: fehlende Logos neuer Konten einmal von der Website des Dienstes holen (nur bei „automatisch“)
            if (Vault.settings.webLogos) {
                val fresh = merged.filter { m -> before.none { it.id == m.id } && m.icon.isEmpty() && Brands.match(m.issuer) == null }
                scope.launch {
                    for (e in fresh) {
                        val site = WebIcon.clean(e.issuer) ?: continue // automatisch nur, wenn der Anbieter schon eine Adresse ist, nie geraten
                        val b64 = withContext(Dispatchers.IO) { runCatching { WebIcon.fetch(site)?.toIcon() }.getOrNull() } ?: continue
                        Vault.update(Vault.entries.map { if (it.id == e.id && it.icon.isEmpty()) it.copy(icon = "i:$b64") else it })
                    }
                }
            }
            show(
                when {
                    list.isEmpty() -> t("Keine Konten gefunden", "No accounts found")
                    n == 0 -> t("Schon vorhanden", "Already there")
                    n == list.size -> if (n == 1) t("„${list[0].title}“ hinzugefügt", "Added “${list[0].title}”") else t("$n Konten hinzugefügt", "$n accounts added")
                    else -> t("$n hinzugefügt, ${list.size - n} schon vorhanden", "$n added, ${list.size - n} already there")
                }, null, null,
            )
        }

        // Ein Konto aus einem QR-Code: erst zum Anschauen in den Editor, mehrere (Google-Export) gleich übernehmen
        fun handleText(text: String) {
            val list = runCatching { OtpUri.parse(text) }.getOrNull()
            when {
                list == null -> { screen = Screen.Home; show(t("Das ist kein QR-Code für die Zwei-Faktor-Anmeldung", "That's not a two-factor QR code"), null, null) }
                list.size == 1 && Vault.entries.none { it.secret == list[0].secret && it.hotp == list[0].hotp } -> screen = Screen.Edit(list[0], true)
                else -> { screen = Screen.Home; added(list) }
            }
        }

        val pickQrImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) scope.launch {
                val text = withContext(Dispatchers.Default) { loadBitmap(uri, 2000)?.let { Qr.fromBitmap(it) } }
                if (text == null) { screen = Screen.Home; show(t("Kein QR-Code im Bild gefunden", "No QR code found in the picture"), null, null) } else handleText(text)
            }
        }
        val changelog = remember { Changelog.load(this@MainActivity) }
        // Eigenes Bild als Datei (PNG, JPG, WebP, ICO, GIF, BMP …) aus Downloads, Cloud oder Galerie, nicht nur Fotos
        val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val target = imageTarget
            if (uri != null && target != null) scope.launch {
                val b64 = withContext(Dispatchers.Default) { loadBitmap(uri, 512)?.toIcon() }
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
                val bytes = Vault.backupBytes()
                val ok = bytes != null && Vault.writeBackup(uri, bytes)
                Vault.editSettings { it.copy(backupUri = uri.toString(), backupAt = if (ok) System.currentTimeMillis() else 0, backupError = !ok) }
                show(if (ok) t("Automatische Sicherung ist an", "Automatic backup is on") else t("Ziel lässt sich nicht beschreiben", "Can't write to that target"), null, null)
            }
        }
        val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(5 shl 20) } }.getOrNull()
                }
                when {
                    bytes == null -> show(t("Datei konnte nicht gelesen werden", "Couldn't read the file"), null, null)
                    Backup.isBackup(bytes) -> { restoreWrong = false; restoreBytes = bytes }
                    else -> { screen = Screen.Home; added(Backup.readUris(String(bytes))) }
                }
            }
        }
        fun launch(f: () -> Unit) { expectReturn = true; runCatching(f).onFailure { expectReturn = false; show(t("Keine passende App gefunden", "No suitable app found"), null, null) } }
        val stamp = { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date()) }

        // ------------------------------------------------ Fingerabdruck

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

        // ------------------------------------------------ Bildschirme

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val inner = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            when {
                broken -> Box(inner) {
                    BrokenScreen {
                        File(filesDir, "vault.bin").delete(); File(filesDir, "lock.json").delete()
                        scope.launch { Vault.create(); broken = false; screen = Screen.Home }
                    }
                }
                // Ersteinrichtung: Sperre wählen, dann den Tresor gleich mit PIN/Passwort anlegen
                !Vault.exists -> Box(inner) {
                    val s = screen as? Screen.SetLock
                    if (s == null || !s.setup) WelcomeScreen(phoneSecure) { type ->
                        when (type) {
                            Vault.Lock.None -> scope.launch { Vault.create() }
                            Vault.Lock.Device -> bio.phoneConfirm { scope.launch { Vault.create(Vault.Lock.Device) } }
                            else -> screen = Screen.SetLock(type, true)
                        }
                    } else {
                        BackHandler { screen = Screen.Home }
                        SetSecretScreen(s.type, { secret ->
                            scope.launch {
                                Vault.create(s.type, secret)
                                secret.fill(' ')
                                screen = if (bioAvailable) Screen.BioOffer else Screen.Home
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
                                    }
                                },
                                settings = { screen = Screen.Settings },
                                reorder = { screen = Screen.Reorder },
                                snack = show,
                                install = ::install,
                            ),
                        )
                        Screen.Settings -> {
                            BackHandler { screen = Screen.Home }
                            SettingsScreen(
                                SettingsActions(
                                    setLock = { type ->
                                        when (type) {
                                            Vault.Lock.None -> scope.launch { if (Vault.setLock(Vault.Lock.None, null)) show(t("Sperre aus", "Lock off"), null, null) }
                                            Vault.Lock.Device -> if (!phoneSecure) show(t("Richte zuerst am Handy eine Displaysperre ein (PIN, Muster, Fingerabdruck oder Gesicht)", "First set up a screen lock on the phone (PIN, pattern, fingerprint or face)"), null, null)
                                            else bio.phoneConfirm {
                                                scope.launch { if (Vault.setLock(Vault.Lock.Device, null)) show(t("Handy-Sperre an", "Phone lock on"), null, null) else show(t("Gesperrt, Sperre nicht geändert", "Locked, lock not changed"), null, null) }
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
                                ),
                            ) { screen = Screen.Home }
                        }
                        Screen.Reorder -> {
                            BackHandler { screen = Screen.Home }
                            ReorderScreen(Vault.entries, { list ->
                                Vault.update(list)
                                Vault.editSettings { it.copy(sort = 0) }
                                screen = Screen.Home
                            }) { screen = Screen.Home }
                        }
                        Screen.Scan -> {
                            BackHandler { screen = Screen.Home }
                            ScanScreen(::handleText, { launch { pickQrImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }) { screen = Screen.Home }
                        }
                        is Screen.Edit -> {
                            BackHandler { screen = Screen.Home }
                            val groups = Vault.entries.map { it.group.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
                            EditScreen(
                                s.entry, s.fresh, groups,
                                pickImage = { target -> imageTarget = target; launch { pickIcon.launch(arrayOf("image/*")) } },
                                onSave = { e ->
                                    if (s.fresh) added(listOf(e))
                                    else Vault.update(Vault.entries.map {
                                        // Symbol im Editor nicht geändert: was inzwischen dazukam (Logo aus dem Netz), bleibt
                                        if (it.id != e.id) it else if (e.icon == s.entry?.icon) e.copy(icon = it.icon) else e
                                    })
                                    screen = Screen.Home
                                },
                                onDelete = {
                                    val at = Vault.entries.indexOfFirst { it.id == s.entry?.id }
                                    val old = Vault.entries.getOrNull(at)
                                    Vault.update(Vault.entries.filter { it.id != s.entry?.id })
                                    screen = Screen.Home
                                    if (old != null) show(t("Gelöscht", "Deleted"), t("Rückgängig", "Undo")) { Vault.undoDelete(old, at) }
                                },
                            ) { screen = Screen.Home }
                        }
                        Screen.BioOffer -> BioOfferScreen(bio) { screen = Screen.Home }
                        is Screen.SetLock -> {
                            BackHandler { screen = Screen.Settings }
                            SetSecretScreen(s.type, { secret ->
                                scope.launch {
                                    val ok = Vault.setLock(s.type, secret)
                                    secret.fill(' ')
                                    if (ok) { screen = if (bioAvailable) Screen.BioOffer else Screen.Home; show(t("Sperre geändert", "Lock changed"), null, null) }
                                    else show(t("Gesperrt, Sperre nicht geändert", "Locked, lock not changed"), null, null)
                                }
                            }) { screen = Screen.Settings }
                        }
                    }
                }
            }

            // Erst nach dem Entsperren nach dem Sicherungs-Passwort fragen (die Datei bleibt so lange gemerkt)
            if (Vault.unlocked) restoreBytes?.let { bytes ->
                RestorePasswordDialog(restoreWrong, restoreBusy, { pw ->
                    restoreBusy = true
                    scope.launch {
                        val list = withContext(Dispatchers.Default) { runCatching { Backup.read(bytes, pw) }.getOrNull() }
                        pw.fill(' ')
                        restoreBusy = false
                        if (list == null) restoreWrong = true
                        else { restoreBytes = null; screen = Screen.Home; added(list) }
                    }
                }) { restoreBytes = null }
            }

            val sn = snack
            LaunchedEffect(sn) { if (sn != null) { delay(if (sn.action != null) 5000 else 3000); if (snack === sn) snack = null } }
            AnimatedVisibility(sn != null, Modifier.align(Alignment.BottomStart), enter = fadeIn(), exit = fadeOut()) {
                if (sn != null) Row(
                    Modifier.navigationBarsPadding().padding(16.dp, 0.dp, 100.dp, 30.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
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

    /** Code in die Zwischenablage, als vertraulich markiert (Android 13+ zeigt ihn dann nicht in der Vorschau). */
    private fun copy(code: String) {
        val clip = ClipData.newPlainText(CLIP_LABEL, code)
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(clip)
        if (android.os.Build.VERSION.SDK_INT < 33) snack(t("Code kopiert", "Code copied")) // ab 13 meldet Android es selbst
        // Nach 60 s wieder leeren, solange niemand etwas anderes kopiert hat (der Code ist dann ohnehin abgelaufen)
        clipStop()
        clipStamp = cm.primaryClipDescription?.timestamp ?: 0
        clipAt = android.os.SystemClock.elapsedRealtime()
        clipHandler.postDelayed(clipCheck, 60_000)
    }

    /**
     * Das Leeren hängt an der App, nicht an diesem Fenster: Schließt Android das Fenster (Zurück, Neuaufbau), bleibt
     * es vorgemerkt und läuft weiter.
     */
    private companion object {
        val clipHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var clipStamp = -1L // Zeitstempel unseres Eintrags, -1 = nichts vorgemerkt
        var clipAt = 0L
        var clipWindow: java.lang.ref.WeakReference<MainActivity>? = null
        val clipCheck = Runnable { clipClearIfDue() }

        /**
         * Den kopierten Code löschen, wenn er noch drinsteht. Ab Android 10 sieht nur die App im Vordergrund die
         * Zwischenablage: im Hintergrund darum nichts tun und beim nächsten Öffnen nachholen. Geprüft werden nur
         * Etikett und Zeitstempel, nie der Inhalt: Inhalt lesen meldet Android 12+ als „aus der Zwischenablage
         * eingefügt“, und was eine andere App inzwischen kopiert hat, hat einen anderen Zeitstempel und bleibt.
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

        /** Nichts mehr vormerken (vor neuem Kopieren, nach dem Leeren). */
        fun clipStop() {
            clipHandler.removeCallbacks(clipCheck)
            clipStamp = -1
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) clipClearIfDue() // erst mit Fokus ist die Zwischenablage wieder lesbar
    }


    /** Bild verkleinert laden (höchstens [max] Pixel an der längeren Seite), damit große Fotos keinen Speicher fressen. */
    private fun loadBitmap(uri: Uri, max: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2
        contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }.getOrNull()
}

/** Höchstens [limit] Bytes lesen (Schutz gegen riesige Dateien beim Import). */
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

/** Etikett unserer Einträge in der Zwischenablage (erkennt beim Leeren, ob es noch unserer ist). */
private const val CLIP_LABEL = "Gimbo Auth"
