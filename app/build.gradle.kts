plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  val ownerDigest = providers.gradleProperty("atelierOwnerDigest").orElse("").get()
  require(ownerDigest.isEmpty() || ownerDigest.matches(Regex("[a-f0-9]{64}")))
  defaultConfig {
    applicationId = "io.github.saikrishna070304.atelier"
    buildConfigField("String", "OWNER_DIGEST", "\"$ownerDigest\"")
    manifestPlaceholders["atelierLabel"] = "Atelier · Portfolio"
    minSdk = 24
    targetSdk = 36
    versionCode = 29
    versionName = "5.13"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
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
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      if (providers.gradleProperty("sideBySide").isPresent) {
        applicationIdSuffix = ".preview"
        isDebuggable = false
        manifestPlaceholders["atelierLabel"] = "Atelier Private"
        versionNameSuffix = "-preview"
      }
      if (rootProject.file("debug.keystore").isFile) {
        signingConfig = signingConfigs.getByName("debugConfig")
      }
    }
  }
  packaging { jniLibs { useLegacyPackaging = true } }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

dependencies {
  implementation(files("libs/zxing-core-3.5.3.jar"))
  implementation("androidx.exifinterface:exifinterface:1.4.1")
  implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
  testRuntimeOnly("com.microsoft.onnxruntime:onnxruntime:1.22.0")
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.coil.compose)

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}

// JVM tests run the same model with desktop native libraries.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
  exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime-android")
}

// Robolectric's API 36 file descriptor interceptor needs this on JDK 21.
tasks.withType<Test>().configureEach {
  // Isolate Android test classes so the native Compose scheduler cannot leak across configurations.
  forkEvery = 1
  maxParallelForks = 2
  jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
  maxHeapSize = "1800m"
  systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
  System.getenv("ATELIER_ROBO_SDK")?.let { systemProperty("robolectric.dependency.dir", it) }
  System.getenv("ATELIER_FIXTURES")?.let { inputs.dir(it).optional(); outputs.upToDateWhen { false } }
  System.getenv("ATELIER_SCREENSHOTS")?.let { systemProperty("atelier.captureDir", it) }
}

