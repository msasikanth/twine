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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

class SpeechTextNormalizerTest {

  @Test
  fun normalizesDatesInMultipleFormats() {
    assertEquals(
      "Released on December twentieth, twenty twenty-six.",
      SpeechTextNormalizer.normalize("Released on 2026-12-20."),
    )
    assertEquals(
      "Updated December twentieth, twenty twenty-six and April third, twenty twenty-four.",
      SpeechTextNormalizer.normalize("Updated Dec. 20, 2026 and Apr 3, 2024."),
    )
    assertEquals(
      "Event on December twentieth, twenty twenty-six.",
      SpeechTextNormalizer.normalize("Event on 20th December 2026."),
    )
    assertEquals(
      "Scheduled for May fifteenth and December twentieth.",
      SpeechTextNormalizer.normalize("Scheduled for May 15 and Dec 20."),
    )
    assertEquals(
      "We may twenty people join? No, wait, May fifteenth works.",
      SpeechTextNormalizer.normalize("We may 20 people join? No, wait, May 15 works."),
    )
    assertEquals(
      "Shipped in December twenty twenty-six.",
      SpeechTextNormalizer.normalize("Shipped in Dec 2026."),
    )
    assertEquals(
      "Born on December twentieth, twenty twenty-six and July fourth, nineteen ninety-nine.",
      SpeechTextNormalizer.normalize("Born on 12/20/2026 and 07/04/1999."),
    )
    assertEquals(
      "European date December twentieth, twenty twenty-six.",
      SpeechTextNormalizer.normalize("European date 20/12/2026."),
    )
  }

  @Test
  fun normalizesTimes() {
    assertEquals(
      "Call at four forty-five P M or nine oh five A M or twelve P M.",
      SpeechTextNormalizer.normalize("Call at 4:45 PM or 9:05 a.m. or 12:00 PM."),
    )
    assertEquals(
      "Meeting starts at fourteen thirty and ends at nine oh five.",
      SpeechTextNormalizer.normalize("Meeting starts at 14:30 and ends at 09:05."),
    )
  }

  @Test
  fun normalizesCurrenciesPercentagesAndMultipliers() {
    assertEquals(
      "Raised one point five billion dollars and four point two million dollars and fifty thousand dollars.",
      SpeechTextNormalizer.normalize("Raised $1.5B and $4.2M and $50K."),
    )
    assertEquals(
      "Costs twelve dollars and fifty cents, nine pounds and ninety-nine pence, and four euros and fifty cents.",
      SpeechTextNormalizer.normalize("Costs $12.50, £9.99, and €4.50."),
    )
    assertEquals(
      "Only one dollar, twenty euros, five hundred rupees, and one thousand yen.",
      SpeechTextNormalizer.normalize("Only $1, €20, ₹500, and ¥1000."),
    )
    assertEquals(
      "Up forty-five percent, ninety-nine point nine percent, and minus three point five percent.",
      SpeechTextNormalizer.normalize("Up 45%, 99.9%, and -3.5%."),
    )
    assertEquals(
      "Speed is one point five times or two times faster.",
      SpeechTextNormalizer.normalize("Speed is 1.5x or 2x faster."),
    )
  }

  @Test
  fun normalizesVersionsUnitsIssuesFractionsDecadesOrdinalsRangesAndNumbers() {
    assertEquals(
      "Updated to version two point four point one from one point nine point zero.",
      SpeechTextNormalizer.normalize("Updated to v2.4.1 from 1.9.0."),
    )
    assertEquals(
      "Size is fifty-one megabytes, sixteen kilobytes, two point five gigabytes, five hundred milliseconds, sixty frames per second, one hundred twenty hertz, and two point four gigahertz.",
      SpeechTextNormalizer.normalize("Size is 51MB, 16 KB, 2.5GB, 500ms, 60fps, 120Hz, and 2.4GHz."),
    )
    assertEquals(
      "Fixed number one thousand seven hundred ninety-nine in the nineteen nineties and twenties.",
      SpeechTextNormalizer.normalize("Fixed #1799 in the 1990s and '20s."),
    )
    assertEquals(
      "Available twenty-four seven with one half or three quarters done.",
      SpeechTextNormalizer.normalize("Available 24/7 with 1/2 or 3/4 done."),
    )
    assertEquals(
      "Finished first, second, twenty-first, and one hundredth.",
      SpeechTextNormalizer.normalize("Finished 1st, 2nd, 21st, and 100th."),
    )
    assertEquals(
      "Spanning twenty twenty to twenty twenty-six across ten to twenty items.",
      SpeechTextNormalizer.normalize("Spanning 2020–2026 across 10-20 items."),
    )
    assertEquals(
      "Pi is three point one four and revenue hit one million two hundred fifty thousand in two thousand five.",
      SpeechTextNormalizer.normalize("Pi is 3.14 and revenue hit 1,250,000 in 2005."),
    )
  }

  @Test
  fun normalizesSymbolsAndAbbreviations() {
    assertEquals(
      "Twine runs at twenty-two degrees Celsius or seventy-two degrees Fahrenheit, approximately ten to twenty milliseconds.",
      SpeechTextNormalizer.normalize("Twine™ runs at 22°C or 72°F, ≈ 10 → 20ms."),
    )
    assertEquals(
      "Doctor Smith said, for example, Kotlin versus Java, et cetera, and more.",
      SpeechTextNormalizer.normalize("Dr. Smith said, e.g., Kotlin vs. Java, etc., & more."),
    )
  }

