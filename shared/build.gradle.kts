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

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

@Suppress("DSL_SCOPE_VIOLATION")
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.library)
  alias(libs.plugins.compose)
  alias(libs.plugins.ksp)
  alias(libs.plugins.kotlin.parcelize)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.kotlin.compose)
}

val hostJavacppClassifier: String = run {
  val osName = System.getProperty("os.name").lowercase()
  val osArch = System.getProperty("os.arch").lowercase()
  val arch = if (osArch == "aarch64" || osArch == "arm64") "arm64" else "x86_64"
  when {
    "mac" in osName -> "macosx-$arch"
    "win" in osName -> "windows-$arch"
    else -> "linux-$arch"
  }
}

val hostSherpaOnnxNativeArtifact: String = run {
  val osName = System.getProperty("os.name").lowercase()
  val osArch = System.getProperty("os.arch").lowercase()
  val isArm64 = osArch == "aarch64" || osArch == "arm64"
  when {
    "mac" in osName ->
      if (isArm64) "sherpa-onnx-native-lib-osx-aarch64" else "sherpa-onnx-native-lib-osx-x64"
    "win" in osName ->
      if (isArm64) "sherpa-onnx-native-lib-win-arm64" else "sherpa-onnx-native-lib-win-x64"
    else ->
      if (isArm64) "sherpa-onnx-native-lib-linux-aarch64" else "sherpa-onnx-native-lib-linux-x64"
  }
}

val isFoss =
  project.findProperty("twine.isFoss")?.toString()?.toBoolean()
    ?: gradle.startParameter.taskNames.any { it.contains("Foss", ignoreCase = true) }

@OptIn(ExperimentalKotlinGradlePluginApi::class)
kotlin {
  jvmToolchain(21)

  // spotless:off
  val iOSBinaryFlags =
    listOf(
      "-linker-option", "-framework", "-linker-option", "Metal",
      "-linker-option", "-framework", "-linker-option", "CoreText",
      "-linker-option", "-framework", "-linker-option", "CoreGraphics",
      "-linker-option", "-framework", "-linker-option", "AVFoundation",
      "-linker-option", "-framework", "-linker-option", "AVKit",
      "-linker-option", "-framework", "-linker-option", "MediaPlayer",
      "-linker-option", "-lbz2",
    )
  // spotless:on

  listOf(iosArm64(), iosSimulatorArm64()).forEach { iOSTarget ->
    iOSTarget.binaries.all {
      val platform =
        if (iOSTarget.name.contains("simulator", ignoreCase = true)) "iphonesimulator"
        else "iphoneos"
      linkerOpts(
        "-L/Applications/Xcode.app/Contents/Developer/Toolchains/XcodeDefault.xctoolchain/usr/lib/swift/$platform",
        "-L/usr/lib/swift",
      )
    }

    iOSTarget.binaries.framework {
      baseName = "shared"
      isStatic = true

      freeCompilerArgs += iOSBinaryFlags

      export(projects.core.base)
      export(libs.crashkios.bugsnag)
    }

    iOSTarget.compilations.getByName("main").cinterops.create("bz2") {
      defFile(project.file("src/nativeInterop/cinterop/bz2.def"))
    }
  }

  applyDefaultHierarchyTemplate()

  compilerOptions { freeCompilerArgs.addAll("-Xexpect-actual-classes") }

  jvm()

  android {
    namespace = "dev.sasikanth.rss.reader.common"

    minSdk = libs.versions.android.sdk.min.get().toInt()
    compileSdk {
      version =
        release(libs.versions.android.sdk.compile.get().toInt()) {
          minorApiLevel = libs.versions.android.sdk.minor.get().toInt()
        }
    }

    androidResources { enable = true }
    withHostTestBuilder {}.configure {}
    withDeviceTestBuilder {}.configure {}
  }

  sourceSets {
    all {
      languageSettings.optIn("androidx.compose.material3.ExperimentalMaterial3Api")
      languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
      languageSettings.optIn("org.jetbrains.compose.resources.ExperimentalResourceApi")
    }

    commonMain.dependencies {
      api(projects.core.base)
      api(projects.core.model)
      api(projects.core.network)
      api(projects.core.data)

      implementation(projects.resources.icons)

      implementation(libs.bundles.compose)
      implementation(libs.compose.material3.windowsizeclass)
      implementation(libs.bundles.kotlinx)
      implementation(libs.ktor.core)
      implementation(libs.ktor.client.logging)
      implementation(libs.kotlininject.runtime)
      implementation(libs.androidx.collection)
      implementation(libs.androidx.graphics.shapes)
      implementation(libs.ksoup)
      implementation(libs.ksoup.kotlinx.io)
      api(libs.androidx.datastore.okio)
      api(libs.androidx.datastore.preferences)
      implementation(libs.paging.common)
      implementation(libs.paging.compose)
      implementation(libs.stately.isolate)
      implementation(libs.stately.iso.collections)
      implementation(libs.bundles.xmlutil)
      implementation(libs.uuid)
      api(libs.coil.compose)
      api(libs.coil.network)
      api(libs.coil.svg)
      implementation(libs.kermit)
      implementation(libs.reorderable)
      implementation(libs.landscapist.zoomable)
      implementation(libs.markdown.renderer)
      implementation(libs.markdown.material3)
      implementation(libs.markdown.coil)
      implementation(libs.markdown.code)
      implementation(libs.viewmodel)
      implementation(libs.lifecycle.runtime.compose)
      api(libs.jetbrains.navigation3.ui)
      api(libs.androidx.navigationevent.compose)
      api(libs.compose.material3.adaptive.navigation3)
      api(libs.jetbrains.lifecycle.viewmodelNavigation3)
      implementation(libs.material.kolor)
    }
    commonTest.dependencies {
      implementation(libs.kotlin.test)
      implementation(libs.kotlinx.coroutines.test)
      implementation(libs.ktor.client.mock)
    }

    androidMain {
      if (isFoss) {
        kotlin.srcDir("src/androidFoss/kotlin")
      } else {
        kotlin.srcDir("src/androidFull/kotlin")
      }

      dependencies {
        api(libs.androidx.activity.compose)
        api(libs.androidx.core)
        api(libs.androidx.browser)
        if (!isFoss) {
          implementation(libs.compose.ui.text.google.fonts)
        }
        implementation(libs.ktor.client.okhttp)
        if (!isFoss) {
          api(libs.crashkios.bugsnag)
          implementation(libs.kermit.bugsnag)
        }
        if (!isFoss) {
          implementation(libs.purchases.core)
        }
        api(libs.androidx.media3.exoplayer)
        api(libs.androidx.media3.session)
        api(libs.androidx.media3.ui)
        implementation(libs.kotlinx.coroutines.guava)
        implementation(libs.commons.compress)

        if (!isFoss) {
          implementation(libs.googlePlayReview)
          implementation(libs.googlePlayFeatureDelivery)
        }
      }
    }

    iosMain.dependencies {
      implementation(libs.ktor.client.darwin)
      implementation(libs.crashkios.bugsnag)
      implementation(libs.kermit.bugsnag)
      implementation(libs.purchases.core)
    }

    jvmMain.dependencies {
      implementation(libs.ktor.client.okhttp)
      implementation(libs.htmlunit)
      implementation(libs.jna)
      implementation(libs.bytedeco.ffmpeg)
      runtimeOnly(
        "org.bytedeco:ffmpeg:${libs.versions.bytedeco.ffmpeg.get()}:$hostJavacppClassifier"
      )
      runtimeOnly(
        "org.bytedeco:javacpp:${libs.versions.bytedeco.javacpp.get()}:$hostJavacppClassifier"
      )
      implementation(libs.sherpa.onnx.jvm)
      runtimeOnly(
        "com.github.k2-fsa.sherpa-onnx:$hostSherpaOnnxNativeArtifact:${libs.versions.sherpa.onnx.asProvider().get()}"
      )
      implementation(libs.commons.compress)
    }

    compilerOptions { optIn.add("kotlin.time.ExperimentalTime") }
  }
}

