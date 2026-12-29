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
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "twine"

pluginManagement {
  repositories {
    google()
    gradlePluginPortal()
    mavenCentral()
  }
}

dependencyResolutionManagement {
  @Suppress("UnstableApiUsage")
  repositories {
    google()
    mavenCentral()
    maven("https://jitpack.io")
    maven("https://www.jetbrains.com/intellij-repository/releases")
    maven("https://packages.jetbrains.team/maven/p/ij/intellij-dependencies")
    exclusiveContent {
      forRepository {
        ivy {
          name = "SherpaOnnxGitHubReleases"
          url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download")
          patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
          metadataSources { artifact() }
        }
      }
      filter { includeGroup("com.k2fsa.sherpa.onnx.prebuilt") }
    }
  }
}

val isFoss =
  providers.gradleProperty("twine.isFoss").orNull?.toBoolean()
    ?: gradle.startParameter.taskNames.any { it.contains("Foss", ignoreCase = true) }
val includeTtsFeature =
  !isFoss || gradle.startParameter.taskNames.any { it.contains("feature:tts", ignoreCase = true) }

include(":androidApp")

if (includeTtsFeature) {
  include(":feature:tts")
}

include(":desktopApp")

include(":shared")

include(":core:base")

include(":core:model")

include(":core:network")

include(":core:data")

include(":resources:icons")
