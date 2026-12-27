package dev.hiarni.gimbo.auth

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.TextAutoSize

// Bedienelemente in gedämpfter Akzentfarbe; der Verlauf Indigo -> Lila -> Rosé nur für Wortmarke und Logo-Kreis.

val Indigo = Color(0xFF5B6CFF)
val Lilac = Color(0xFF9B5CFF)
val Rose = Color(0xFFFF6FAE)
val Mint = Color(0xFF3DDCB4)
val Coral = Color(0xFFF07A7A)
val Amber = Color(0xFFE0A030)
val AuthGradient = Brush.linearGradient(listOf(Indigo, Lilac, Rose))

private val Light = lightColorScheme(
    primary = Color(0xFF5560C8), primaryContainer = Color(0xFFE9EAFA), background = Color(0xFFF6F5FD), surface = Color.White, onPrimary = Color.White,
    onBackground = Color(0xFF14112B), onSurface = Color(0xFF14112B), onSurfaceVariant = Color(0xFF5E5A7E),
    outlineVariant = Color(0xFFE9E6F5), error = Color(0xFFD64545),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF9EA6F0), primaryContainer = Color(0xFF26274A), background = Color(0xFF0D0B1C), surface = Color(0xFF17142C), onPrimary = Color.White,
    onBackground = Color(0xFFF0EEFF), onSurface = Color(0xFFF0EEFF), onSurfaceVariant = Color(0xFFA29CC6),
    outlineVariant = Color(0xFF27223F), error = Color(0xFFF08A8A),
)

/** [theme]: 0 wie das System, 1 hell, 2 dunkel. */
@Composable
fun AuthTheme(theme: Int = 0, content: @Composable () -> Unit) {
    val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) Dark else Light) {
        // Eigene Druck-Rückmeldung: die Material-Welle zeichnet in LocalContentColor (Schwarz), im dunklen Design unsichtbar.
        CompositionLocalProvider(
            LocalIndication provides PressIndication(if (dark) Color.White.copy(alpha = 0.16f) else Color(0xFF16161D).copy(alpha = 0.10f)),
            content = content,
        )
    }
}

/** Schleier über dem Knopf, der auch bei kurzem Tippen sichtbar aufblitzt. */
private class PressIndication(val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, color)
    override fun equals(other: Any?) = other is PressIndication && other.color == color
    override fun hashCode() = color.hashCode()
}

private class PressNode(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
    private val level = Animatable(0f)
    private var anim: Job? = null

    override fun onAttach() {
        coroutineScope.launch {
            var pressed = 0
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> pressed++
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = maxOf(0, pressed - 1)
                    else -> return@collect
                }
                anim?.cancel()
                anim = launch {
                    if (pressed > 0) level.animateTo(1f, tween(70)) { invalidateDraw() }
                    else {
                        if (level.value < 1f) level.animateTo(1f, tween(60)) { invalidateDraw() }
                        level.animateTo(0f, tween(280)) { invalidateDraw() }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val v = level.value
        if (v > 0f) drawRect(color.copy(alpha = color.alpha * v))
    }
}

fun t(de: String, en: String) = if (Locale.getDefault().language == "de") de else en

/** Höchstbreite der Seiten wie Kalender und Galerie; Blätter und Dialoge schmaler. */
val PAGE = 720.dp
val SHEET = 560.dp

/** Mittige Spalte: füllt schmale Fenster, wächst auf breiten nur bis [max]. Bildlauf gehört außen herum, damit er über die volle Breite geht. */
fun Modifier.page(max: Dp = PAGE) = fillMaxWidth().wrapContentWidth().widthIn(max = max).fillMaxWidth()

/** Dialoge mit Eingabefeld: mit der Standardbreite kommen sie quer (Höhe unter ~500 dp) nie zur Ruhe (Fund Gimbo Kalender). */
val FieldDialog = DialogProperties(usePlatformDefaultWidth = false)
fun Modifier.fieldDialog() = padding(24.dp).widthIn(max = SHEET)

/** Seitenabstand für Listen, deren Inhalt mittig höchstens [max] breit sein soll. */
fun sidePad(width: Dp, max: Dp, min: Dp = 16.dp) = if (width > max) (width - max) / 2 + min else min

/** Systemleisten und Kamera-Aussparung (Notch); die Tastatur regelt jede Seite selbst. */
val SafeBars: WindowInsets @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** Wenig Höhe, z. B. Handy quer: niedrigere Kopfzeile, kleinere Tasten. */
@Composable
fun isLow() = windowDp().height < 480.dp

/** Kleine Handys und schmale Falt-Handys: Tastenfeld in voller Größe passt nicht unter den Text. */
@Composable
fun isSmall() = windowDp().let { it.height < 700.dp || it.width < 320.dp }

@Composable
private fun windowDp(): DpSize = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.let { DpSize(it.width.toDp(), it.height.toDp()) } }

/** Zweispaltig statt untereinander: zu niedrig für alles in einer Spalte, auch bei kleinen Handys quer. */
@Composable
fun isSide() = isLow() && windowDp().width >= 480.dp

fun fmtWhen(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))

