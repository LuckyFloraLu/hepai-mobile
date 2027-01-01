plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.lumo)
}

android {
  namespace = "com.hepai.mobile"

  compileSdk {
    version = release(37) {
      minorApiLevel = 1
    }
  }

  ndkVersion = "30.0.16248370"

  defaultConfig {
    applicationId = "com.hepai.mobile"
    minSdk = 28
    targetSdk = 36
    versionCode = 1
    versionName = "0.1.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    externalNativeBuild {
      cmake {
        arguments += "-DANDROID_STL=c++_static"
      }
    }
  }

  // 按 ABI 拆成独立 APK；设备/商店只需取对应架构的那一份。
  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a", "armeabi-v7a", "x86_64")
      isUniversalApk = false
    }
  }

  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.31.6"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
      )
    }
  }

  // Run instrumentation with release settings without replacing the user's app.
  if (providers.gradleProperty("hepaiBenchmark").isPresent) {
    buildTypes.create("benchmark") {
      initWith(buildTypes.getByName("release"))
      matchingFallbacks += "release"
      signingConfig = signingConfigs.getByName("debug")
      applicationIdSuffix = ".benchmark"
    }
    testBuildType = "benchmark"
    sourceSets.getByName("androidTest").assets.srcDir(rootProject.file("artifacts/oneplus-perf/assets"))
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

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.viewmodel.ktx)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.ripple)
  implementation(libs.nomanr.composables)
  implementation(libs.androidx.compose.ui.tooling.preview)

  implementation(libs.media3.common)
  implementation(libs.media3.exoplayer)
  implementation(libs.media3.transformer)
  implementation(libs.media3.ui)
  implementation(libs.media3.inspector.frame)
  implementation(libs.androidx.concurrent.futures.ktx)
  implementation(libs.mediapipe.tasks.vision)

  debugImplementation(libs.androidx.compose.ui.tooling)

  testImplementation(libs.junit)

  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
}
