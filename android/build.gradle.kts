// AGP 9 bringt Kotlin selbst mit (kein org.jetbrains.kotlin.android mehr); das Compose-Plugin legt die Kotlin-Version fest
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("app.cash.paparazzi") version "2.0.0-alpha06" apply false
}
