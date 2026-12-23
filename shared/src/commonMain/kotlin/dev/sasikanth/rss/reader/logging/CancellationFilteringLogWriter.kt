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

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import kotlin.coroutines.cancellation.CancellationException

internal class CancellationFilteringLogWriter(private val delegate: LogWriter) : LogWriter() {

  override fun isLoggable(tag: String, severity: Severity): Boolean {
    return delegate.isLoggable(tag, severity)
  }

  override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
    if (throwable is CancellationException) return
    delegate.log(severity, message, tag, throwable)
  }
}
