package dev.hiarni.gimbo.auth

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tresor: Einträge AES-256-GCM-verschlüsselt in `vault.bin` mit zufälligem Datenschlüssel (DEK). Der DEK liegt nur verpackt
 * vor: im Schlüsselspeicher, mit PIN/Passwort zusätzlich per PBKDF2 (Ausprobieren geht nur am Handy selbst), für den
 * Fingerabdruck mit einem Schlüssel, der bei neuen Fingerabdrücken verfällt. Die Handy-Sperre gibt ihn erst nach
 * Android-Bestätigung frei (schützt vor anderen am entsperrten Handy, auch mit einfacher Gesichtserkennung).
 */
object Vault {
    /** Reihenfolge nicht ändern: der Name steht in lock.json. */
    enum class Lock { None, Pin, Password, Device }

    private fun effective(type: Lock, secret: CharArray?) = lockType(type, secret != null)

    private const val DEVICE = "gimbo.auth.device"
    private const val BIO = "gimbo.auth.bio"
    private const val PIN_ITER = 120_000
    private const val AAD_VAULT = "gimbo-auth-vault-v1"
    private const val AAD_PIN = "gimbo-auth-pin-v1"
    private const val AAD_BIO = "gimbo-auth-bio-v1"

    private lateinit var dir: File
    lateinit var prefs: SharedPreferences
        private set
    private val io = Dispatchers.IO.limitedParallelism(1) // Schreiben immer nacheinander, nie zwei halbe Dateien
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var unlocked by mutableStateOf(false)
        private set
    var lock by mutableStateOf(Lock.None)
        private set
    var bio by mutableStateOf(false)
        private set
    var settings by mutableStateOf(Settings())
        private set
    var hasBackupKey by mutableStateOf(false)
        private set

