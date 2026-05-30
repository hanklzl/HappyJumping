import java.net.URI

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

// Downloads the on-device pose model into assets/ if missing. The model is
// CC-BY (see NOTICE) and is fetched at build time rather than committed, to
// keep the repository lean. Runs offline once the file exists.
val poseModelFile = layout.projectDirectory.file("src/main/assets/pose_landmarker_lite.task")
val downloadPoseModel by tasks.registering {
  val out = poseModelFile.asFile
  outputs.file(out)
  doLast {
    if (!out.exists() || out.length() == 0L) {
      out.parentFile.mkdirs()
      val url = "https://storage.googleapis.com/mediapipe-models/pose_landmarker/" +
        "pose_landmarker_lite/float16/latest/pose_landmarker_lite.task"
      logger.lifecycle("Downloading pose model from $url")
      URI(url).toURL().openStream().use { input ->
        out.outputStream().use { input.copyTo(it) }
      }
    }
  }
}

tasks.named("preBuild") { dependsOn(downloadPoseModel) }

// Release version is injected via -PversionName / -PversionCode (e.g. by the
// release workflow, derived from the git tag). Local/CI builds without these
// properties keep the historical 1 / "1.0" defaults.
val releaseVersionName = (project.findProperty("versionName") as String?) ?: "1.0"
val releaseVersionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1

// ABI override for slim local builds (e.g. -Pabi=x86_64). When set, splits are
// disabled and ndk.abiFilters drives a single APK; when null, per-ABI splits run.
val abiOverride = (project.findProperty("abi") as String?)

// Release signing material is supplied via environment variables (names match
// the hanklzl/musicfree-android-signing convention). When the keystore file and
// passwords are absent (debug builds, contributors), the release build stays
// unsigned — exactly as before. KEY_ALIAS is not part of this guard because it
// has a hardcoded fallback ("musicfree-release") below.
val releaseKeystorePath = System.getenv("ANDROID_RELEASE_KEYSTORE_PATH")
val releaseKeystoreFile = releaseKeystorePath?.let { file(it) }
val hasReleaseSigning = releaseKeystoreFile?.exists() == true &&
  System.getenv("ANDROID_RELEASE_STORE_PASSWORD") != null &&
  System.getenv("ANDROID_RELEASE_KEY_PASSWORD") != null

android {
    namespace = "com.example.happyjumping"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.happyjumping"
        minSdk = 29
        targetSdk = 36
        versionCode = releaseVersionCode
        versionName = releaseVersionName

        // ABI selection. Default (no -Pabi): the splits.abi block below emits
        // per-ABI split APKs and ndk.abiFilters stays empty. With a -Pabi
        // override (e.g. -Pabi=x86_64 for an emulator), splits are disabled and
        // abiFilters produces a single slim APK. The two are mutually exclusive
        // because AGP forbids abiFilters and splits.abi.include both being set.
        ndk {
            if (abiOverride != null) abiFilters += abiOverride.split(",")
        }
    }

    signingConfigs {
      if (hasReleaseSigning) {
        create("release") {
          storeFile = releaseKeystoreFile
          storePassword = System.getenv("ANDROID_RELEASE_STORE_PASSWORD")
          keyAlias = System.getenv("ANDROID_RELEASE_KEY_ALIAS") ?: "musicfree-release"
          keyPassword = System.getenv("ANDROID_RELEASE_KEY_PASSWORD")
        }
      }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Per-ABI split APKs: smaller downloads, one file per architecture. Disabled
    // when a -Pabi override is supplied (then ndk.abiFilters drives a single slim
    // APK), since AGP forbids abiFilters and splits.abi.include both being set.
    splits {
        abi {
            isEnable = abiOverride == null
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = false
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // CameraX
  implementation(libs.camerax.core)
  implementation(libs.camerax.camera2)
  implementation(libs.camerax.lifecycle)
  implementation(libs.camerax.view)

  // On-device pose detection (MediaPipe Tasks, Apache-2.0, fully offline)
  implementation(libs.mediapipe.tasks.vision)

  // Persistence (no Room/KSP: DataStore + kotlinx.serialization)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.kotlinx.serialization.json)
}
