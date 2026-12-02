// Top-level build file: plugin versions live in gradle/libs.versions.toml.
// AGP 9 provides built-in Kotlin (KGP on its runtime classpath); request the
// pinned KGP version per https://developer.android.com/build/releases/past-releases/agp-9-0-0-release-notes#runtime-dependency-on-kotlin-gradle-plugin
import java.util.Properties

buildscript {
    // Dependabot alerts: AGP 9.5.3 still resolves these vulnerable transitives on
    // the build classpath. Force the first patched releases; they are build-time
    // only and never packaged into the APK.
    configurations.classpath {
        resolutionStrategy {
            force(
                    "com.google.guava:guava:33.7.2-jre",
                    "org.bouncycastle:bcprov-jdk18on:1.85",
                    "org.bouncycastle:bcpkix-jdk18on:1.85",
                    "org.bitbucket.b_c:jose4j:0.9.6",
                    "org.jdom:jdom2:2.0.6.1",
                    "org.apache.commons:commons-lang3:3.22.0"
            )
        }
    }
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
