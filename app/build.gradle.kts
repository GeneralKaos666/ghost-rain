plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

import java.io.FileInputStream
import java.util.Properties

android {
    namespace = "org.ghostrain"
    // 37.1: Compose BOM 2026.11.01 (Compose 1.13.0 AARs) requires compiling
    // against API 37.1+. targetSdk 36 is Play's floor since 2026-08-31; the app
    // is already edge-to-edge and opts into predictive back, so no API 36
    // opt-out applies.
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "org.ghostrain"
        minSdk = 31
        targetSdk = 36
        versionCode = 28
        versionName = "5.0.0"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // Lint runs on its own JVM: pin JDK 21 so builds work when Gradle itself
    // runs on an older JDK (CodeQL autobuild uses JDK 17). AGP 9.5 otherwise
    // aborts with "Lint requires the JVM ... at least target compatibility".
    lint {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
    }

    // Settings UI is fully Compose; the AndroidX flag is on project-wide.
    buildFeatures {
        compose = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    // JVM unit tests: pure prefs/geometry logic, no Android framework.
    testImplementation(libs.junit)    // Compose settings host (versions managed by the BOM).
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3.windowsize)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    // Screen host: NavHost + back stack (predictive back across settings screens).
    implementation(libs.androidx.navigation.compose)
    // SharedPreferences "matrix" -> DataStore Preferences one-time migration;
    // the engine and every Settings screen read via MatrixDataStore.
    implementation(libs.androidx.datastore.preferences)
    // Compose previews only; never bundled in release.
    debugImplementation(libs.compose.ui.tooling)
}

// Lint's tool classpath (androidLintTool) resolves its own AGP transitive set,
// which bypasses the root buildscript forces. Pin the patched releases so the
// submitted dependency graph matches the fixed versions (build-time only).
configurations.matching { it.name == "androidLintTool" }.configureEach {
    resolutionStrategy {
        force(
                "com.google.guava:guava:33.8.0-jre",
                "org.bouncycastle:bcprov-jdk18on:1.87",
                "org.bouncycastle:bcpkix-jdk18on:1.85",
                "org.apache.commons:commons-lang3:3.22.0",
                "org.apache.httpcomponents:httpclient:4.5.14"
        )
    }
}

// Built-in Kotlin (AGP 9+) defaults jvmTarget from compileOptions.targetCompatibility;
// pin it explicitly to preserve the old kotlinOptions behavior.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

// Automatic release signing: real credentials first, generated dev key fallback.
// - Real key: RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD / RELEASE_KEY_ALIAS /
//   RELEASE_KEY_PASSWORD from local.properties (gitignored), else same-named env vars.
//   CI writes local.properties from secrets, so it keeps using the real key.
// - Fallback: a persistent local dev keystore is generated once under /keystore
//   (gitignored) and reused, so release builds are always signed with zero setup.
//   Dev-signed APKs cannot update a store-published install (signature mismatch).
val keystorePropertiesFile = rootProject.file("local.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    FileInputStream(keystorePropertiesFile).use { keystoreProperties.load(it) }
}

val releaseStoreFile: String? =
    keystoreProperties.getProperty("RELEASE_STORE_FILE") ?: System.getenv("RELEASE_STORE_FILE")
val releaseStorePassword: String? =
    keystoreProperties.getProperty("RELEASE_STORE_PASSWORD") ?: System.getenv("RELEASE_STORE_PASSWORD")
val releaseKeyAlias: String? =
    keystoreProperties.getProperty("RELEASE_KEY_ALIAS") ?: System.getenv("RELEASE_KEY_ALIAS")
val releaseKeyPassword: String? =
    keystoreProperties.getProperty("RELEASE_KEY_PASSWORD") ?: System.getenv("RELEASE_KEY_PASSWORD")

val hasReleaseSigning =
    !releaseStoreFile.isNullOrEmpty() &&
        !releaseStorePassword.isNullOrEmpty() &&
        !releaseKeyAlias.isNullOrEmpty() &&
        !releaseKeyPassword.isNullOrEmpty()

val devKeystoreFile = rootProject.file("keystore/dev-release.jks")
if (!hasReleaseSigning && !devKeystoreFile.exists()) {
    try {
        devKeystoreFile.parentFile.mkdirs()
        // providers.exec: Gradle 9 removed Project.exec; .result.get() runs
        // eagerly at configuration time and throws on nonzero exit, same as before.
        providers.exec {
            commandLine(
                "keytool", "-genkeypair",
                "-keystore", devKeystoreFile.absolutePath,
                "-storepass", "ghostrain-dev",
                "-keypass", "ghostrain-dev",
                "-alias", "ghostrain-dev",
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "10950",
                "-dname", "CN=Ghost Rain Dev, OU=Dev, O=Ghost Rain, L=Local, ST=Local, C=US"
            )
        }.result.get()
        logger.lifecycle("Generated dev release keystore at ${devKeystoreFile}.")
    } catch (e: Exception) {
        logger.warn("Dev release keystore could not be generated (${e.message}); release APK will be unsigned.")
    }
}

android {
    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(checkNotNull(releaseStoreFile))
                storePassword = checkNotNull(releaseStorePassword)
                keyAlias = checkNotNull(releaseKeyAlias)
                keyPassword = checkNotNull(releaseKeyPassword)
                logger.lifecycle("Signing release build with configured key.")
            } else if (devKeystoreFile.exists()) {
                storeFile = devKeystoreFile
                storePassword = "ghostrain-dev"
                keyAlias = "ghostrain-dev"
                keyPassword = "ghostrain-dev"
                logger.lifecycle("Signing release build with local dev key (not the published app signature).")
            }
        }
    }
    buildTypes {
        getByName("release") {
            if (hasReleaseSigning || devKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}
// ACS_SIGNING_CONFIG_END
