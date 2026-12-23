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

package dev.sasikanth.rss.reader.logging

import co.touchlab.crashkios.bugsnag.BugsnagKotlin
import kotlin.coroutines.cancellation.CancellationException

actual object CrashReporter {
  actual fun log(exception: Throwable) {
    if (exception is CancellationException) return
    BugsnagKotlin.sendHandledException(exception)
  }

  actual fun setCustomValue(section: String, key: String, value: String?) {
    if (value != null) {
      BugsnagKotlin.setCustomValue(section, key, value)
    }
  }

  actual fun leaveBreadcrumb(message: String) {
    // No direct Bugsnag import here for now.
    // We can use platform API if needed or just skip.
    // Actually, on iOS we might want to use Bugsnag directly if available.
  }
}