    private var dek: SecretKey? = null
    private var backupKey: Backup.Key? = null
    private var lockJson = JSONObject()

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        dir = ctx.filesDir
        prefs = ctx.getSharedPreferences("auth", Context.MODE_PRIVATE)
        settings = Settings.load(prefs)
        lockJson = runCatching { JSONObject(String(AtomicFile(File(dir, "lock.json")).readFully())) }.getOrDefault(JSONObject())
        lock = Lock.entries.firstOrNull { it.name == lockJson.optString("type") } ?: Lock.None
        bio = lockJson.has("bio")
        exists = vaultExists(dir)
    }

    /** Gibt es schon einen Tresor? Als Zustand, weil vault.bin erst kurz nach create() auf der Platte liegt. */
    var exists by mutableStateOf(false)
        private set

    fun editSettings(f: (Settings) -> Settings) {
        settings = f(settings).also { it.save(prefs) }
    }

    /**
     * Die Sperrdatei ist fertig berechnet, bevor etwas geschrieben wird, damit ein Abbruch keinen Tresor ohne die gewählte
     * PIN hinterlässt. Erst lock.json, dann vault.bin: fehlt vault.bin, beginnt die Einrichtung neu.
     */
    suspend fun create(type: Lock = Lock.None, secret: CharArray? = null, replace: Boolean = false) {
        val key = Crypt.aes(Crypt.random(32))
        // Klemmt der bisherige Geräteschlüssel, hilft nur ein neuer; der alte bleibt für den beiseitegelegten Tresor
        val fresh = "$DEVICE.${System.currentTimeMillis()}"
        val json = if (replace) lockJsonFor(type, secret, key, fresh)
        else guarded({ lockJsonFor(type, secret, key, DEVICE) }) { lockJsonFor(type, secret, key, fresh) }
        if (replace) withContext(io) { setAside(dir, System.currentTimeMillis()) }
        runCatching { keyStore().deleteEntry(BIO) }
        prefs.edit().putInt("fails", 0).putLong("waitEnd", 0).putLong("waitMs", 0).commit()
        editSettings { it.copy(backupUri = "", backupAt = 0, backupError = false) } // alte Sicherungsdatei nie überschreiben
        dek = key
        backupKey = null
        hasBackupKey = false
        lockJson = json
        lock = effective(type, secret)
        bio = false
        writeLock()
        entries = emptyList()
        unlocked = true
        exists = true
        writeVault()
    }

    private suspend fun lockJsonFor(type: Lock, secret: CharArray?, key: SecretKey, alias: String) = withContext(Dispatchers.Default) {
        val t = effective(type, secret)
        val device = deviceKey(alias) ?: newDeviceKey(alias)
        val json = if (t == Lock.None || t == Lock.Device) {
            JSONObject().put("type", t.name).put("device", Crypt.b64(Crypt.seal(device, key.encoded, AAD_PIN)))
        } else {
            val salt = Crypt.random(16)
            val kek = Crypt.aes(Crypt.pbkdf2(secret!!, salt, PIN_ITER))
            JSONObject().put("type", type.name).put("salt", Crypt.b64(salt)).put("iter", PIN_ITER)
                .put("pin", Crypt.b64(Crypt.seal(device, Crypt.seal(kek, key.encoded, AAD_PIN), AAD_PIN)))
        }
        putAlias(json, alias, DEVICE)
    }

    fun openWithoutLock(): Boolean {
        if (lock != Lock.None) return false
        openDevice()
        return true
    }

    /** Handy-Sperre: nur aufrufen, nachdem Android Fingerabdruck, Gesicht oder Handy-PIN bestätigt hat. */
    fun openAfterPhoneAuth(): Boolean {
        if (lock != Lock.Device) return false
        openDevice()
        return true
    }

    private fun openDevice() {
        val raw = Crypt.open(openKey(), Crypt.unb64(lockJson.getString("device")), AAD_PIN)
        open(Crypt.aes(raw))
    }

    /** Dauert einige hundert ms. true = offen, false = falsch, null = Tresor unlesbar (zählt nicht als Fehlversuch). */
    suspend fun openWithSecret(secret: CharArray): Boolean? = withContext(Dispatchers.Default) {
        val inner = runCatching { Crypt.open(openKey(), Crypt.unb64(lockJson.getString("pin")), AAD_PIN) }.getOrNull()
            ?: return@withContext null
        val key = runCatching {
            val kek = Crypt.aes(Crypt.pbkdf2(secret, Crypt.unb64(lockJson.getString("salt")), lockJson.getInt("iter")))
            Crypt.aes(Crypt.open(kek, inner, AAD_PIN))
        }.getOrNull()
        withContext(Dispatchers.Main) {
            if (key == null) { failed(); false }
            else runCatching { open(key) }.map { resetFails(); true }.getOrNull()
        }
    }

    /**
     * Nach falscher Eingabe: ab dem 5. Fehlversuch wachsende Wartezeit (30 s, 1 min, 2 min … höchstens 15 min).
     * Gezählt mit der Uhr seit dem Einschalten (elapsedRealtime), damit Vorstellen der Uhrzeit nichts nützt; sofort
     * gespeichert (commit), damit Beenden der App den Zähler nicht verliert.
     */
    private fun failed() {
        val n = prefs.getInt("fails", 0) + 1
        val wait = lockoutMs(n)
        prefs.edit().putInt("fails", n).putLong("waitMs", wait).putLong("waitEnd", SystemClock.elapsedRealtime() + wait)
            .putLong("boot", bootTime()).commit()
    }

    private fun resetFails() { prefs.edit().putInt("fails", 0).putLong("waitEnd", 0).putLong("waitMs", 0).commit() }

    private fun bootTime() = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    /**
     * Restliche Wartezeit in ms. Nach einem Neustart (oder verstellter Uhr: der errechnete Startzeitpunkt springt)
     * beginnt die ganze Wartezeit neu.
     */
    fun waitLeft(): Long {
        if (!::prefs.isInitialized) return 0
        val ms = prefs.getLong("waitMs", 0)
        if (ms <= 0) return 0
        if (kotlin.math.abs(bootTime() - prefs.getLong("boot", 0)) > 60_000) {
            prefs.edit().putLong("waitEnd", SystemClock.elapsedRealtime() + ms).putLong("boot", bootTime()).commit()
        }
        return (prefs.getLong("waitEnd", 0) - SystemClock.elapsedRealtime()).coerceAtLeast(0)
    }

    private fun open(key: SecretKey) {
        // Über dieselbe Schreib-Warteschlange lesen: AtomicFile.openRead räumt sonst eine gerade entstehende Datei weg
        val bytes = runBlocking(io) { AtomicFile(File(dir, "vault.bin")).readFully() }
        val plain = JSONObject(String(Crypt.open(key, bytes, AAD_VAULT)))
        dek = key
        backupKey = plain.optJSONObject("backup")?.let { Backup.Key.fromJson(it) }
        hasBackupKey = backupKey != null
        entries = Entry.listFromJson(plain.getJSONArray("entries"))
        unlocked = true
        if (prefs.getBoolean("backupDirty", false)) scheduleAutoBackup() // beim letzten Mal nicht mehr geschafft
    }

    /** Eine noch wartende Auto-Sicherung geht vorher raus. */
    fun lock() {
        if (lock == Lock.None) return
        flushAutoBackup()
        dek = null
        backupKey = null
        entries = emptyList()
        unlocked = false
    }

    /**
     * PIN/Passwort setzen oder (mit [secret] = null) entfernen. Der Fingerabdruck fällt dabei weg und muss neu bestätigt
     * werden. false, wenn der Tresor inzwischen gesperrt wurde oder der Schlüsselspeicher streikt (dann bleibt die alte Sperre).
     */
    suspend fun setLock(type: Lock, secret: CharArray?): Boolean {
        val key = dek ?: return false
        val json = guarded({ lockJsonFor(type, secret, key, alias()) }) { return false }
        if (dek == null) return false // während der Berechnung gesperrt
        lockJson = json
        lock = effective(type, secret)
        bio = false
        runCatching { keyStore().deleteEntry(BIO) }
        writeLock()
        return true
    }

    /** Erst nach dem Finger nutzbar. */
    fun bioEnrollCipher(): Cipher {
        runCatching { keyStore().deleteEntry(BIO) }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(BIO, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) spec.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        gen.init(spec.build())
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, gen.generateKey()) }
    }

    fun bioEnroll(c: Cipher) {
        val key = dek ?: return
        c.updateAAD(AAD_BIO.toByteArray())
        lockJson.put("bio", Crypt.b64(c.iv + c.doFinal(key.encoded)))
        bio = true
        writeLock()
    }

    /**
     * Cipher zum Entsperren, oder null, wenn der Schlüssel verfallen oder weg ist (Fingerabdrücke geändert): dann ist
     * der Fingerabdruck aus. Andere Fehler (Schlüsselspeicher gerade belegt) werfen weiter und lassen ihn an.
     */
    fun bioUnlockCipher(): Cipher? {
        val key = keyStore().getKey(BIO, null) as? SecretKey
        if (key == null || !lockJson.has("bio")) { bioOff(); return null }
        val blob = Crypt.unb64(lockJson.getString("bio"))
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 0, 12)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            bioOff(); null
        }
    }

    fun bioUnlock(c: Cipher): Boolean = runCatching {
        val blob = Crypt.unb64(lockJson.getString("bio"))
        c.updateAAD(AAD_BIO.toByteArray())
        open(Crypt.aes(c.doFinal(blob, 12, blob.size - 12)))
        resetFails()
    }.isSuccess

    fun bioOff() {
        lockJson.remove("bio")
        bio = false
        runCatching { keyStore().deleteEntry(BIO) }
        writeLock()
    }

    /** [backup] = false für reine Nutzungszähler, die keine Cloud-Sicherung wert sind. false, wenn gesperrt. */
    fun update(list: List<Entry>, backup: Boolean = true): Boolean {
        if (!unlocked) return false
        entries = list
        writeVault()
        if (backup) scheduleAutoBackup()
        return true
    }

    /** „Rückgängig“ nach dem Löschen: nur diesen Eintrag an seiner alten Stelle zurück, spätere Änderungen bleiben. */
    fun undoDelete(e: Entry, index: Int) {
        if (entries.any { it.id == e.id }) return
        update(entries.toMutableList().apply { add(index.coerceIn(0, size), e) })
    }

    var onWriteError: () -> Unit = {}

    fun setBackupPassword(password: CharArray?, done: () -> Unit) {
        scope.launch {
            val key = password?.let { withContext(Dispatchers.Default) { Backup.Key.derive(it) } }
            // Während des Rechnens gesperrt: nichts übernehmen (sonst schriebe die Auto-Sicherung eine leere Liste)
            if (!unlocked) { done(); return@launch }
            backupKey = key
            hasBackupKey = backupKey != null
            writeVault()
            if (backupKey == null) editSettings { it.copy(backupUri = "", backupAt = 0, backupError = false) }
            scheduleAutoBackup()
            done()
        }
    }

    private fun writeVault() {
        val key = dek ?: return
        val json = JSONObject().put("v", 1).put("entries", Entry.listToJson(entries))
        backupKey?.let { json.put("backup", it.toJson()) }
        write("vault.bin") { Crypt.seal(key, json.toString().toByteArray(), AAD_VAULT) }
    }

    private fun writeLock() {
        val bytes = lockJson.toString().toByteArray()
        write("lock.json") { bytes }
    }

    private fun write(name: String, bytes: () -> ByteArray) {
        scope.launch(io) {
            if (runCatching { atomic(File(dir, name), bytes()) }.isFailure) withContext(Dispatchers.Main) { onWriteError() }
        }
    }

    private fun atomic(f: File, bytes: ByteArray) {
        val a = AtomicFile(f)
        val out = a.startWrite()
        try {
            out.write(bytes)
            a.finishWrite(out) // inkl. fsync: auch ein Absturz mittendrin lässt die alte Fassung heil
        } catch (e: Exception) {
            a.failWrite(out)
            throw e
        }
    }

    fun backupBytes(): ByteArray? = if (!unlocked) null else backupKey?.let { Backup.write(entries, it, System.currentTimeMillis()) }

    private var autoJob: Job? = null
    private var changes = 0 // zählt Änderungen, damit ein älterer Schreibvorgang eine neuere nicht als gesichert abhakt
    lateinit var appContext: Context

    /** Immer nur ein Schreibvorgang: ein laufendes Hochladen lässt sich nicht abbrechen, zwei gleichzeitige mischen die Datei. */
    private val backupWrite = Mutex()

    suspend fun writeBackup(uri: Uri, bytes: ByteArray): Boolean {
        // Hängt eine Cloud-App beim vorigen Schreiben, nicht ewig still warten, sondern als Fehler melden
        withTimeoutOrNull(30_000) { backupWrite.lock() } ?: return false
        try {
            return withContext(Dispatchers.IO) { writeTo(uri, bytes) }
        } finally {
            backupWrite.unlock()
        }
    }

    /** Neues Ziel: gleich schreiben. Was währenddessen dazukommt oder scheitert, holt die normale Auto-Sicherung nach. */
    suspend fun startAutoBackup(uri: Uri): Boolean {
        autoJob?.cancel()
        editSettings { it.copy(backupUri = uri.toString(), backupAt = 0, backupError = false) }
        prefs.edit().putBoolean("backupDirty", true).apply()
        val state = ++changes
        val bytes = backupBytes()
        return (bytes != null && writeBackup(uri, bytes)).also { backupDone(it, state) }
    }

    /** Nach Änderungen gesammelt (2 s Pause) in die gewählte Datei schreiben, lokal oder in der Cloud-App. */
    private fun scheduleAutoBackup() {
        val uri = settings.backupUri.ifBlank { return }
        if (backupKey == null) return
        changes++
        prefs.edit().putBoolean("backupDirty", true).apply() // überlebt das Ende der App, open() holt es nach
        autoJob?.cancel()
        autoJob = scope.launch {
            delay(2000)
            val bytes = backupBytes() ?: return@launch
            val state = changes
            backupDone(writeBackup(Uri.parse(uri), bytes), state)
        }
    }

    private fun backupDone(ok: Boolean, state: Int) {
        if (ok && state == changes) prefs.edit().putBoolean("backupDirty", false).apply()
        editSettings { it.copy(backupAt = if (ok) System.currentTimeMillis() else it.backupAt, backupError = !ok) }
    }

    /** Sofort schreiben, was noch in den 2 s Sammelzeit wartet (vor dem Sperren, solange der Schlüssel noch da ist). */
    private fun flushAutoBackup() {
        if (autoJob?.isActive != true) return
        autoJob?.cancel()
        val uri = Uri.parse(settings.backupUri.ifBlank { return })
        val bytes = backupBytes() ?: return
        val state = changes
        scope.launch { backupDone(writeBackup(uri, bytes), state) } // wartet, bis ein schon laufendes Schreiben fertig ist
    }

    /** "wt" kürzt die alte Datei (sonst bliebe bei kürzerem Inhalt ein Rest stehen); manche Cloud-Apps kennen nur "w". */
    fun writeTo(uri: Uri, bytes: ByteArray): Boolean = listOf("wt", "w").any { mode ->
        runCatching { appContext.contentResolver.openOutputStream(uri, mode)!!.use { it.write(bytes) } }.isSuccess
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** Eigener Name nur nach „Neu beginnen“, sonst [DEVICE]. */
    private fun alias() = aliasOf(lockJson, DEVICE)

    private fun deviceKey(alias: String) = keyStore().getKey(alias, null) as? SecretKey

    /** Beim Öffnen nie einen neuen Schlüssel anlegen: er überschriebe den alten, falls der nur gerade nicht erreichbar ist. */
    private fun openKey() = deviceKey(alias()) ?: throw java.security.UnrecoverableKeyException("device key")

    private fun newDeviceKey(alias: String): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build(),
        )
        return gen.generateKey()
    }
}

