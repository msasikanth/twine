/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 */

package dev.sasikanth.rss.reader.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry

@OptIn(ExperimentalComposeUiApi::class) actual fun String.toClipEntry(): ClipEntry = ClipEntry(this)

private object NoOpSubtlePageChangeHaptic : SubtlePageChangeHaptic {
  override fun perform() = Unit
}

@Composable
internal actual fun rememberSubtlePageChangeHaptic(): SubtlePageChangeHaptic {
  return NoOpSubtlePageChangeHaptic
}
