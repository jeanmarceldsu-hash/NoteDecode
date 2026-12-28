import java.io.File
import java.net.URL
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.notedecode.android"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.notedecode.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // This APK targets modern Android phones using 64-bit ARM.
        // Excluding x86 and 32-bit ARM prevents bundling unused ONNX Runtime binaries.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

val satbModelFile = layout.projectDirectory.file("src/main/assets/omr/omr-line.fp32.onnx")
val downloadSatbOmrModel by tasks.registering {
    outputs.file(satbModelFile)
    doLast {
        val destination = satbModelFile.asFile
        val expectedSha256 = "fc4c1e3af94076c1bab621cca0e88f0b8357ac88a36d2831025864e518a54850"
        fun sha256(file: File): String =
            MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }

        if (!destination.exists() || sha256(destination) != expectedSha256) {
            destination.parentFile.mkdirs()
            val temporary = File(destination.parentFile, destination.name + ".download")
            URL("https://raw.githubusercontent.com/alexanderalber/satb-line-omr/main/model-public-domain/omr-line.fp32.onnx")
                .openStream().use { input -> temporary.outputStream().use { output -> input.copyTo(output) } }
            check(sha256(temporary) == expectedSha256) {
                "Le modèle OMR téléchargé ne correspond pas à son empreinte SHA-256 officielle."
            }
            check(temporary.renameTo(destination)) { "Impossible d'installer le modèle OMR dans les assets." }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadSatbOmrModel)
}
