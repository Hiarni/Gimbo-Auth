package dev.hiarni.gimbo.auth

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.security.DigestInputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.net.HttpURLConnection
import java.net.URL

// App-Update von GitHub wie bei Gimbo Air (Updater.kt), dort aus Gimbo Launcher übernommen.
// Läuft nur bei offener App (kein Hintergrunddienst) und lässt sich in den Einstellungen abschalten. Der Tresor geht nie
// ins Netz: hier wird nur die Release-Liste gelesen und die signierte APK geladen.

/** [signed]: Die Prüfsumme [sha256] trägt eine gültige Gimbo-Signatur (gemeinsamer Schlüssel aller Gimbo-Apps). */
data class UpdateInfo(val version: String, val url: String, val size: Long, val notes: List<String>, val sha256: String? = null, val signed: Boolean = false)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    /** Android will eine Bestätigung, konnte sie aber nicht zeigen (App war im Hintergrund): Tippen öffnet sie. */
    data class Confirm(val info: UpdateInfo, val intent: Intent) : UpdateState
    data class Failed(val message: String, val info: UpdateInfo?) : UpdateState
}

object Updater {
    private const val API = "https://api.github.com/repos/Hiarni/Gimbo-Auth/releases/latest"
    private const val EVERY = 3 * 60 * 60 * 1000L
    private const val ACTION = "dev.hiarni.gimbo.auth.UPDATE"

    /** Öffentlicher Gimbo-Release-Schlüssel (ECDSA P-256), derselbe wie am PC und in Gimbo Wall. Nie austauschen: sonst nimmt die App kein Update mehr an. */
    const val KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEY17IkfehibhVpfmGC4h0kt1b6QXaCzVynZzdr0Ibz7iSvvnkT+8VSGMuR5zUBccxXTsyIMCxtP+lw90BXVDVWg=="

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    fun infoOf(s: UpdateState): UpdateInfo? = when (s) {
        is UpdateState.Available -> s.info
        is UpdateState.Downloading -> s.info
        is UpdateState.Installing -> s.info
        is UpdateState.Confirm -> s.info
        is UpdateState.Failed -> s.info
        else -> null
    }

    private val busy get() = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing

    /** Gegen Doppeltippen: Prüfen und Laden laufen nie zweimal gleichzeitig. */
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Kurz bevor Androids Bestätigung erscheint (die App soll dafür nicht sperren). */
    @Volatile var onConfirm: () -> Unit = {}

    /** Beim Öffnen der App: höchstens alle 3 Stunden bei GitHub fragen (blockiert, im Thread aufrufen). */
    fun checkIfDue(ctx: Context) {
        val p = ctx.getSharedPreferences("auth", Context.MODE_PRIVATE)
        val age = System.currentTimeMillis() - p.getLong("updateChecked", 0)
        if (age in 0 until EVERY && state != UpdateState.Idle) return // nach einem Neustart der App einmal fragen, sonst alle 3 Stunden
        check(ctx)
    }

    /** Blockiert; im Thread aufrufen. */
    fun check(ctx: Context) {
        if (busy || !running.compareAndSet(false, true)) return
        try {
            val before = infoOf(state)
            state = UpdateState.Checking
            val info = runCatching { latest() }
            ctx.getSharedPreferences("auth", Context.MODE_PRIVATE).edit().putLong("updateChecked", System.currentTimeMillis()).apply()
            val found = info.getOrNull()
            state = when {
                info.isFailure -> before?.let { UpdateState.Available(it) } ?: UpdateState.Failed(
                    when (info.exceptionOrNull()?.message) {
                        "HTTP 403" -> t("GitHub fragt zu oft, später noch einmal", "Too many requests to GitHub, try again later")
                        "HTTP 404" -> t("Noch keine Version auf GitHub", "No version on GitHub yet")
                        else -> t("Keine Verbindung zu GitHub", "Can't reach GitHub")
                    }, null,
                )
                // Ein Release ohne gültige Gimbo-Signatur wird gar nicht erst angeboten
                found != null && found.signed && newer(BuildConfig.VERSION_NAME, found.version) -> UpdateState.Available(found)
                else -> UpdateState.UpToDate
            }
        } finally {
            running.set(false)
        }
    }

    /** Laden, prüfen, an Androids Installer geben (blockiert; im Thread aufrufen). */
    fun install(ctx: Context) {
        if (!running.compareAndSet(false, true)) return
        try {
            runCatching { installNow(ctx) }.onFailure { state = UpdateState.Failed(t("Update fehlgeschlagen", "Update failed"), infoOf(state)) }
        } finally {
            running.set(false)
        }
    }