/** Name des Geräteschlüssels in lock.json; ohne Angabe gilt [default]. Geht er verloren, ist der Tresor nicht mehr lesbar. */
fun aliasOf(lock: JSONObject, default: String): String = lock.optString("alias", default)

fun putAlias(lock: JSONObject, alias: String, default: String): JSONObject = if (alias == default) lock else lock.put("alias", alias)

/** Fängt Fehler ab (der Schlüsselspeicher wirft auch ungeprüfte), aber nie den Abbruch der Coroutine. */
inline fun <T> guarded(run: () -> T, fail: () -> T): T =
    try { run() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { fail() }

/** Bis Android 10 liegt der alte Stand während des Schreibens nur als .bak da; AtomicFile holt ihn beim Lesen zurück. */
fun vaultExists(dir: File) = File(dir, "vault.bin").exists() || File(dir, "vault.bin.bak").exists()

/**
 * Beiseitelegen statt löschen: war der Fehler nur vorübergehend, lässt sich der alte Tresor noch retten. Mit Zeitstempel,
 * damit ein zweites Mal den ersten nicht überschreibt.
 */
fun setAside(dir: File, stamp: Long) {
    // Sperrdatei zuerst: endet die App dazwischen, bleibt es bei „nicht lesbar“, statt dass die Einrichtung sie überschreibt
    for (n in listOf("lock.json", "lock.json.bak", "vault.bin", "vault.bin.bak")) File(dir, n).let { if (it.exists()) it.renameTo(File(dir, "$n.$stamp.alt")) }
}

/** PIN/Passwort ohne Geheimnis heißt keine Sperre. Außerhalb von [Vault], damit ein Unit-Test ohne Android auskommt. */
fun lockType(type: Vault.Lock, hasSecret: Boolean): Vault.Lock = when (type) {
    Vault.Lock.Device -> Vault.Lock.Device
    Vault.Lock.Pin, Vault.Lock.Password -> if (hasSecret) type else Vault.Lock.None
    Vault.Lock.None -> Vault.Lock.None
}

/** Wartezeit nach [fails] Fehlversuchen: ab dem 5. 30 s, dann doppelt so lang, höchstens 15 min. */
fun lockoutMs(fails: Int): Long = if (fails < 5) 0L else minOf(15 * 60_000L, 30_000L shl minOf(fails - 5, 5))

/** Einstellungen ohne Geheimnisse (in SharedPreferences). */
data class Settings(
    val theme: Int = 0,            // 0 System, 1 Hell, 2 Dunkel
    val layout: Int = 0,           // 0 Liste, 1 Kompakt, 2 Kacheln
    val sort: Int = 0,             // 0 eigene Reihenfolge, 1 A–Z, 2 häufig genutzt
    val hide: Boolean = false,     // Codes erst nach Tippen zeigen
    val next: Boolean = true,      // nächsten Code klein daneben, wenn der aktuelle gleich abläuft
    val showName: Boolean = true,  // Kontoname unter dem Anbieter
    val autoLock: Int = 0,         // Sekunden im Hintergrund bis zur Sperre (0 = sofort)
    val shots: Boolean = false,    // Bildschirmfotos erlauben
    val backupUri: String = "",
    val backupAt: Long = 0,
    val backupError: Boolean = false,
    val group: String = "",        // gewählter Gruppen-Filter ("" = alle)
    val size: Int = 1,             // Größe der Karten: 0 klein, 1 normal, 2 groß
    val updates: Boolean = true,   // beim Öffnen nach App-Updates fragen (höchstens alle 3 Stunden)
    val webLogos: Boolean = false, // fehlende Logos neuer Konten von der Website des Dienstes laden
) {
    /** Faktor für Code, Symbol, Ring und Abstände der Karten. */
    val scale get() = when (size) { 0 -> 0.86f; 2 -> 1.2f; else -> 1f }

    fun save(p: SharedPreferences) = p.edit()
        .putInt("theme", theme).putInt("layout", layout).putInt("sort", sort).putBoolean("hide", hide).putBoolean("next", next)
        .putBoolean("showName", showName).putInt("autoLock", autoLock).putBoolean("shots", shots).putString("backupUri", backupUri)
        .putLong("backupAt", backupAt).putBoolean("backupError", backupError).putString("group", group).putInt("size", size).putBoolean("updates", updates).putBoolean("webLogos", webLogos).apply()

    companion object {
        fun load(p: SharedPreferences) = Settings(
            p.getInt("theme", 0), p.getInt("layout", 0), p.getInt("sort", 0), p.getBoolean("hide", false), p.getBoolean("next", true),
            p.getBoolean("showName", true), p.getInt("autoLock", 0), p.getBoolean("shots", false), p.getString("backupUri", "")!!,
            p.getLong("backupAt", 0), p.getBoolean("backupError", false), p.getString("group", "")!!,
            p.getInt("size", 1).coerceIn(0, 2), p.getBoolean("updates", true), p.getBoolean("webLogos", false),
        )
    }
}
