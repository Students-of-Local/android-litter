import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun projectPropOrEnv(name: String): String? =
    (findProperty(name) as? String)?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }

val uploadStoreFile = projectPropOrEnv("LITTER_UPLOAD_STORE_FILE")
val uploadStorePassword = projectPropOrEnv("LITTER_UPLOAD_STORE_PASSWORD")
val uploadKeyAlias = projectPropOrEnv("LITTER_UPLOAD_KEY_ALIAS")
val uploadKeyPassword = projectPropOrEnv("LITTER_UPLOAD_KEY_PASSWORD")
val abis = listOf("arm64-v8a", "x86_64")
val kitOutput = layout.buildDirectory.dir("kit")

android {
    namespace = "ai.localstudio.litter"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    ndkVersion = "30.0.14904198"

    defaultConfig {
        applicationId = "com.sigkitten.litter.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 300000001
        versionName = "3.0.0"
        ndk { abiFilters += abis }
    }

    val upload = if (uploadStoreFile != null && uploadStorePassword != null && uploadKeyAlias != null && uploadKeyPassword != null) {
        signingConfigs.create("upload") {
            storeFile = file(uploadStoreFile)
            storePassword = uploadStorePassword
            keyAlias = uploadKeyAlias
            keyPassword = uploadKeyPassword
        }
    } else {
        null
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = upload
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources { localeFilters += "en" }

    sourceSets.named("main") {
        kotlin.srcDir(kitOutput.get().dir("kotlin"))
        jniLibs.srcDir(kitOutput.get().dir("jni"))
    }

    lint { lintConfig = file("lint.xml") }
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-stability.conf"))
}

val buildKit = tasks.register<Exec>("buildKit") {
    group = "build"
    description = "Builds the Rust kit and its Kotlin bindings"
    val repository = rootDir.resolve("../..").canonicalFile
    val script = repository.resolve("tools/kit-android.sh")
    val cargoConfig = providers.environmentVariable("KIT_CARGO_CONFIG").orElse("")
    val localSources = Regex("path=\"([^\"]+)\"").find(cargoConfig.get())?.groupValues?.get(1)
    inputs.files(fileTree(repository.resolve("kit")) { exclude("target/**") }, script, file("uniffi.toml"))
        .withPropertyName("kitSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    localSources?.let {
        inputs.files(fileTree(it) { exclude("target/**") })
            .withPropertyName("localSources")
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
    inputs.property("cargoConfig", cargoConfig)
    inputs.property("ndk", providers.environmentVariable("ANDROID_NDK_HOME").orElse(""))
    inputs.property("abis", abis)
    outputs.dir(kitOutput)
    environment("ANDROID_ABIS", abis.joinToString(" "))
    environment("KIT_OUT", kitOutput.get().asFile.path)
    commandLine(script.path)
}

tasks.named("preBuild") { dependsOn(buildKit) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-compose:1.7.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("com.google.zxing:core:3.6.0")
    implementation("net.java.dev.jna:jna:5.19.1@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