// Material-Pfade, 24 × 24

fun icon(path: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()

object Ic {
    val Plus = icon("M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val Search = icon("M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z")
    val Settings = icon("M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z")
    val Close = icon("M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z")
    val Back = icon("M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z")
    val Check = icon("M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Edit = icon("M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z")
    val Trash = icon("M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z")
    val Copy = icon("M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z")
    val Refresh = icon("M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z")
    val Qr = icon("M9.5,6.5v3h-3v-3H9.5M11,5H5v6h6V5L11,5zM9.5,14.5v3h-3v-3H9.5M11,13H5v6h6V13L11,13zM17.5,6.5v3h-3v-3H17.5M19,5h-6v6h6V5L19,5zM13,13h1.5v1.5H13V13zM14.5,14.5H16V16h-1.5V14.5zM16,13h1.5v1.5H16V13zM13,16h1.5v1.5H13V16zM14.5,17.5H16V19h-1.5V17.5zM16,16h1.5v1.5H16V16zM17.5,14.5H19V16h-1.5V14.5zM17.5,17.5H19V19h-1.5V17.5zM22,7h-2V4h-3V2h5V7zM22,22v-5h-2v3h-3v2H22zM2,22h5v-2H4v-3H2V22zM2,2v5h2V4h3V2H2z")
    val Chevron = icon("M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z")
    val Image = icon("M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z")
    val Keyboard = icon("M20,5H4c-1.1,0 -1.99,0.9 -1.99,2L2,17c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM11,8h2v2h-2V8zM11,11h2v2h-2v-2zM8,8h2v2H8V8zM8,11h2v2H8v-2zM7,13H5v-2h2v2zM7,10H5V8h2v2zM16,17H8v-2h8v2zM16,13h-2v-2h2v2zM16,10h-2V8h2v2zM19,13h-2v-2h2v2zM19,10h-2V8h2v2z")
    val Shield = icon("M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zM10,17l-4,-4 1.41,-1.41L10,14.17l6.59,-6.59L18,9l-8,8z")
    val Lock = icon("M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z")
    val Eye = icon("M12,4.5C7,4.5 2.73,7.61 1,12c1.73,4.39 6,7.5 11,7.5s9.27,-3.11 11,-7.5c-1.73,-4.39 -6,-7.5 -11,-7.5zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5zM12,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3 -1.34,-3 -3,-3z")
    val Drag = icon("M20,9H4v2h16V9zM4,15h16v-2H4v2z")
    val Backup = icon("M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM14,13v4h-4v-4H7l5,-5 5,5h-3z")
    val Restore = icon("M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8H12z")
    val Palette = icon("M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z")
    val List = icon("M3,14h4v-4H3v4zM3,19h4v-4H3v4zM3,9h4V5H3v4zM8,14h13v-4H8v4zM8,19h13v-4H8v4zM8,5v4h13V5H8z")
    val Grid = icon("M3,3v8h8V3H3zM9,9H5V5h4V9zM3,13v8h8v-8H3zM9,19H5v-4h4V19zM13,3v8h8V3H13zM19,9h-4V5h4V9zM13,13v8h8v-8H13zM19,19h-4v-4h4V19z")
    val Pin = icon("M16,9V4l1,0c0.55,0 1,-0.45 1,-1v0c0,-0.55 -0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3v0c0,0.55 0.45,1 1,1l1,0v5c0,1.66 -1.34,3 -3,3h0v2h5.97v7l1,1l1,-1v-7H19v-2h0C17.34,12 16,10.66 16,9z")
    val Backspace = icon("M22,3H7c-0.69,0 -1.23,0.35 -1.59,0.88L0,12l5.41,8.11c0.36,0.53 0.9,0.89 1.59,0.89h15c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM19,15.59L17.59,17 14,13.41 10.41,17 9,15.59 12.59,12 9,8.41 10.41,7 14,10.59 17.59,7 19,8.41 15.41,12 19,15.59z")
    val Flash = icon("M7,2v11h3v9l7,-12h-4l4,-8z")
    val Sort = icon("M3,18h6v-2H3v2zM3,6v2h18V6H3zM3,13h12v-2H3v2z")
    val Info = icon("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM13,17h-2v-6h2v6zM13,9h-2V7h2v2z")

    // Für Einträge (allgemein, keine Markenzeichen)
    val Mail = icon("M20,4H4c-1.1,0 -1.99,0.9 -1.99,2L2,18c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2zM20,8l-8,5 -8,-5V6l8,5 8,-5v2z")
    val Download = icon("M5,20h14v-2H5v2zM19,9h-4V3H9v6H5l7,7 7,-7z")
    val Globe = icon("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM11,19.93c-3.95,-0.49 -7,-3.85 -7,-7.93 0,-0.62 0.08,-1.21 0.21,-1.79L9,15v1c0,1.1 0.9,2 2,2v1.93zM17.9,17.39c-0.26,-0.81 -1,-1.39 -1.9,-1.39h-1v-3c0,-0.55 -0.45,-1 -1,-1L8,12v-2h2c0.55,0 1,-0.45 1,-1L11,7h2c1.1,0 2,-0.9 2,-2v-0.41c2.93,1.19 5,4.06 5,7.41 0,2.08 -0.8,3.97 -2.1,5.39z")
    val Cloud = icon("M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96z")
    val Game = icon("M21.58,16.09l-1.09,-7.66C20.21,6.46 18.52,5 16.53,5H7.47C5.48,5 3.79,6.46 3.51,8.43l-1.09,7.66C2.2,17.63 3.39,19 4.94,19c0.68,0 1.32,-0.27 1.8,-0.75L9,16h6l2.25,2.25c0.48,0.48 1.13,0.75 1.8,0.75C20.61,19 21.8,17.63 21.58,16.09zM11,11H9v2H8v-2H6v-1h2V8h1v2h2V11zM15,10c-0.55,0 -1,-0.45 -1,-1c0,-0.55 0.45,-1 1,-1s1,0.45 1,1C16,9.55 15.55,10 15,10zM17,13c-0.55,0 -1,-0.45 -1,-1c0,-0.55 0.45,-1 1,-1s1,0.45 1,1C18,12.55 17.55,13 17,13z")
    val Cart = icon("M7,18c-1.1,0 -1.99,0.9 -1.99,2S5.9,22 7,22s2,-0.9 2,-2 -0.9,-2 -2,-2zM1,2v2h2l3.6,7.59 -1.35,2.45c-0.16,0.28 -0.25,0.61 -0.25,0.96 0,1.1 0.9,2 2,2h12v-2H7.42c-0.14,0 -0.25,-0.11 -0.25,-0.25l0.03,-0.12 0.9,-1.63h7.45c0.75,0 1.41,-0.41 1.75,-1.03l3.58,-6.49c0.08,-0.14 0.12,-0.31 0.12,-0.48 0,-0.55 -0.45,-1 -1,-1H5.21l-0.94,-2H1zM17,18c-1.1,0 -1.99,0.9 -1.99,2s0.89,2 1.99,2 2,-0.9 2,-2 -0.9,-2 -2,-2z")
    val Bank = icon("M4,10v7h3v-7H4zM10,10v7h3v-7h-3zM2,22h19v-3H2v3zM16,10v7h3v-7h-3zM11.5,1L2,6v2h19V6l-9.5,-5z")
    val Work = icon("M20,6h-4V4c0,-1.11 -0.89,-2 -2,-2h-4c-1.11,0 -2,0.89 -2,2v2H4c-1.11,0 -1.99,0.89 -1.99,2L2,19c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V8c0,-1.11 -0.89,-2 -2,-2zM14,6h-4V4h4v2z")
    val Chat = icon("M20,2H4c-1.1,0 -1.99,0.9 -1.99,2L2,22l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zM6,9h12v2H6V9zM14,14H6v-2h8v2zM18,8H6V6h12v2z")
    val Key = icon("M12.65,10C11.83,7.67 9.61,6 7,6c-3.31,0 -6,2.69 -6,6s2.69,6 6,6c2.61,0 4.83,-1.67 5.65,-4H17v4h4v-4h2v-4H12.65zM7,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z")
    val Home = icon("M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z")
    val Star = icon("M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z")
    val Code = icon("M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6 6,6 1.4,-1.4zM14.6,16.6l4.6,-4.6 -4.6,-4.6L16,6l6,6 -6,6 -1.4,-1.4z")
    val Server = icon("M20,13H4c-0.55,0 -1,0.45 -1,1v6c0,0.55 0.45,1 1,1h16c0.55,0 1,-0.45 1,-1v-6c0,-0.55 -0.45,-1 -1,-1zM7,19c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM20,3H4c-0.55,0 -1,0.45 -1,1v6c0,0.55 0.45,1 1,1h16c0.55,0 1,-0.45 1,-1V4c0,-0.55 -0.45,-1 -1,-1zM7,9c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z")
    val Music = icon("M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z")
    val School = icon("M5,13.18v4L12,21l7,-3.82v-4L12,17l-7,-3.82zM12,3L1,9l11,6 9,-4.91V17h2V9L12,3z")
    val Heart = icon("M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z")
    val Plane = icon("M21,16v-2l-8,-5V3.5c0,-0.83 -0.67,-1.5 -1.5,-1.5S10,2.67 10,3.5V9l-8,5v2l8,-2.5V19l-2,1.5V22l3.5,-1 3.5,1v-1.5L13,19v-5.5l8,2.5z")
    val Camera = icon("M12,15.2A3.2,3.2 0,1 0,12 8.8a3.2,3.2 0,1 0,0 6.4zM9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9z")

    val glyphs = linkedMapOf(
        "mail" to Mail, "cloud" to Cloud, "game" to Game, "cart" to Cart, "bank" to Bank, "work" to Work,
        "chat" to Chat, "key" to Key, "home" to Home, "code" to Code, "server" to Server, "music" to Music,
        "school" to School, "heart" to Heart, "plane" to Plane, "camera" to Camera, "star" to Star, "shield" to Shield,
    )
}

/** Kräftig genug für weiße Schrift, in hell und dunkel. */
val PALETTE = listOf(
    Color(0xFF5B6CFF), Color(0xFF9B5CFF), Color(0xFFE0569B), Color(0xFFF0605A), Color(0xFFF08C2E), Color(0xFFD9A514),
    Color(0xFF3BB56A), Color(0xFF17A89A), Color(0xFF2196D3), Color(0xFF4A5B7A), Color(0xFF8D6E63), Color(0xFF2C2A3A),
)

/** Selbst gewählt, sonst Markenfarbe des Logos, sonst aus dem Namen. */
fun Entry.tint(brand: Brands.Brand? = brand()): Color = when {
    color in PALETTE.indices -> PALETTE[color]
    brand != null -> Color(brand.color)
    else -> PALETTE[Math.floorMod(title.lowercase().hashCode(), PALETTE.size)]
}

private val logos = android.util.LruCache<String, ImageVector>(80)

/** Liest beim ersten Mal eine Datei: nur im Hintergrund aufrufen, in der Oberfläche [rememberLogo]. */
fun logo(slug: String): ImageVector? = logos[slug] ?: Brands.path(slug)?.let { p -> runCatching { icon(p) }.getOrNull() }?.also { logos.put(slug, it) }

/** Sofort aus dem Zwischenspeicher, sonst im Hintergrund geladen (die Liste ruckelt nicht). */
@Composable
fun rememberLogo(slug: String?): ImageVector? {
    var vec by remember(slug) { mutableStateOf(slug?.let { logos[it] }) }
    LaunchedEffect(slug) { if (vec == null && slug != null) vec = withContext(Dispatchers.IO) { logo(slug) } }
    return vec
}

/** Weiß auf dunklen, fast schwarz auf hellen Markenfarben (z. B. Snapchat-Gelb). */
fun onTint(bg: Color): Color = if (bg.luminance() > 0.55f) Color(0xFF16161D) else Color.White

@Composable
fun Orb(icon: ImageVector, size: Dp = 52.dp, halo: Boolean = true) {
    Box(
        Modifier.size(size + if (halo) 16.dp else 0.dp).clip(CircleShape)
            .background(if (halo) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(AuthGradient), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.46f))
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surface)
            .border(1.dp, c.outlineVariant, RoundedCornerShape(24.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding),
    ) { content() }
}

@Composable
fun AuthButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .then(if (primary) Modifier.background(if (enabled) c.primary else c.outlineVariant) else Modifier)
            .clickable(enabled = enabled, onClick = onClick).padding(15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (primary && enabled) c.onPrimary else c.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun Pill(text: String, on: Boolean = false, choice: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Text(
        text, fontSize = 13.sp, color = if (on) c.primary else c.onSurface, maxLines = 1, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) c.primaryContainer else c.outlineVariant)
            // Auswahl: Bedienungshilfen sagen „ausgewählt“ an, die Farbe allein hört niemand
            .then(if (choice) Modifier.selectable(on, role = Role.RadioButton, onClick = onClick) else Modifier.clickable(onClick = onClick)).padding(12.dp, 7.dp),
    )
}

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, max: Dp = PAGE, actions: (@Composable () -> Unit)? = null) {
    val low = isLow()
    Row(Modifier.page(max).padding(if (onBack != null) 12.dp else 24.dp, if (low) 10.dp else 22.dp, 18.dp, if (low) 8.dp else 14.dp), verticalAlignment = Alignment.Bottom) {
        if (onBack != null) {
            RoundAction(Ic.Back, t("Zurück", "Back"), onClick = onBack)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                "GIMBO AUTH", style = TextStyle(brush = AuthGradient, fontSize = 11.sp, letterSpacing = 2.6.sp, fontWeight = FontWeight.Bold),
                maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(7.sp, 11.sp, 0.5.sp),
            )
            Spacer(Modifier.height(2.dp))
            Text(title, fontSize = if (low) 25.sp else 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions?.let { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { it() } }
    }
}

@Composable
fun RoundAction(icon: ImageVector, label: String, primary: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .then(if (primary) Modifier.background(c.primary) else Modifier.background(c.surface).border(1.dp, c.outlineVariant, CircleShape))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (primary) Color.White else c.onSurface, modifier = Modifier.size(20.dp)) }
}

