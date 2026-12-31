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

package dev.sasikanth.rss.reader.media.tts

import java.io.File

private const val CPU_SYSFS_ROOT = "/sys/devices/system/cpu"

fun resolveAndroidTtsThreadCount(
  cpuRoot: File = File(CPU_SYSFS_ROOT),
  availableProcessors: Int = Runtime.getRuntime().availableProcessors(),
): Int {
  val cpuDirs =
    runCatching {
        cpuRoot
          .listFiles { file ->
            file.isDirectory &&
              file.name.startsWith("cpu") &&
              file.name.length > 3 &&
              file.name.substring(3).all(Char::isDigit)
          }
          .orEmpty()
      }
      .getOrDefault(emptyArray())

  val frequencies =
    cpuDirs.mapNotNull { cpuDir ->
      runCatching { File(cpuDir, "cpufreq/cpuinfo_max_freq").readText().trim().toLongOrNull() }
        .getOrNull()
    }

  val capacities =
    cpuDirs.mapNotNull { cpuDir ->
      runCatching { File(cpuDir, "cpu_capacity").readText().trim().toIntOrNull() }.getOrNull()
    }

  return resolveOptimalTtsThreadCount(
    availableProcessors = availableProcessors,
    coreMaxFrequenciesKHz = frequencies,
    coreCapacities = capacities,
  )
}
