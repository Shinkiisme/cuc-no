import java.security.MessageDigest
import javax.inject.Inject
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
}

val speechModel by configurations.creating
val secondModel by configurations.creating

/** The models are 25 and 60 MB, so they are downloaded at build time instead of living in the repository. */
abstract class UnpackSpeechModel @Inject constructor(private val archives: ArchiveOperations, private val files: FileSystemOperations) : DefaultTask() {
    @get:InputFiles abstract val archive: ConfigurableFileCollection
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val folder: Property<String>
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun unpack() {
        val file = archive.singleFile
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val buffer = ByteArray(1 shl 16); while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) } }
        check(digest.digest().joinToString("") { "%02x".format(it) } == sha256.get()) { "The speech model is not the expected file: $file" }
        files.sync {
            from(archives.tarTree(archives.bzip2(file))) {
                include("*/*.onnx", "*/tokens.txt")
                eachFile { path = folder.get() + "/" + name.replace("-epoch-12-avg-8", "") }
                includeEmptyDirs = false
            }
            into(output)
        }
    }
}

val unpackSpeechModel by tasks.registering(UnpackSpeechModel::class) {
    archive.from(speechModel)
    sha256.set("da8b637947091829d7ee9eda23da2a4ec7caa399233a3f4e34eb719fb2ea6b9b")
    folder.set("speech")
}

val unpackSecondModel by tasks.registering(UnpackSpeechModel::class) {
    archive.from(secondModel)
    sha256.set("48d0fdc9b3515eb9b00c4dfec2883207ee5ebe5c95b1959e7afce87fc3391938")
    folder.set("speech2")
}

android {
    namespace = "com.cucno.feature.voice"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents {
    onVariants {
        it.sources.assets?.addGeneratedSourceDirectory(unpackSpeechModel, UnpackSpeechModel::output)
        it.sources.assets?.addGeneratedSourceDirectory(unpackSecondModel, UnpackSpeechModel::output)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation("com.k2fsa.sherpa.onnx:sherpa-onnx-static-link-onnxruntime-2.0.4:v2.0.4@aar")
    implementation(libs.kotlinx.coroutines.android)
    speechModel("com.k2fsa.sherpa.onnx:sherpa-onnx-zipformer-vi-30M-int8-2026-02-09:asr-models@tar.bz2")
    secondModel("com.k2fsa.sherpa.onnx:sherpa-onnx-zipformer-vi-int8-2025-04-20:asr-models@tar.bz2")

    testImplementation(libs.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
