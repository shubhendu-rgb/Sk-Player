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
    versionCode = 13
    versionName = "9.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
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
      // Use the real release key when it is available. Otherwise sign with the debug key so a release build can still be
      // installed and tested locally (release builds are much smoother than debug builds).
      val hasReleaseKey = System.getenv("STORE_PASSWORD") != null &&
        file(System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks").exists()
      signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
    }
    debug {
      signingConfig = if (file("${rootDir}/debug.keystore").exists()) signingConfigs.getByName("debugConfig") else signingConfigs.getByName("debug")
      // A "debuggable" app runs Compose several times slower (no ahead-of-time compilation, extra runtime checks), which is
      // what made scrolling stutter in test builds. The debug build is now NOT debuggable, so it scrolls like the release
      // build. (Android Studio's debugger cannot attach to it; set this back to true only when you need breakpoints.)
      isDebuggable = false
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    isCoreLibraryDesugaringEnabled = true // needed by NewPipe Extractor on Android below 13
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
    dependsOn("assembleDebug")
    from(layout.buildDirectory.dir("outputs/apk/debug"))
    include("app-debug.apk")
    into(project.rootDir.resolve(".build-outputs"))
}

tasks.register<Copy>("copyApkToDownload") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.dir("outputs/apk/debug"))
    include("app-debug.apk")
    into(project.rootDir.resolve("APK_DOWNLOAD"))
}

val rootProjectDir = project.rootDir

tasks.register("verifyApkFiles") {
    val outputsApk = rootProjectDir.resolve(".build-outputs/app-debug.apk")
    val downloadApk = rootProjectDir.resolve("APK_DOWNLOAD/app-debug.apk")
    
    doLast {
        listOf(outputsApk, downloadApk).forEach { apk ->
            if (apk.exists()) {
                val sizeInBytes = apk.length()
                val sizeInMb = sizeInBytes / (1024.0 * 1024.0)
                println("VERIFICATION: ${apk.absolutePath} exists. Size: ${sizeInBytes} bytes (${String.format("%.2f", sizeInMb)} MB)")
                if (sizeInBytes < 1024.0 * 1024.0) {
                    throw GradleException("ERROR: APK size is less than 1MB! Something is wrong.")
                }
            } else {
                throw GradleException("ERROR: APK file does not exist at ${apk.absolutePath}")
            }
        }
        println("VERIFICATION: All checks passed successfully! Real debug APKs generated and copied correctly.")
    }
}


