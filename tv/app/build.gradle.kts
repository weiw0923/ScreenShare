plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// unified version, single source of truth at repo root
import java.io.File
import java.util.Base64
import java.util.Properties

val ver = Properties().apply {
    val candidates = listOf(
        file("../../version.properties"),   // app/ -> github/ (repo root)
        rootProject.file("../../version.properties")
    )
    val f = candidates.firstOrNull { it.exists() }
        ?: error("version.properties not found in any of: " + candidates.map { it.absolutePath })
    f.inputStream().use { load(it) }
}

// ---- release signing -------------------------------------------------------
// CI: KEYSTORE_BASE64 / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD (GitHub Secrets)
// Local: repo-root keystore.properties (gitignored) with the same four keys.
val ksProps = Properties().apply {
    val f = rootProject.file("../../keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val ksStorePass = System.getenv("KEYSTORE_PASSWORD") ?: ksProps.getProperty("storePassword")
val ksKeyAlias = System.getenv("KEY_ALIAS") ?: ksProps.getProperty("keyAlias")
val ksKeyPass = System.getenv("KEY_PASSWORD") ?: ksProps.getProperty("keyPassword")
val ksStoreFile: File? = System.getenv("KEYSTORE_BASE64")?.let { b64 ->
    File.createTempFile("release-keystore", ".jks").apply {
        writeBytes(Base64.getDecoder().decode(b64.trim()))
        deleteOnExit()
    }
} ?: (System.getenv("KEYSTORE_PATH") ?: ksProps.getProperty("storeFile"))?.let { file(it) }
val hasReleaseKey = ksStoreFile?.exists() == true && !ksStorePass.isNullOrBlank() && !ksKeyAlias.isNullOrBlank()

android {
    namespace = "com.screenshare.tv"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.screenshare.tv"
        minSdk = 24
        targetSdk = 34
        versionCode = ver.getProperty("versionCode")?.toInt() ?: 1
        versionName = ver.getProperty("versionName") ?: "1.0"
    }
    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = ksStoreFile
                storePassword = ksStorePass
                keyAlias = ksKeyAlias
                keyPassword = ksKeyPass
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
