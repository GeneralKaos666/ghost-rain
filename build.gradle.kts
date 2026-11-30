// Top-level build file: plugin versions live in gradle/libs.versions.toml.
// AGP 9 provides built-in Kotlin (KGP on its runtime classpath); request the
// pinned KGP version per https://developer.android.com/build/releases/past-releases/agp-9-0-0-release-notes#runtime-dependency-on-kotlin-gradle-plugin
import java.util.Properties

buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// Optional AAPT2 override. Termux ships its own aapt2; other machines use the
// one AGP resolves from Maven. Set aapt2Override in local.properties or
// AAPT2_OVERRIDE in the environment. Nothing is set when both are blank.
allprojects {
    val localProps = Properties()
    val localFile = rootProject.file("local.properties")
    if (localFile.isFile) {
        localFile.inputStream().use { localProps.load(it) }
    }
    val aapt2Override = localProps.getProperty("aapt2Override")?.takeIf { it.isNotBlank() }
        ?: System.getenv("AAPT2_OVERRIDE")?.takeIf { it.isNotBlank() }
    if (aapt2Override != null) {
        extra["android.aapt2FromMavenOverride"] = aapt2Override
    }
}
