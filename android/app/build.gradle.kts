import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The release key lives outside the repo: losing or leaking it means users can no longer update safely.
val signing = File(System.getProperty("user.home"), ".android/cucno-release.properties")
    .takeIf(File::exists)?.let { file -> Properties().apply { file.inputStream().use(::load) } }

android {
    namespace = "com.cucno.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.cucno.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "1.8.4"
        // In-app updates read the latest GitHub release directly from this public repo.
        buildConfigField("String", "UPDATE_URL", "\"https://api.github.com/repos/Shinkiisme/cuc-no/releases/latest\"")
    }

    signingConfigs {
        if (signing != null) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("storePassword")
        }
    }

    buildTypes {
        // Signed with another key, so it could not install a released version anyway: it asks the computer the emulator runs on.
        debug { buildConfigField("String", "UPDATE_URL", "\"http://10.0.2.2:8787/latest.json\"") }
        release {
            optimization { enable = true }
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // One APK per processor: the reading libraries are 60 MB for each. Phones take arm64-v8a, old ones armeabi-v7a, the emulator x86_64.
    splits.abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Compressed, the libraries take 35 MB less to download; Android unpacks them when installing.
    packaging { jniLibs { useLegacyPackaging = true } }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":feature:nlp"))
    implementation(project(":feature:notification"))
    implementation(project(":feature:face"))
    implementation(project(":feature:scan"))
    implementation(project(":feature:voice"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.ktx)
    implementation(libs.opencv) // Already packed for faces; here it draws QR codes.
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