composeCompiler {
  reportsDestination = layout.buildDirectory.dir("compose_compiler")
  metricsDestination = layout.buildDirectory.dir("compose_compiler")
  stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_compiler_config.conf"))
}

compose.resources {
  customDirectory(
    sourceSetName = "iosMain",
    directoryProvider =
      provider { layout.projectDirectory.dir("src/bundledFonts/composeResources") },
  )
  customDirectory(
    sourceSetName = "jvmMain",
    directoryProvider =
      provider { layout.projectDirectory.dir("src/bundledFonts/composeResources") },
  )
  if (isFoss) {
    customDirectory(
      sourceSetName = "androidMain",
      directoryProvider =
        provider { layout.projectDirectory.dir("src/bundledFonts/composeResources") },
    )
  }
}

tasks
  .matching { it.name == "copyAndroidMainComposeResourcesToAndroidAssets" }
  .configureEach {
    inputs.property("isFoss", isFoss)
    doFirst { outputs.files.forEach { it.deleteRecursively() } }
  }

val appVersionName =
  providers.gradleProperty("VERSION_NAME").map { it.removePrefix("v") }.orElse("1.0.0")

val appVersionCode = providers.gradleProperty("VERSION_CODE").orElse("1")

val generateDesktopAppVersion =
  tasks.register("generateDesktopAppVersion") {
    description = "Generate the version the desktop app reports at runtime"
    val versionName = appVersionName
    val versionCode = appVersionCode
    val outputDir = layout.buildDirectory.dir("generated/desktopAppVersion/kotlin")
    inputs.property("versionName", versionName)
    inputs.property("versionCode", versionCode)
    outputs.dir(outputDir)
    doLast {
      val file = outputDir.get().file("dev/sasikanth/rss/reader/di/DesktopAppVersion.kt").asFile
      file.parentFile.mkdirs()
      file.writeText(
        """
        |package dev.sasikanth.rss.reader.di
        |
        |internal const val DESKTOP_VERSION_NAME: String = "${versionName.get()}"
        |
        |internal const val DESKTOP_VERSION_CODE: Int = ${versionCode.get().toInt()}
        |
        """
          .trimMargin()
      )
    }
  }

kotlin.sourceSets.named("jvmMain") { kotlin.srcDir(generateDesktopAppVersion) }

dependencies {
  "androidRuntimeClasspath"(libs.compose.ui.tooling)

  // https://github.com/google/ksp/pull/1021
  add("kspAndroid", libs.kotlininject.compiler)
  add("kspIosArm64", libs.kotlininject.compiler)
  add("kspIosSimulatorArm64", libs.kotlininject.compiler)
  add("kspJvm", libs.kotlininject.compiler)
}