    private fun installNow(ctx: Context) {
        val info = infoOf(state) ?: return
        if (state is UpdateState.Downloading || state is UpdateState.Installing || state is UpdateState.Confirm) return
        if (!info.signed) {
            state = UpdateState.Failed(t("Keine gültige Gimbo-Signatur: wird nicht installiert", "No valid Gimbo signature: won't be installed"), info)
            return
        }
        val app = ctx.applicationContext
        val file = File(File(app.cacheDir, "update").apply { mkdirs(); listFiles()?.forEach { it.delete() } }, "Gimbo-Auth.apk")
        state = UpdateState.Downloading(info, 0f)
        val ok = runCatching { download(info, file) }.isSuccess
        if (!ok) {
            state = UpdateState.Failed(t("Download fehlgeschlagen", "Download failed"), info)
            return
        }
        // Nur ein neueres Gimbo Auth; die Signatur prüft Android beim Installieren selbst (fremd signiert = abgelehnt)
        val pm = app.packageManager
        val archive = pm.getPackageArchiveInfo(file.path, 0)
        val installed = pm.getPackageInfo(app.packageName, 0)
        if (archive == null || archive.packageName != app.packageName ||
            PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)
        ) {
            file.delete()
            state = UpdateState.Failed(t("Die Datei ist kein gültiges Update", "The file isn't a valid update"), info)
            return
        }
        state = UpdateState.Installing(info)
        runCatching { commit(app, file) }.onFailure { state = UpdateState.Failed(t("Installation fehlgeschlagen", "Installation failed"), info) }
        file.delete() // die geladene APK bleibt nicht liegen
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Gimbo-Auth")
    }

    private fun latest(): UpdateInfo? {
        val c = open(API).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            kotlin.check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val root = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null
            val assets = root.optJSONArray("assets") ?: return null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
            val url = apk.getString("browser_download_url")
            kotlin.check(url.startsWith("https://")) { "url" }
            val tag = root.getString("tag_name")
            val body = root.optString("body")
            val name = apk.getString("name")
            val sha = apk.optString("digest").removePrefix("sha256:").lowercase().takeIf { it.length == 64 }
            return UpdateInfo(tag.removePrefix("v"), url, apk.optLong("size"), notes(body), sha, trusted(tag, name, sha, body))
        } finally {
            c.disconnect()
        }
    }

    /** Hauptpunkte aus dem versteckten Block der Release-Notizen: „- Deutsch · English“. */
    fun notes(body: String): List<String> = body.lines().map { it.trim() }.filter { it.startsWith("- ") && " · " in it }.map {
        val text = it.removePrefix("- ")
        val cut = text.lastIndexOf(" · ")
        t(text.substring(0, cut), text.substring(cut + 3))
    }

    /** Nur ein Paket genau dieser Version mit gültiger Signatur über seine Prüfsumme: eine alte Signatur trägt kein anderes Paket. */
    fun trusted(tag: String, name: String, sha: String?, body: String?, key: String = KEY) =
        sha != null && tag.isNotEmpty() && name.contains("-$tag", ignoreCase = true) && isSigned(body, name, sha, key)

    /**
     * Am Ende der Release-Notizen steht ein versteckter Block, eine Zeile je Paket: „<Name> <Signatur base64>“, signiert über
     * „<Name>\n<sha256 klein>“ (wie am PC). Die Signatur kommt aus .NET als r||s (64 Bytes), Java erwartet DER.
     */
    fun isSigned(notes: String?, name: String, sha: String, key: String = KEY): Boolean {
        val m = Regex("^${Regex.escape(name)} ([A-Za-z0-9+/]+={0,2})\\s*$", RegexOption.MULTILINE).find(notes ?: return false) ?: return false
        return runCatching {
            val raw = Base64.getDecoder().decode(m.groupValues[1])
            if (raw.size != 64) return false
            fun int(b: ByteArray): ByteArray {
                var i = 0
                while (i < b.size - 1 && b[i] == 0.toByte()) i++
                val v = b.copyOfRange(i, b.size)
                return if (v[0] < 0) byteArrayOf(0) + v else v
            }
            val r = int(raw.copyOfRange(0, 32))
            val s = int(raw.copyOfRange(32, 64))
            val seq = byteArrayOf(2, r.size.toByte()) + r + byteArrayOf(2, s.size.toByte()) + s
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key))))
                update("$name\n${sha.lowercase()}".toByteArray())
                verify(byteArrayOf(0x30, seq.size.toByte()) + seq)
            }
        }.getOrDefault(false)
    }

    /** „0.4.0“ < „0.10.0“: Teile als Zahlen vergleichen. */
    fun newer(current: String, latest: String): Boolean {
        val a = current.split('.').map { it.toIntOrNull() ?: 0 }
        val b = latest.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = b.getOrElse(i) { 0 } - a.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    private fun download(info: UpdateInfo, file: File) {
        val c = open(info.url)
        try {
            kotlin.check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val total = if (info.size > 0) info.size else c.contentLength.toLong()
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        if (pct != shown) {
                            shown = pct
                            state = UpdateState.Downloading(info, pct / 100f)
                        }
                    }
                }
            }
            kotlin.check(info.size <= 0 || file.length() == info.size) { "size" }
            // Die signierte Prüfsumme muss zur geladenen Datei passen, sonst nützt die Signatur nichts
            val md = MessageDigest.getInstance("SHA-256")
            DigestInputStream(file.inputStream(), md).use { val buf = ByteArray(64 * 1024); while (it.read(buf) >= 0) Unit }
            val sha = md.digest()
            kotlin.check(sha.joinToString("") { "%02x".format(it) } == info.sha256) { "sha256" }
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            c.disconnect()
        }
    }

    private fun commit(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            // Ab Android 12 darf sich eine App ohne erneute Rückfrage selbst aktualisieren (manche Hersteller fragen trotzdem)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Mutable, damit das System Status und Bestätigungs-Abfrage eintragen kann
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java).setAction(ACTION), flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Rückmeldung des Installers: Bestätigung öffnen oder Fehler zeigen. Erfolg beendet die App ohnehin (neue Version startet). */
    class UpdateReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                    // Merken: Aus dem Hintergrund blockiert Android das Öffnen still; dann öffnet ein Tippen auf die Karte sie
                    infoOf(state)?.let { state = UpdateState.Confirm(it, confirm) }
                    onConfirm()
                    runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                PackageInstaller.STATUS_SUCCESS -> Unit
                else -> state = UpdateState.Failed(t("Installation abgebrochen", "Installation cancelled"), infoOf(state))
            }
        }
    }
}
