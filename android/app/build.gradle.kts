plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    // Screenshots für die README (nur Unit-Tests, nicht in der APK)
    id("app.cash.paparazzi")
}

android {
    namespace = "dev.hiarni.gimbo.auth"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.hiarni.gimbo.auth"
        minSdk = 26
        targetSdk = 35
        versionName = "0.1.6"
        // Aus der Version berechnet (0.4.7 -> 407): Android installiert nur höhere Nummern
        versionCode = versionName!!.split('.').map(String::toInt).let { (a, b, c) -> a * 10000 + b * 100 + c }
    }

    // Schlüssel nicht im Repo (lokal ~/.gradle/gradle.properties, bei GitHub als Secret); ohne ihn der Debug-Schlüssel.
    val gimboKey = providers.gradleProperty("gimboStoreFile").orNull
    signingConfigs {
        if (gimboKey != null) create("gimbo") {
            storeFile = file(gimboKey)
            storePassword = providers.gradleProperty("gimboStorePassword").get()
            keyAlias = "gimbo"
            keyPassword = storePassword
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.findByName("gimbo") ?: signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("gimbo") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        fatal += setOf("NewApi", "InlinedApi")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    // BiometricPrompt braucht eine FragmentActivity
    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.appcompat:appcompat:1.8.0") // Design für den Fingerabdruck-Dialog bis Android 9
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    // QR-Codes: Kamera und Erkennung laufen ganz auf dem Handy, ohne Google-Dienste
    val camerax = "1.7.0"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("com.google.zxing:core:3.6.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213") // org.json gibt es auf dem Handy, in Unit-Tests nur als Attrappe
}

// Unit-Tests nur für Debug
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = false }
}
// Das Zusammensetzen der README-Bilder braucht java.awt aus dem JDK, das Android sonst beim Kompilieren ausblendet
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (name.endsWith("UnitTestKotlin")) compilerOptions.noJdk.set(false)
}
tasks.withType<Test>().configureEach {
    file("src/test/snapshots").mkdirs()
    systemProperty("gimbo.docs", rootProject.layout.projectDirectory.dir("../docs").asFile.path)
    jvmArgs("-Dfile.encoding=UTF-8")
    outputs.upToDateWhen { false }
    testLogging { events("failed", "skipped"); showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// Changelog und Lizenztexte als Assets, damit „Was ist neu“ und die Lizenzseite offline gehen
abstract class DocAssets : DefaultTask() {
    @get:InputFile abstract val de: RegularFileProperty
    @get:InputFile abstract val en: RegularFileProperty
    @get:InputFile abstract val license: RegularFileProperty
    @get:InputFile abstract val apache: RegularFileProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun copy() {
        val dir = out.get().asFile
        de.get().asFile.copyTo(dir.resolve("changelog.de.md"), overwrite = true)
        en.get().asFile.copyTo(dir.resolve("changelog.en.md"), overwrite = true)
        license.get().asFile.copyTo(dir.resolve("licenses/GPL-3.0.txt"), overwrite = true)
        apache.get().asFile.copyTo(dir.resolve("licenses/Apache-2.0.txt"), overwrite = true)
    }
}
val docAssets = tasks.register<DocAssets>("docAssets") {
    val root = rootProject.layout.projectDirectory
    de.set(root.file("../CHANGELOG.md"))
    en.set(root.file("../CHANGELOG.en.md"))
    license.set(root.file("../LICENSE"))
    apache.set(root.file("../LICENSES/Apache-2.0.txt"))
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(docAssets, DocAssets::out) }
