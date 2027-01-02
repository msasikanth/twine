/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

import org.gradle.kotlin.dsl.android

/*
 * Copyright 2023 Sasikanth Miriyampalli
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@Suppress("DSL_SCOPE_VIOLATION")
plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose)
  alias(libs.plugins.ksp)
  alias(libs.plugins.bugsnag)
  alias(libs.plugins.kotlin.compose)
}

android {
  val isFoss =
    project.findProperty("twine.isFoss")?.toString()?.toBoolean()
      ?: gradle.startParameter.taskNames.any { it.contains("Foss", ignoreCase = true) }
  val includeTtsFeature =
    !isFoss || gradle.startParameter.taskNames.any { it.contains("feature:tts", ignoreCase = true) }

  compileSdk {
    version =
      release(libs.versions.android.sdk.compile.get().toInt()) {
        minorApiLevel = libs.versions.android.sdk.minor.get().toInt()
      }
  }
  namespace = "dev.sasikanth.rss.reader"

  defaultConfig {
    applicationId = "dev.sasikanth.rss.reader"
    minSdk = libs.versions.android.sdk.min.get().toInt()
    targetSdk = libs.versions.android.sdk.target.get().toInt()

    val keyBugsnagAPIKey = "BUGSNAG_API_KEY"
    manifestPlaceholders[keyBugsnagAPIKey] = System.getenv(keyBugsnagAPIKey).orEmpty()

    versionCode =
      if (project.properties["VERSION_CODE"] != null) {
        (project.properties["VERSION_CODE"] as String).toInt()
      } else {
        1
      }

    versionName =
      if (project.properties["VERSION_NAME"] != null) {
        project.properties["VERSION_NAME"] as String
      } else {
        "1.0.0"
      }

    manifestPlaceholders["enableDebugSettings"] = "false"
    buildConfigField("boolean", "ENABLE_DEBUG_SETTINGS", "false")
  }

  flavorDimensions += "version"
  productFlavors {
    create("full") {
      dimension = "version"
      isDefault = true
    }
    create("foss") {
      dimension = "version"
      versionNameSuffix = "-FOSS"
    }
  }

  if (includeTtsFeature) {
    dynamicFeatures += setOf(":feature:tts")
  } else {
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = false
      }
    }
  }

  compileOptions { isCoreLibraryDesugaringEnabled = true }

  signingConfigs {
    create("release") {
      storeFile = file("$rootDir/release/reader.jks")
      storePassword = "${project.properties["READER_KEYSTORE_PASSWORD"]}"
      keyAlias = "reader_alias"
      keyPassword = "${project.properties["READER_KEY_PASSWORD"]}"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      signingConfig = signingConfigs.getByName("release")

      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    debug {
      applicationIdSuffix = ".debug"
      manifestPlaceholders["enableDebugSettings"] = "true"
      buildConfigField("boolean", "ENABLE_DEBUG_SETTINGS", "true")
    }
    create("staging") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debug")
      applicationIdSuffix = ".staging"
      matchingFallbacks += listOf("release")
      isProfileable = true
      manifestPlaceholders["enableDebugSettings"] = "true"
      buildConfigField("boolean", "ENABLE_DEBUG_SETTINGS", "true")
    }
  }

  packaging {
    resources {
      excludes.addAll(
        listOf(
          "/META-INF/{AL2.0,LGPL2.1}",
          "/META-INF/androidx/**/LICENSE.txt",
          "/META-INF/*.version",
          "/org/apache/commons/codec/language/bm/**",
        )
      )
    }
    if (isFoss) {
      jniLibs {
        keepDebugSymbols.add("**/*.so")
        useLegacyPackaging = true
      }
    }
  }

  buildFeatures { buildConfig = true }

  lint { baseline = file("lint-baseline.xml") }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
}

bugsnag {
  variantFilter {
    if (name.contains("debug", ignoreCase = true) || name.contains("staging", ignoreCase = true)) {
      setEnabled(false)
    }
  }
}

dependencies {
  constraints {
    implementation("androidx.fragment:fragment:1.9.2") {
      because("play-services-basement pulls fragment 1.1.0, which fails ActivityResult lint")
    }
  }

  debugImplementation(libs.compose.ui.tooling)
  debugImplementation(libs.leakcanary)

  implementation(project(":shared"))
  api(project(":core:data"))
  implementation(libs.kotlininject.runtime)
  ksp(libs.kotlininject.compiler)
  implementation(libs.androidx.work)
  coreLibraryDesugaring(libs.desugarJdk)
  implementation(libs.kotlinx.datetime)
  "fullImplementation"(libs.bugsnag) {
    exclude(group = "com.bugsnag", module = "bugsnag-plugin-android-ndk")
  }
  "fullImplementation"(libs.purchases.core)
  "fullImplementation"(libs.googlePlayFeatureDelivery)
  "fossImplementation"(libs.sherpa.onnx.android) { artifact { type = "aar" } }
  implementation(libs.glance)
  implementation(libs.glance.material3)
  implementation(libs.kotlinx.immutable.collections)
  implementation(libs.filekit.core)
  implementation(libs.filekit.dialogs)
  implementation(libs.jetbrains.navigation3.ui)
}
