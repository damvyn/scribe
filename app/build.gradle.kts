plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.damvyn.scribe"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.damvyn.scribe"
        // Android 10: the first version with MediaStore.Downloads (Downloads/Scribe) and scoped storage.
        minSdk = 29
        targetSdk = 37
        // CI passes these from the release tag (v0.2 → versionName 0.2, versionCode = run number).
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.1"

        // OpenCV ships native code for every processor type; phones only need these two.
        // Debug builds also get x86_64 for the Android Studio emulator (see buildTypes).
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Release signing comes from environment variables (GitHub Actions secrets, see
    // .github/workflows/release.yml). Without them, the release APK is built unsigned.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE_FILE")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // The emulator (x86_64), on top of the phone types from defaultConfig.
            ndk { abiFilters += "x86_64" }
        }
        release {
            isMinifyEnabled = false
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        // CI uploads the HTML/SARIF reports; warnings are reported but don't fail the build.
        abortOnError = true
        warningsAsErrors = false
        htmlReport = true
        sarifReport = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.document.scanner)
    implementation(libs.opencv)
    implementation(libs.tesseract4android)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)

    constraints {
        implementation(libs.guava) { because("33.3.1 has a known vulnerability (Dependabot)") }
    }
}