  @Test
  fun preservesNonEnglishScriptsUnchanged() {
    val korean = "2026년 12월 20일에 출시된 버전 2.4입니다."
    val japanese = "2026年12月20日にリリースされた51MBのアプリです。"
    assertEquals(korean, SpeechTextNormalizer.normalize(korean))
    assertEquals(japanese, SpeechTextNormalizer.normalize(japanese))
  }

  @Test
  fun preservesPlainProseUnchanged() {
    val plain = "The quick brown fox jumps over the lazy dog"
    assertEquals(plain, SpeechTextNormalizer.normalize(plain))
    val plainWithPeriod = "The quick brown fox jumps over the lazy dog."
    assertEquals(plainWithPeriod, SpeechTextNormalizer.normalize(plainWithPeriod))
  }

  @Test
  fun normalizesAllAbbreviationsBoundariesAndWhitespace() {
    assertEquals(
      "for example, that is, et cetera, approximately, versus",
      SpeechTextNormalizer.normalize("e.g., i.e., etc., approx., vs."),
    )
    assertEquals(
      "Mister, Missus, Miss, Doctor, Professor, Senior, Junior",
      SpeechTextNormalizer.normalize("Mr., Mrs., Ms., Dr., Prof., Sr., Jr."),
    )
    assertEquals(
      "for example, et cetera, versus",
      SpeechTextNormalizer.normalize("E.G., ETC., VS."),
    )
    assertEquals("dr., mr., prof.", SpeechTextNormalizer.normalize("dr., mr., prof."))
    assertEquals("aDr., testetc., xvs.", SpeechTextNormalizer.normalize("aDr., testetc., xvs."))
    assertEquals("Kotlin versus Java.", SpeechTextNormalizer.normalize("Kotlin vs Java."))
    assertEquals(
      "read and or write without delay with care",
      SpeechTextNormalizer.normalize("read and/or write w/o delay w/ care"),
    )
    assertEquals(
      "Doctor Smith versus Mister Jones",
      SpeechTextNormalizer.normalize("  Dr.   Smith\t\nvs.  Mr.  Jones  "),
    )
  }

  @Test
  fun normalizesGuardEdgeCases() {
    assertEquals(
      "nineties, nineteen nineties, and twenties.",
      SpeechTextNormalizer.normalize("'90s, 1990s, and ’20s."),
    )
    assertEquals("first place", SpeechTextNormalizer.normalize("1st place"))
    assertEquals("May first, twenty twenty-six", SpeechTextNormalizer.normalize("1st May 2026"))
    assertEquals(
      "December twentieth, twenty twenty-six",
      SpeechTextNormalizer.normalize("20th Dec., 2026"),
    )
    assertEquals("five hundred thousand views", SpeechTextNormalizer.normalize("500K views"))
    assertEquals(
      "one hundred in twenty twenty-six, total one million two hundred fifty thousand point five zero.",
      SpeechTextNormalizer.normalize("100 in 2026, total 1,250,000.50."),
    )
    assertEquals(
      "approximately ten to twenty milliseconds",
      SpeechTextNormalizer.normalize("≈ 10 -> 20ms"),
    )
  }

  @Test
  fun splitForSynthesisSplitsLongSegmentsWithoutDroppingWords() {
    val text = List(20) { "clause number $it has several words inside" }.joinToString(", ") + "."
    val parts = SpeechTextNormalizer.splitForSynthesis(text, maxChars = 180)
    assertTrue(parts.size > 1)
    assertTrue(parts.all { it.length <= 180 })
    assertEquals(text, parts.joinToString(" "))
  }

  @Test
  fun benchmarkNormalizationPerformanceOnLongArticle() {
    val sampleSegments =
      listOf(
        "Released on 2026-12-20, Twine v2.4.1 cuts memory usage by 32.5% to 51MB on Android 17.",
        "Revenue climbed from $1.2B in 2024 to $1.5B in Q4 2026, up 25% YoY at 4:45 PM.",
        "The team tested 120Hz displays at 60fps across 10–20 devices with ≈ 15ms latency.",
        "Dr. Smith noted that the quick brown fox jumps over the lazy dog without issue.",
        "Fixed #1799 and #2013 after reviewing 1,250,000 events from Dec. 19, 2026.",
        "Plain prose sentences without any digits or symbols take the fast path immediately.",
      )
    val workload = List(500) { sampleSegments[it % sampleSegments.size] }

    // Warm up regex/JIT before measuring.
    repeat(10) { SpeechTextNormalizer.normalize(sampleSegments[it % sampleSegments.size]) }
    val expectedLengths = sampleSegments.map { SpeechTextNormalizer.normalize(it).length }
    val expectedTotalChars = workload.indices.sumOf { expectedLengths[it % sampleSegments.size] }

    var totalCharsOut = 0
    val elapsed = measureTime {
      for (segment in workload) {
        totalCharsOut += SpeechTextNormalizer.normalize(segment).length
      }
    }
    val totalMs = elapsed.inWholeMicroseconds / 1000.0
    val avgMicros = elapsed.inWholeMicroseconds.toDouble() / workload.size
    println(
      "SpeechTextNormalizer benchmark: ${workload.size} segments in $totalMs ms (avg $avgMicros µs/segment, outChars=$totalCharsOut)"
    )
    assertTrue(totalCharsOut > 0)
    assertEquals(expectedTotalChars, totalCharsOut)
  }
}
