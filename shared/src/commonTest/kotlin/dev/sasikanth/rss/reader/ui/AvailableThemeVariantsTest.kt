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

package dev.sasikanth.rss.reader.ui

import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AvailableThemeVariantsTest {

  @Test
  fun includesAllVariantsWhenBothDynamicAndSystemDynamicAreSupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = true, systemDynamicColorSupported = true)

    assertEquals(ThemeVariant.entries, variants)
  }

  @Test
  fun excludesAndroidOnlyVariantsWhenSystemDynamicColorIsUnsupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = true, systemDynamicColorSupported = false)

    assertTrue(ThemeVariant.Dynamic in variants)
    assertFalse(ThemeVariant.SystemDynamic in variants)
    assertTrue(variants.none { it.isAndroidOnly })
    assertEquals(ThemeVariant.entries.filterNot { it.isAndroidOnly }, variants)
  }

  @Test
  fun excludesDynamicAndAndroidOnlyVariantsWhenNeitherIsSupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = false, systemDynamicColorSupported = false)

    assertFalse(ThemeVariant.Dynamic in variants)
    assertFalse(ThemeVariant.SystemDynamic in variants)
    assertTrue(variants.none { it.isAndroidOnly })
    assertEquals(
      ThemeVariant.entries.filterNot { it == ThemeVariant.Dynamic || it.isAndroidOnly },
      variants,
    )
  }

  @Test
  fun excludesDynamicButKeepsAndroidOnlyWhenOnlySystemDynamicIsSupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = false, systemDynamicColorSupported = true)

    assertFalse(ThemeVariant.Dynamic in variants)
    assertTrue(ThemeVariant.SystemDynamic in variants)
    assertEquals(ThemeVariant.entries.filterNot { it == ThemeVariant.Dynamic }, variants)
  }

  @Test
  fun listIndexAccountsForDividerWhenBothAdaptiveAndPresetVariantsArePresent() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = true, systemDynamicColorSupported = true)

    assertEquals(0, themeVariantListIndex(variants, ThemeVariant.Dynamic))
    assertEquals(1, themeVariantListIndex(variants, ThemeVariant.SystemDynamic))
    // Divider occupies index 2
    assertEquals(3, themeVariantListIndex(variants, ThemeVariant.Solarized))
    assertEquals(4, themeVariantListIndex(variants, ThemeVariant.Forest))
  }

  @Test
  fun listIndexAccountsForDividerWhenOnlyDynamicIsSupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = true, systemDynamicColorSupported = false)

    assertEquals(0, themeVariantListIndex(variants, ThemeVariant.Dynamic))
    // Divider occupies index 1
    assertEquals(2, themeVariantListIndex(variants, ThemeVariant.Solarized))
    assertEquals(-1, themeVariantListIndex(variants, ThemeVariant.SystemDynamic))
  }

  @Test
  fun listIndexAccountsForDividerWhenOnlySystemDynamicIsSupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = false, systemDynamicColorSupported = true)

    assertEquals(0, themeVariantListIndex(variants, ThemeVariant.SystemDynamic))
    // Divider occupies index 1
    assertEquals(2, themeVariantListIndex(variants, ThemeVariant.Solarized))
    assertEquals(-1, themeVariantListIndex(variants, ThemeVariant.Dynamic))
  }

  @Test
  fun listIndexSkipsDividerWhenNoAdaptiveVariantsAreSupported() {
    val variants =
      availableThemeVariants(dynamicThemeSupported = false, systemDynamicColorSupported = false)

    assertEquals(0, themeVariantListIndex(variants, ThemeVariant.Solarized))
    assertEquals(1, themeVariantListIndex(variants, ThemeVariant.Forest))
    assertEquals(-1, themeVariantListIndex(variants, ThemeVariant.Dynamic))
    assertEquals(-1, themeVariantListIndex(variants, ThemeVariant.SystemDynamic))
  }
}
