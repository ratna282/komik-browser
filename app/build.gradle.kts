import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val releaseKeystoreFile = System.getenv("KEYSTORE_FILE")
val releaseKeystorePassword = System.getenv("KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("KEY_ALIAS")
val releaseKeyPassword = System.getenv("KEY_PASSWORD")
val hasReleaseSigning = !releaseKeystoreFile.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.rafiramadhan.komikbrowser"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rafiramadhan.komikbrowser"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.2.1"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystoreFile!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.core.ktx)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

val cargoNdkBuild = tasks.register<Exec>("cargoNdkBuild") {
    workingDir = file("../rust/browser_core")
    val cargoHome = System.getenv("CARGO_HOME") ?: File(System.getProperty("user.home"), ".cargo").absolutePath
    val cargoExe = File(cargoHome, "bin/cargo.exe").takeIf { it.isFile }
        ?: File(cargoHome, "bin/cargo").takeIf { it.isFile }
    val cargoNdkExe = File(cargoHome, "bin/cargo-ndk.exe").takeIf { it.isFile }
        ?: File(cargoHome, "bin/cargo-ndk").takeIf { it.isFile }
    commandLine(
        cargoExe?.absolutePath ?: "cargo", "ndk",
        "-t", "arm64-v8a",
        "-t", "armeabi-v7a",
        "-t", "x86_64",
        "-o", "../../app/src/main/jniLibs",
        "build", "--release",
    )
    val sdkDir = System.getenv("ANDROID_HOME")?.let(::File)
        ?: System.getenv("ANDROID_SDK_ROOT")?.let(::File)
        ?: rootProject.file("local.properties").takeIf { it.isFile }?.let { props ->
            Properties().apply { props.inputStream().use { load(it) } }
                .getProperty("sdk.dir")?.replace("\\", "/")?.let(::File)
        }
    val ndkDir = System.getenv("ANDROID_NDK_HOME")?.let(::File)?.takeIf { it.isDirectory }
        ?: sdkDir?.resolve("ndk")?.listFiles()?.firstOrNull { it.isDirectory }

    onlyIf {
        val available = cargoExe != null && cargoNdkExe != null && ndkDir != null
        if (!available) {
            logger.lifecycle("cargoNdkBuild dilewati: butuh cargo + cargo-ndk + Android NDK.")
        }
        available
    }
}

tasks.named("preBuild") {
    dependsOn(cargoNdkBuild)
}
