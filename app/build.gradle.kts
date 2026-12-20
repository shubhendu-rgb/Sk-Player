plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.skplayer.org"
    minSdk = 24
    targetSdk = 36
    versionCode = 19
    versionName = "9.6"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Two versions of the app from the same code:
  //   full = with the VLC engine (libVLC), about 20 MB per CPU type bigger
  //   lite = without it, much smaller. Everything else is the same.
  // Same applicationId and version for both, so one can be installed over the other.
  flavorDimensions += "engine"
  productFlavors {
    create("full") { dimension = "engine" }
    create("lite") { dimension = "engine" }
  }

  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a", "armeabi-v7a")
      isUniversalApk = true
    }
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_FILE") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("RELEASE_STORE_PASSWORD")
      keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "my-app-key"
      keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val hasReleaseKey = System.getenv("RELEASE_STORE_PASSWORD") != null &&
        file(System.getenv("KEYSTORE_FILE") ?: "${rootDir}/my-upload-key.jks").exists()
      signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
    }
    debug {
      signingConfig = if (file("${rootDir}/debug.keystore").exists()) signingConfigs.getByName("debugConfig") else signingConfigs.getByName("debug")
      isDebuggable = false
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    isCoreLibraryDesugaringEnabled = true // needed by NewPipe Extractor on Android below 13
  }
  packaging {
    // libVLC and the FFmpeg decoders both ship the same C++ runtime
    jniLibs { pickFirsts += setOf("**/libc++_shared.so") }
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation("androidx.profileinstaller:profileinstaller:1.4.1") // installs the baseline profile below at install time
  implementation("androidx.biometric:biometric:1.1.0")
  implementation("androidx.documentfile:documentfile:1.0.1")
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.dash)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.exoplayer.rtsp)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.session)
  // FFmpeg software decoders for Media3 (AC3/EAC3/DTS/TrueHD sound, H.264/HEVC/VP8/VP9 video). Its version starts with the Media3 version it was built for.
  implementation("io.github.anilbeesetti:nextlib-media3ext:1.9.1-0.11.0")
  // draws the QR code of the Support page in the colours of the app
  implementation("com.google.zxing:core:3.5.3")
  // libVLC: the engine of VLC player, as the backup / second player engine (WMV, RealMedia, old AVI/MPEG ...)
  "fullImplementation"("org.videolan.android:libvlc-all:3.7.7")   // only in the full version
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation("com.google.code.gson:gson:2.10.1")
  // YouTube links (personal use). If YouTube changes and links stop working, try the newest version from
  // https://github.com/TeamNewPipe/NewPipeExtractor/releases
  implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
}

tasks.register<Copy>("copyApkToOutputs") {
    dependsOn("assembleFullDebug")
    from(layout.buildDirectory.dir("outputs/apk/full/debug"))
    include("*.apk")
    into(project.rootDir.resolve(".build-outputs"))
}

tasks.register<Copy>("copyApkToDownload") {
    dependsOn("assembleFullDebug")
    from(layout.buildDirectory.dir("outputs/apk/full/debug"))
    include("*.apk")
    into(project.rootDir.resolve("APK_DOWNLOAD"))
}
