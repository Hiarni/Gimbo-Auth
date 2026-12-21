package dev.hiarni.gimbo.auth

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object Qr {
    private fun reader(hard: Boolean) = MultiFormatReader().apply {
        setHints(buildMap {
            put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
            if (hard) put(DecodeHintType.TRY_HARDER, true)
        })
    }

    private fun decode(src: LuminanceSource, hard: Boolean): String? {
        val r = reader(hard)
        return runCatching { r.decodeWithState(BinaryBitmap(HybridBinarizer(src))).text }.getOrNull()
            ?: if (hard) runCatching { r.decodeWithState(BinaryBitmap(HybridBinarizer(src.invert()))).text }.getOrNull() else null // helle Codes auf dunklem Grund
    }

    fun fromLuminance(y: ByteArray, w: Int, h: Int): String? = decode(PlanarYUVLuminanceSource(y, w, h, 0, 0, w, h, false), false)

    /** Gründlicher, weil es nur einmal läuft. */
    fun fromBitmap(b: Bitmap): String? {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return decode(RGBLuminanceSource(b.width, b.height, px), true)
    }
}

/** Die Kamera läuft nur, solange der Scanner offen ist; nur das neueste Bild wird geprüft, danach stoppt sie sofort. */
@Composable
fun ScanScreen(onResult: (String) -> Unit, onImage: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked++ }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) Camera(onResult)
        else {
            // Nach „Nicht mehr fragen“ zeigt Android keinen Dialog mehr: dann in die App-Einstellungen
            val blocked = asked > 0 && !(ctx as Activity).shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            Column(Modifier.align(Alignment.Center).widthIn(max = SHEET).verticalScroll(rememberScrollState()).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Orb(Ic.Camera, 56.dp)
                Spacer(Modifier.height(20.dp))
                Text(t("Kamera für den QR-Code", "Camera for the QR code"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    t("Gimbo Auth nutzt die Kamera nur zum Lesen des QR-Codes, solange dieser Bildschirm offen ist. Bilder werden nicht gespeichert.",
                        "Gimbo Auth uses the camera only to read the QR code while this screen is open. No pictures are saved."),
                    color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                AuthButton(if (blocked) t("In den Einstellungen erlauben", "Allow in settings") else t("Kamera erlauben", "Allow camera")) {
                    if (blocked) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
                    else ask.launch(Manifest.permission.CAMERA)
                }
            }
        }
        Row(Modifier.statusBarsPadding().padding(16.dp)) { Dark(Ic.Close, t("Schließen", "Close"), onClose) }
        // Handy quer: rechts neben den Rahmen, unten läge der Knopf auf dem Hinweis
        val side = isSide()
        Row(
            Modifier.align(if (side) Alignment.CenterEnd else Alignment.BottomCenter).navigationBarsPadding().padding(end = if (side) 28.dp else 0.dp, bottom = if (side) 0.dp else 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onImage).padding(18.dp, 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.Image, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Aus Bild", "From image"), color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    // Nach dem Erlauben in den Systemeinstellungen neu prüfen
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

@Composable
private fun Dark(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = Box(
    Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(onClickLabel = label, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp)) }

@Composable
private fun Camera(onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    val done = remember { AtomicBoolean(false) }
    val exec = remember { Executors.newSingleThreadExecutor() }
    val view = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(ctx)
        var disposed = false
        future.addListener({
            // Scanner schon zu, bevor die Kamera bereit war: nichts mehr binden
            if (disposed) return@addListener
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            // 1280 × 720 reicht für jeden QR-Code auf einem Bildschirm und spart Rechenzeit und Akku
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(exec) { img ->
                img.use {
                    if (done.get()) return@use
                    val p = it.planes[0]
                    val w = it.width
                    val h = it.height
                    val buf = p.buffer
                    val y = ByteArray(w * h)
                    if (p.rowStride == w) buf.get(y, 0, w * h)
                    else for (r in 0 until h) { buf.position(r * p.rowStride); buf.get(y, r * w, w) }
                    val text = Qr.fromLuminance(y, w, h)
                    if (text != null && done.compareAndSet(false, true)) ContextCompat.getMainExecutor(ctx).execute { onResult(text) }
                }
            }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            disposed = true
            if (future.isDone) runCatching { future.get().unbindAll() } // nie auf die Kamera warten (blockiert sonst die Oberfläche)
            exec.shutdown()
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(if (isLow()) 190.dp else 250.dp).border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(34.dp)))
            Spacer(Modifier.height(if (isLow()) 10.dp else 18.dp))
            Text(
                t("QR-Code in den Rahmen halten", "Hold the QR code inside the frame"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(14.dp, 7.dp),
            )
        }
        if (camera?.cameraInfo?.hasFlashUnit() == true) Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)) {
            Dark(Ic.Flash, t("Licht", "Light")) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
        }
    }
}
