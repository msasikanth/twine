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

@Suppress("DSL_SCOPE_VIOLATION") plugins { alias(libs.plugins.android.dynamic.feature) }

android {
  namespace = "dev.sasikanth.rss.reader.feature.tts"

  compileSdk {
    version =
      release(libs.versions.android.sdk.compile.get().toInt()) {
        minorApiLevel = libs.versions.android.sdk.minor.get().toInt()
      }
  }

  defaultConfig { minSdk = libs.versions.android.sdk.min.get().toInt() }

  flavorDimensions += "version"
  productFlavors {
    create("full") { dimension = "version" }
    create("foss") { dimension = "version" }
  }

  buildTypes {
    create("staging") {
      initWith(getByName("release"))
      matchingFallbacks += listOf("release")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
}

dependencies {
  implementation(project(":androidApp"))
  implementation(project(":shared"))
  "fullImplementation"(libs.sherpa.onnx.android) { artifact { type = "aar" } }
  "fullImplementation"(libs.googlePlayFeatureDelivery)
}