@Composable
fun AuthSwitch(label: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp, 28.dp).clip(RoundedCornerShape(99.dp))
            .then(if (on) Modifier.background(c.primary) else Modifier.border(1.5.dp, c.onSurfaceVariant, RoundedCornerShape(99.dp)))
            .toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = label }.padding(horizontal = if (on) 4.dp else 6.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(if (on) 20.dp else 14.dp).clip(CircleShape).background(if (on) c.onPrimary else c.onSurfaceVariant)) }
}

@Composable
fun Confirm(title: String, text: String, ok: String, onOk: () -> Unit, onCancel: () -> Unit) {
    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(28.dp),
        containerColor = c.surface,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(text, color = c.onSurfaceVariant, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onOk) { Text(ok, color = Coral, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onCancel) { Text(t("Abbrechen", "Cancel"), color = c.onSurface) } },
    )
}

@Composable
fun Centered(content: @Composable () -> Unit, buttons: @Composable () -> Unit) {
    // Handy quer: Text links, Knöpfe rechts, sonst verdecken die Knöpfe den Text
    if (isSide()) Row(Modifier.fillMaxSize().page(1000.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        CenteredScroll(Modifier.weight(1f)) { content() }
        Spacer(Modifier.width(32.dp))
        CenteredScroll(Modifier.weight(0.8f)) { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { buttons() } }
    } else FillScroll(Modifier.fillMaxSize().page(SHEET)) {
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(28.dp, 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(20.dp, 0.dp, 20.dp, 26.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { buttons() }
    }
}

/** Füllt die Höhe (weight wirkt), blättert aber als Ganzes, wenn der Platz nicht reicht: nichts verschwindet hinter den Knöpfen. */
@Composable
fun FillScroll(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(modifier) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight), horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

/** Mittig, blättert aber, wenn der Platz nicht reicht. */
@Composable
fun CenteredScroll(modifier: Modifier, content: @Composable () -> Unit) = BoxWithConstraints(modifier) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
fun BigText(title: String, sub: String) {
    val c = MaterialTheme.colorScheme
    Spacer(Modifier.height(22.dp))
    Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.onBackground, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text(sub, fontSize = 14.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
fun GroupTitle(text: String) = Text(
    text.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp, 10.dp, 24.dp, 0.dp),
)

@Composable
fun SettingRow(
    icon: ImageVector, title: String, sub: String, action: String? = null, onClick: () -> Unit = {},
    warn: Boolean = false, below: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null,
) = Card(Modifier.padding(horizontal = 16.dp), onClick = if (action != null) onClick else null) {
    val c = MaterialTheme.colorScheme
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (warn) Coral else MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = if (warn) Coral else c.onSurfaceVariant)
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            Pill(action, onClick = onClick)
        }
        end?.let {
            Spacer(Modifier.width(8.dp))
            it()
        }
    }
    below?.let {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(start = 36.dp)) { it() }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choice(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, s -> Pill(s, i == selected, choice = true) { onSelect(i) } }
    }
}

