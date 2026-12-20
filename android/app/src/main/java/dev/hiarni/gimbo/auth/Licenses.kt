package dev.hiarni.gimbo.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Lizenztexte sind auf 80 Zeichen umbrochen: Absätze zu einer Zeile zusammenziehen (Folgezeilen sind oft weniger eingerückt), Überschriften und Aufzählungen behalten ihre Zeile. */
internal fun reflowLicense(text: String): String {
    val marker = Regex("""^(\d+\.|\(?[a-z0-9]{1,3}\)|[-*=]).*""")
    val out = mutableListOf<StringBuilder>()
    var previous = ""
    for (raw in text.replace("\r\n", "\n").trimEnd().lines()) {
        val content = raw.trim()
        if (content.isEmpty()) out += StringBuilder()
        else if (out.isNotEmpty() && out.last().isNotEmpty() && previous.length >= 45 && !marker.matches(content)) out.last().append(' ').append(content)
        else out += StringBuilder(content)
        previous = raw.trimEnd()
    }
    return out.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
}

/** Die vollen Texte werden erst beim Aufklappen geladen. */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header(t("Open-Source-Lizenzen", "Open-source licenses"), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    t("Gimbo Auth ist freie Software unter der GNU General Public License 3.0: Du darfst es nutzen, ändern und weitergeben, veränderte Fassungen aber nur mit Quellcode unter derselben Lizenz. Ohne Gewähr. Versionen bis 0.1.4 stehen unter MIT.",
                        "Gimbo Auth is free software under the GNU General Public License 3.0: you may use, change and share it, but modified versions only with source code under the same license. No warranty. Versions up to 0.1.4 are under MIT."),
                    fontSize = 13.sp, color = c.onSurfaceVariant, lineHeight = 18.sp,
                )
            }
            GroupTitle(t("Enthaltene Bibliotheken", "Included libraries"))
            Card(Modifier.padding(horizontal = 16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((name, terms) in listOf(
                        "AndroidX Activity, AppCompat, Biometric, Core, Fragment, Lifecycle" to "Apache-2.0 · © The Android Open Source Project",
                        "Jetpack Compose (UI, Foundation, Material 3)" to "Apache-2.0 · © The Android Open Source Project",
                        "CameraX" to "Apache-2.0 · © The Android Open Source Project",
                        "ZXing Core" to "Apache-2.0 · © ZXing authors",
                        t("Kotlin-Standardbibliothek, Coroutines", "Kotlin standard library, coroutines") to "Apache-2.0 · © JetBrains s.r.o.",
                        "Simple Icons" to t("CC0 · gemeinfrei; Marken gehören ihren Inhabern", "CC0 · public domain; brands belong to their owners"),
                    )) Column {
                        Text(name, color = c.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(terms, color = c.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
            GroupTitle(t("Lizenztexte", "License texts"))
            Card(Modifier.padding(horizontal = 16.dp), padding = 8.dp) {
                Column {
                    for ((file, name) in listOf("GPL-3.0.txt" to "GNU General Public License 3.0", "Apache-2.0.txt" to "Apache License 2.0")) {
                        val on = open == file
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = if (on) null else file }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Ic.Chevron, null, tint = if (on) c.primary else c.onSurfaceVariant, modifier = Modifier.size(18.dp).rotate(if (on) 90f else 0f))
                            Spacer(Modifier.width(8.dp))
                            Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
                        }
                        if (on) {
                            val text = remember(file) { runCatching { reflowLicense(ctx.assets.open("licenses/$file").bufferedReader().use { it.readText() }) }.getOrDefault("") }
                            SelectionContainer { Text(text, color = c.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) }
                        }
                    }
                }
            }
        }
    }
}
