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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CancellationFilteringLogWriterTest {

  private class RecordingLogWriter(private val loggable: Boolean = true) : LogWriter() {
    data class Entry(
      val severity: Severity,
      val message: String,
      val tag: String,
      val throwable: Throwable?,
    )

    val entries = mutableListOf<Entry>()

    override fun isLoggable(tag: String, severity: Severity): Boolean = loggable

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
      entries.add(Entry(severity, message, tag, throwable))
    }
  }

  private class CustomCancellationException(message: String) : CancellationException(message)

  @Test
  fun dropsLogsWithCancellationException() {
    val delegate = RecordingLogWriter()
    val writer = CancellationFilteringLogWriter(delegate)

    writer.log(Severity.Error, "cancelled", "Tag", CancellationException("Job was cancelled"))
    writer.log(Severity.Warn, "custom cancelled", "Tag", CustomCancellationException("cancelled"))

    assertTrue(delegate.entries.isEmpty())
  }

  @Test
  fun forwardsNonCancellationThrowablesAndNullThrowables() {
    val delegate = RecordingLogWriter()
    val writer = CancellationFilteringLogWriter(delegate)
    val error = IllegalStateException("boom")

    writer.log(Severity.Error, "failure", "Tag", error)
    writer.log(Severity.Info, "info", "Tag", null)

    assertEquals(2, delegate.entries.size)
    assertEquals(error, delegate.entries[0].throwable)
    assertEquals(null, delegate.entries[1].throwable)
  }

  @Test
  fun delegatesIsLoggable() {
    assertTrue(
      CancellationFilteringLogWriter(RecordingLogWriter(loggable = true))
        .isLoggable("T", Severity.Warn)
    )
    assertFalse(
      CancellationFilteringLogWriter(RecordingLogWriter(loggable = false))
        .isLoggable("T", Severity.Warn)
    )
  }
}