/** Durchsichtige Ecken: ein Symbol oder Logo, kein Foto. */
fun isGlyph(b: android.graphics.Bitmap): Boolean {
    if (!b.hasAlpha()) return false
    val w = b.width - 1
    val h = b.height - 1
    return listOf(b.getPixel(0, 0), b.getPixel(w, 0), b.getPixel(0, h), b.getPixel(w, h)).count { (it ushr 24) < 128 } >= 2
}

@Composable
fun Avatar(e: Entry, size: Dp) {
    val brand = remember(e.icon, e.issuer) { e.brand() }
    val vec = rememberLogo(brand?.slug)
    // Ein Foto füllt den Kreis, ein Symbol mit durchsichtigem Rand (PNG, ICO) wird eingepasst
    val pic = remember(e.icon) {
        if (e.icon.startsWith("i:")) runCatching {
            val b = Crypt.unb64(e.icon.substring(2))
            BitmapFactory.decodeByteArray(b, 0, b.size)?.let { it.asImageBitmap() to isGlyph(it) }
        }.getOrNull() else null
    }
    val bmp = pic?.first
    val bg = if (bmp != null) Color.White else e.tint(brand)
    val fg = onTint(bg)
    Box(
        Modifier.size(size).clip(CircleShape).background(bg)
            .then(if (bg.luminance() > 0.85f) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val glyph = if (e.icon.startsWith("g:")) Ic.glyphs[e.icon.substring(2)] else null
        when {
            bmp != null && pic.second -> Image(bmp, null, Modifier.size(size * 0.62f), contentScale = ContentScale.Fit)
            bmp != null -> Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            vec != null -> Icon(vec, brand?.title, tint = fg, modifier = Modifier.size(size * 0.5f))
            brand != null -> Unit // Logo lädt gerade: nur die Markenfarbe, kein Buchstabe, der gleich wieder verschwindet
            glyph != null -> Icon(glyph, null, tint = fg, modifier = Modifier.size(size * 0.5f))
            else -> Text(
                if (e.icon.startsWith("t:")) e.icon.substring(2) else initial(e.title),
                color = fg, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp, maxLines = 1,
            )
        }
    }
}

/** Liest die Uhr nur beim Zeichnen ([now]): sonst würde die Liste 60-mal je Sekunde neu aufgebaut. */
@Composable
fun TimerRing(period: Int, now: () -> Long, size: Dp = 26.dp, seconds: Int? = null) {
    val c = MaterialTheme.colorScheme
    // Wächst mit dem Ring, nicht mit der Schriftgröße des Handys: sonst ragt die Zahl hinaus
    val digits = with(LocalDensity.current) { (size * 0.36f).toSp() }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val left = Otp.remaining(now(), period)
            val w = this.size.minDimension * 0.13f
            val box = Size(this.size.width - w, this.size.height - w)
            val tl = Offset(w / 2, w / 2)
            drawArc(c.outlineVariant, 0f, 360f, false, tl, box, style = Stroke(w))
            drawArc(
                if (left * period <= 5f) Coral else c.primary, -90f, -360f * left, false, tl, box,
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        if (seconds != null) Text("$seconds", fontSize = digits, lineHeight = digits, color = c.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun UpdateCard(state: UpdateState, onInstall: () -> Unit) {
    val info = Updater.infoOf(state) ?: return
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 10.dp).clip(RoundedCornerShape(22.dp)).background(c.primaryContainer).padding(14.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Download, null, tint = c.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Update ${info.version} ist da", "Update ${info.version} is here"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
            Text(
                when (state) {
                    is UpdateState.Downloading -> t("Lädt … ${(state.progress * 100).toInt()} %", "Downloading … ${(state.progress * 100).toInt()} %")
                    is UpdateState.Installing -> t("Wird installiert …", "Installing …")
                    is UpdateState.Confirm -> t("Wartet auf deine Bestätigung", "Waiting for your confirmation")
                    is UpdateState.Failed -> state.message
                    else -> info.notes.firstOrNull() ?: ""
                },
                fontSize = 12.sp, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (state is UpdateState.Available || state is UpdateState.Failed || state is UpdateState.Confirm) {
            Spacer(Modifier.width(10.dp))
            Text(
                if (state is UpdateState.Confirm) t("Bestätigen", "Confirm") else t("Installieren", "Install"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(c.primary).clickable(onClick = onInstall).padding(14.dp, 8.dp),
            )
        }
    }
}

@Composable
fun ChangelogCard(entries: List<ChangelogEntry>, initiallyOpen: Set<String> = emptySet()) {
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(initiallyOpen) }
    var older by remember { mutableStateOf(false) }
    Card(Modifier.padding(horizontal = 16.dp)) {
        Column {
            Text(t("Was ist neu", "What's new"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
            Spacer(Modifier.height(4.dp))
            entries.take(if (older) entries.size else 1).forEachIndexed { i, e ->
                val on = e.version in open
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = if (on) open - e.version else open + e.version }
                        .padding(start = if (i == 0) 0.dp else 18.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Chevron, null, tint = if (on) c.primary else c.onSurfaceVariant, modifier = Modifier.size(18.dp).rotate(if (on) 90f else 0f))
                    Spacer(Modifier.width(8.dp))
                    Text(e.version, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.onSurface)
                    if (!on) {
                        Spacer(Modifier.width(10.dp))
                        Text(e.points.firstOrNull() ?: e.fixes.firstOrNull() ?: "", fontSize = 12.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (on) Column(Modifier.padding(start = if (i == 0) 26.dp else 44.dp, bottom = 8.dp)) {
                    e.points.forEach { Text("✓  $it", fontSize = 12.5.sp, color = c.onSurface, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    if (e.fixes.isNotEmpty()) {
                        Text(
                            if (e.fixes.size == 1) t("1 Fehlerbehebung", "1 bug fix") else t("${e.fixes.size} Fehlerbehebungen", "${e.fixes.size} bug fixes"),
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                        e.fixes.forEach { Text("•  $it", fontSize = 12.sp, color = c.onSurfaceVariant, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 1.dp)) }
                    }
                }
                if (i == 0 && entries.size > 1) Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(12.dp)).clickable { older = !older }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Chevron, null, tint = if (older) c.primary else c.onSurfaceVariant, modifier = Modifier.size(18.dp).rotate(if (older) 90f else 0f))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Frühere Versionen", "Earlier versions"), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text("${entries.size - 1}", fontSize = 12.sp, color = c.onSurfaceVariant)
                }
            }
        }
    }
}
