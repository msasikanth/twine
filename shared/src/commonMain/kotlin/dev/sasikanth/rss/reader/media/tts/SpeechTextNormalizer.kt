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

import kotlin.math.abs

object SpeechTextNormalizer {

  private const val DEFAULT_MAX_SYNTHESIS_CHARS = 280
  private const val FAST_PATH_SYMBOLS = "$€£₹¥%&+=@°×±≈≤≥→™®©/#"

  private val Ones =
    arrayOf(
      "zero",
      "one",
      "two",
      "three",
      "four",
      "five",
      "six",
      "seven",
      "eight",
      "nine",
      "ten",
      "eleven",
      "twelve",
      "thirteen",
      "fourteen",
      "fifteen",
      "sixteen",
      "seventeen",
      "eighteen",
      "nineteen",
    )

  private val Tens =
    arrayOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

  private val TensPlural =
    arrayOf(
      "",
      "tens",
      "twenties",
      "thirties",
      "forties",
      "fifties",
      "sixties",
      "seventies",
      "eighties",
      "nineties",
    )

  private val OrdinalExact =
    mapOf(
      0 to "zeroth",
      1 to "first",
      2 to "second",
      3 to "third",
      4 to "fourth",
      5 to "fifth",
      6 to "sixth",
      7 to "seventh",
      8 to "eighth",
      9 to "ninth",
      10 to "tenth",
      11 to "eleventh",
      12 to "twelfth",
      13 to "thirteenth",
      14 to "fourteenth",
      15 to "fifteenth",
      16 to "sixteenth",
      17 to "seventeenth",
      18 to "eighteenth",
      19 to "nineteenth",
      20 to "twentieth",
      30 to "thirtieth",
      40 to "fortieth",
      50 to "fiftieth",
      60 to "sixtieth",
      70 to "seventieth",
      80 to "eightieth",
      90 to "ninetieth",
    )

  private val MonthNames =
    mapOf(
      "jan" to "January",
      "january" to "January",
      "feb" to "February",
      "february" to "February",
      "mar" to "March",
      "march" to "March",
      "apr" to "April",
      "april" to "April",
      "may" to "May",
      "jun" to "June",
      "june" to "June",
      "jul" to "July",
      "july" to "July",
      "aug" to "August",
      "august" to "August",
      "sep" to "September",
      "sept" to "September",
      "september" to "September",
      "oct" to "October",
      "october" to "October",
      "nov" to "November",
      "november" to "November",
      "dec" to "December",
      "december" to "December",
    )

  private val MonthNumbers =
    arrayOf(
      "",
      "January",
      "February",
      "March",
      "April",
      "May",
      "June",
      "July",
      "August",
      "September",
      "October",
      "November",
      "December",
    )

  private val CommonFractions =
    mapOf(
      "1/2" to "one half",
      "1/3" to "one third",
      "2/3" to "two thirds",
      "1/4" to "one quarter",
      "3/4" to "three quarters",
      "1/5" to "one fifth",
      "2/5" to "two fifths",
      "3/5" to "three fifths",
      "4/5" to "four fifths",
      "1/8" to "one eighth",
      "3/8" to "three eighths",
      "5/8" to "five eighths",
      "7/8" to "seven eighths",
    )

  private const val MONTH_PATTERN_NO_MAY =
    "January|February|March|April|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sept|Sep|Oct|Nov|Dec"
  private const val MONTH_PATTERN = "$MONTH_PATTERN_NO_MAY|May"

  private val TrademarkRegex = Regex("[™®©]")
  private val CelsiusRegex = Regex("°\\s*C\\b")
  private val FahrenheitRegex = Regex("°\\s*F\\b")
  private val TimesBetweenDigitsRegex = Regex("(\\d)\\s*×\\s*(\\d)")
  private val ArrowRegex = Regex("\\s*(?:→|->)\\s*")

  private val IsoDateRegex = Regex("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b")
  private val MonthDayYearRegex =
    Regex(
      "\\b($MONTH_PATTERN)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})\\b",
      RegexOption.IGNORE_CASE,
    )
  private val DayMonthYearRegex =
    Regex(
      "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+($MONTH_PATTERN)\\.?,?\\s+(\\d{4})\\b",
      RegexOption.IGNORE_CASE,
    )
  private val MonthDayRegex =
    Regex(
      "\\b(?:($MONTH_PATTERN_NO_MAY)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?|(May)\\s+(\\d{1,2})(?:st|nd|rd|th)?)\\b(?!\\s*\\d{4})"
    )
  private val MonthYearRegex =
    Regex("\\b($MONTH_PATTERN)\\.?\\s+(19\\d{2}|20\\d{2})\\b", RegexOption.IGNORE_CASE)
  private val NumericSlashDateRegex = Regex("\\b(\\d{1,2})/(\\d{1,2})/(19\\d{2}|20\\d{2})\\b")

  private val Time12HourRegex =
    Regex("\\b(1[0-2]|0?[1-9]):([0-5]\\d)\\s*([ap])(?:\\.m\\.|m\\b)", RegexOption.IGNORE_CASE)
  private val Time24HourRegex = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b(?!:\\d)")

  private val CurrencyScaleRegex =
    Regex(
      "([$€£₹¥])(\\d+(?:,\\d{3})*(?:\\.\\d+)?)\\s*(K|M|B|T|thousand|million|billion|trillion)\\b",
      RegexOption.IGNORE_CASE,
    )
  private val CurrencyDecimalRegex = Regex("([$€£₹¥])(\\d+(?:,\\d{3})*)\\.(\\d{2})\\b")
  private val CurrencyWholeRegex = Regex("([$€£₹¥])(\\d+(?:,\\d{3})*(?:\\.\\d+)?)")

  private val PercentRegex = Regex("(-?\\d+(?:,\\d{3})*(?:\\.\\d+)?)%")

  private val PrefixedVersionRegex = Regex("\\bv(\\d+(?:\\.\\d+)+)\\b", RegexOption.IGNORE_CASE)
  private val MultiDotNumberRegex = Regex("\\b(\\d+\\.\\d+\\.\\d+(?:\\.\\d+)*)\\b")

  private val DataAndTechUnitsRegex =
    Regex(
      "\\b(\\d+(?:,\\d{3})*(?:\\.\\d+)?)\\s*(GB|MB|KB|TB|PB|ms|fps|GHz|MHz|kHz|Hz|km|kg|cm|mm|px|dp)\\b"
    )
  private val MagnitudeSuffixRegex = Regex("\\b(\\d+(?:,\\d{3})*(?:\\.\\d+)?)([kKMBT])\\b")

  private val IssueNumberRegex = Regex("#(\\d+)")
  private val FractionRegex = Regex("\\b(1/2|1/3|2/3|1/4|3/4|1/5|2/5|3/5|4/5|1/8|3/8|5/8|7/8)\\b")

  private val FullDecadeRegex = Regex("\\b(1[0-9]|20)([1-9]0|00)s\\b")
  private val ShortDecadeRegex = Regex("(?<!\\w)['’]([1-9]0)s\\b")

  private val OrdinalRegex = Regex("\\b(\\d{1,4})(st|nd|rd|th)\\b", RegexOption.IGNORE_CASE)
  private val MultiplierRegex = Regex("\\b(\\d+(?:\\.\\d+)?)x\\b", RegexOption.IGNORE_CASE)

  private val YearRangeRegex = Regex("\\b(19\\d{2}|20\\d{2})\\s*[–—-]\\s*(19\\d{2}|20\\d{2})\\b")
  private val NumberRangeRegex = Regex("\\b(\\d+)\\s*[–—-]\\s*(\\d+)\\b")

  private val NegativeOrDecimalOrIntRegex =
    Regex(
      "(?<![\\w.])(-?)(\\d{1,3}(?:,\\d{3})+\\.\\d+|\\d{1,3}(?:,\\d{3})+|\\d+\\.\\d+|\\d+)(?!\\w)"
    )

  private val AbbrEgRegex = Regex("\\be\\.g\\.", RegexOption.IGNORE_CASE)
  private val AbbrIeRegex = Regex("\\bi\\.e\\.", RegexOption.IGNORE_CASE)
  private val AbbrEtcRegex = Regex("\\betc\\.", RegexOption.IGNORE_CASE)
  private val AbbrApproxRegex = Regex("\\bapprox\\.", RegexOption.IGNORE_CASE)
  private val AbbrVsDotRegex = Regex("\\bvs\\.", RegexOption.IGNORE_CASE)
  private val AbbrVsRegex = Regex("\\bvs\\b", RegexOption.IGNORE_CASE)
  private val AbbrMrRegex = Regex("\\bMr\\.")
  private val AbbrMrsRegex = Regex("\\bMrs\\.")
  private val AbbrMsRegex = Regex("\\bMs\\.")
  private val AbbrDrRegex = Regex("\\bDr\\.")
  private val AbbrProfRegex = Regex("\\bProf\\.")
  private val AbbrSrRegex = Regex("\\bSr\\.")
  private val AbbrJrRegex = Regex("\\bJr\\.")
  private val AndOrRegex = Regex("\\band/or\\b", RegexOption.IGNORE_CASE)
  private val WithoutRegex = Regex("\\bw/o\\b", RegexOption.IGNORE_CASE)
  private val WithSlashRegex = Regex("\\bw/(?=\\s*\\w)", RegexOption.IGNORE_CASE)
  private val MultiWhitespaceRegex = Regex("\\s+")

  fun normalize(text: String): String {
    if (text.isBlank()) return text

    var letterCount = 0
    var asciiLetterCount = 0
    var hasDigit = false
    var hasSymbol = false
    var hasDot = false

    for (i in text.indices) {
      val ch = text[i]
      when {
        ch in 'a'..'z' || ch in 'A'..'Z' -> {
          letterCount++
          asciiLetterCount++
        }
        ch.isLetter() -> letterCount++
        ch in '0'..'9' -> hasDigit = true
        ch == '.' -> hasDot = true
        ch in FAST_PATH_SYMBOLS -> hasSymbol = true
      }
    }

    if (letterCount > 0 && asciiLetterCount.toFloat() / letterCount < 0.95f) {
      return text
    }
    if (!hasDigit && !hasSymbol && !hasDot) {
      return text
    }

    var result = text

    if (hasSymbol) {
      result = result.replace(TrademarkRegex, "")
      result = result.replace(CelsiusRegex, " degrees Celsius")
      result = result.replace(FahrenheitRegex, " degrees Fahrenheit")
      result = result.replace("°", " degrees")
      result = result.replace("±", " plus or minus ")
      result = result.replace("≈", " approximately ")
      result = result.replace("≥", " greater than or equal to ")
      result = result.replace("≤", " less than or equal to ")
      result = result.replace(ArrowRegex, " to ")
      result = result.replace(TimesBetweenDigitsRegex, "$1 by $2")
    }

    if (hasDigit) {
      result = normalizeDates(result)
      result = normalizeTimes(result)
      result = normalizeCurrencies(result)
      result = normalizePercentages(result)
      result = normalizeVersions(result)
      result = normalizeUnitsAndMagnitudes(result)
      result =
        IssueNumberRegex.replace(result) { match ->
          "number ${numberToWordsOrDigits(match.groupValues[1])}"
        }
      result = result.replace("24/7", "twenty-four seven")
      result =
        FractionRegex.replace(result) { match -> CommonFractions[match.value] ?: match.value }
      result = normalizeDecades(result)
      result = normalizeOrdinals(result)
      result = normalizeMultipliers(result)
      result = normalizeRanges(result)
      result = normalizeNumbers(result)
    }

    if (hasDot || hasSymbol || result.contains("vs", ignoreCase = true)) {
      result = normalizeAbbreviationsAndSymbols(result)
    }

    return result.replace(MultiWhitespaceRegex, " ").trim()
  }

  fun splitForSynthesis(text: String, maxChars: Int = DEFAULT_MAX_SYNTHESIS_CHARS): List<String> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.length <= maxChars) return listOf(trimmed)

    val chunks = mutableListOf<String>()
    var remaining = trimmed

    while (remaining.length > maxChars) {
      val window = remaining.substring(0, maxChars)
      val minSplit = maxChars / 3
      val splitIndex =
        maxOf(
            window.lastIndexOf("; "),
            window.lastIndexOf(": "),
            window.lastIndexOf(" — "),
            window.lastIndexOf(", "),
          )
          .takeIf { it >= minSplit }
          ?.let { index -> if (window.startsWith(" — ", index)) index + 3 else index + 1 }
          ?: window.lastIndexOf(' ').takeIf { it >= minSplit }
          ?: maxChars

      val head = remaining.substring(0, splitIndex).trim()
      if (head.isNotEmpty()) {
        chunks += head
      }
      remaining = remaining.substring(splitIndex).trim()
    }

    if (remaining.isNotEmpty()) {
      chunks += remaining
    }

    return chunks
  }

  private fun normalizeDates(text: String): String {
    var result = text
    result =
      IsoDateRegex.replace(result) { match ->
        val year = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val month = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val day = match.groupValues[3].toIntOrNull() ?: return@replace match.value
        if (month in 1..12 && day in 1..31 && year in 1000..2999) {
          "${MonthNumbers[month]} ${ordinalToWords(day)}, ${yearToWords(year)}"
        } else {
          match.value
        }
      }

    result =
      MonthDayYearRegex.replace(result) { match ->
        val month = MonthNames[match.groupValues[1].lowercase()] ?: return@replace match.value
        val day = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val year = match.groupValues[3].toIntOrNull() ?: return@replace match.value
        if (day in 1..31 && year in 1000..2999) {
          "$month ${ordinalToWords(day)}, ${yearToWords(year)}"
        } else {
          match.value
        }
      }

    result =
      DayMonthYearRegex.replace(result) { match ->
        val day = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val month = MonthNames[match.groupValues[2].lowercase()] ?: return@replace match.value
        val year = match.groupValues[3].toIntOrNull() ?: return@replace match.value
        if (day in 1..31 && year in 1000..2999) {
          "$month ${ordinalToWords(day)}, ${yearToWords(year)}"
        } else {
          match.value
        }
      }

    result =
      MonthDayRegex.replace(result) { match ->
        val rawMonth = match.groupValues[1].ifEmpty { match.groupValues[3] }
        val rawDay = match.groupValues[2].ifEmpty { match.groupValues[4] }
        val month = MonthNames[rawMonth.lowercase()] ?: return@replace match.value
        val day = rawDay.toIntOrNull() ?: return@replace match.value
        if (day in 1..31) {
          "$month ${ordinalToWords(day)}"
        } else {
          match.value
        }
      }

    result =
      MonthYearRegex.replace(result) { match ->
        val month = MonthNames[match.groupValues[1].lowercase()] ?: return@replace match.value
        val year = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        "$month ${yearToWords(year)}"
      }

    result =
      NumericSlashDateRegex.replace(result) { match ->
        val first = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val second = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val year = match.groupValues[3].toIntOrNull() ?: return@replace match.value
        val (month, day) =
          when {
            first in 1..12 && second in 1..31 -> first to second
            first in 13..31 && second in 1..12 -> second to first
            else -> return@replace match.value
          }
        "${MonthNumbers[month]} ${ordinalToWords(day)}, ${yearToWords(year)}"
      }

    return result
  }

  private fun normalizeTimes(text: String): String {
    if (!text.contains(':')) return text
    var result =
      Time12HourRegex.replace(text) { match ->
        val hour = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val minute = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val meridiem = if (match.groupValues[3].equals("a", ignoreCase = true)) "A M" else "P M"
        val minuteWords = formatMinuteWords(minute, omitOnZero = true)
        if (minuteWords.isEmpty()) {
          "${numberToWords(hour.toLong())} $meridiem"
        } else {
          "${numberToWords(hour.toLong())} $minuteWords $meridiem"
        }
      }

    result =
      Time24HourRegex.replace(result) { match ->
        val hour = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val minute = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val hourWords = numberToWords(hour.toLong())
        val minuteWords =
          if (minute == 0) "hundred" else formatMinuteWords(minute, omitOnZero = false)
        "$hourWords $minuteWords"
      }

    return result
  }

  private fun formatMinuteWords(minute: Int, omitOnZero: Boolean): String =
    when {
      minute == 0 -> if (omitOnZero) "" else "oh clock"
      minute < 10 -> "oh ${Ones[minute]}"
      else -> numberToWords(minute.toLong())
    }

  private fun normalizeCurrencies(text: String): String {
    if (
      !text.contains('$') &&
        !text.contains('€') &&
        !text.contains('£') &&
        !text.contains('₹') &&
        !text.contains('¥')
    ) {
      return text
    }

    var result =
      CurrencyScaleRegex.replace(text) { match ->
        val symbol = match.groupValues[1][0]
        val rawNumber = match.groupValues[2].replace(",", "")
        val scale =
          when (match.groupValues[3].lowercase()) {
            "k",
            "thousand" -> "thousand"
            "m",
            "million" -> "million"
            "b",
            "billion" -> "billion"
            "t",
            "trillion" -> "trillion"
            else -> return@replace match.value
          }
        val numWords = decimalOrIntToWords(rawNumber) ?: return@replace match.value
        val (_, plural) = currencyNames(symbol)
        "$numWords $scale $plural"
      }

    result =
      CurrencyDecimalRegex.replace(result) { match ->
        val symbol = match.groupValues[1][0]
        val whole =
          match.groupValues[2].replace(",", "").toLongOrNull() ?: return@replace match.value
        val cents = match.groupValues[3].toIntOrNull() ?: return@replace match.value
        val (singular, plural) = currencyNames(symbol)
        val majorLabel = if (whole == 1L) singular else plural
        if (cents == 0) {
          "${numberToWords(whole)} $majorLabel"
        } else {
          val (subSingular, subPlural) = currencySubunitNames(symbol)
          if (subSingular == null || subPlural == null) {
            "${numberToWords(whole)} point ${digitsToWords(match.groupValues[3])} $plural"
          } else {
            val minorLabel = if (cents == 1) subSingular else subPlural
            "${numberToWords(whole)} $majorLabel and ${numberToWords(cents.toLong())} $minorLabel"
          }
        }
      }

    result =
      CurrencyWholeRegex.replace(result) { match ->
        val symbol = match.groupValues[1][0]
        val rawNumber = match.groupValues[2].replace(",", "")
        val (singular, plural) = currencyNames(symbol)
        val isSingular = rawNumber == "1"
        val numWords = decimalOrIntToWords(rawNumber) ?: return@replace match.value
        "$numWords ${if (isSingular) singular else plural}"
      }

    return result
  }

  private fun currencyNames(symbol: Char): Pair<String, String> =
    when (symbol) {
      '$' -> "dollar" to "dollars"
      '€' -> "euro" to "euros"
      '£' -> "pound" to "pounds"
      '₹' -> "rupee" to "rupees"
      '¥' -> "yen" to "yen"
      else -> "dollar" to "dollars"
    }

  private fun currencySubunitNames(symbol: Char): Pair<String?, String?> =
    when (symbol) {
      '$' -> "cent" to "cents"
      '€' -> "cent" to "cents"
      '£' -> "penny" to "pence"
      '₹' -> "paisa" to "paise"
      else -> null to null
    }

  private fun normalizePercentages(text: String): String {
    if (!text.contains('%')) return text
    return PercentRegex.replace(text) { match ->
      val raw = match.groupValues[1]
      val negative = raw.startsWith('-')
      val cleaned = raw.removePrefix("-").replace(",", "")
      val numWords = decimalOrIntToWords(cleaned) ?: return@replace match.value
      if (negative) "minus $numWords percent" else "$numWords percent"
    }
  }

  private fun normalizeVersions(text: String): String {
    if (!text.contains('.')) return text
    var result =
      PrefixedVersionRegex.replace(text) { match ->
        val parts =
          match.groupValues[1].split('.').joinToString(" point ") { numberToWordsOrDigits(it) }
        "version $parts"
      }
    result =
      MultiDotNumberRegex.replace(result) { match ->
        match.groupValues[1].split('.').joinToString(" point ") { numberToWordsOrDigits(it) }
      }
    return result
  }

  private fun normalizeUnitsAndMagnitudes(text: String): String {
    var result =
      DataAndTechUnitsRegex.replace(text) { match ->
        val rawNumber = match.groupValues[1].replace(",", "")
        val unit = match.groupValues[2]
        val isSingular = rawNumber == "1"
        val spokenUnit =
          when (unit) {
            "GB" -> if (isSingular) "gigabyte" else "gigabytes"
            "MB" -> if (isSingular) "megabyte" else "megabytes"
            "KB" -> if (isSingular) "kilobyte" else "kilobytes"
            "TB" -> if (isSingular) "terabyte" else "terabytes"
            "PB" -> if (isSingular) "petabyte" else "petabytes"
            "ms" -> if (isSingular) "millisecond" else "milliseconds"
            "fps" -> "frames per second"
            "GHz" -> "gigahertz"
            "MHz" -> "megahertz"
            "kHz" -> "kilohertz"
            "Hz" -> "hertz"
            "km" -> if (isSingular) "kilometer" else "kilometers"
            "kg" -> if (isSingular) "kilogram" else "kilograms"
            "cm" -> if (isSingular) "centimeter" else "centimeters"
            "mm" -> if (isSingular) "millimeter" else "millimeters"
            "px" -> if (isSingular) "pixel" else "pixels"
            "dp" -> "D P"
            else -> return@replace match.value
          }
        val numWords = decimalOrIntToWords(rawNumber) ?: return@replace match.value
        "$numWords $spokenUnit"
      }

    result =
      MagnitudeSuffixRegex.replace(result) { match ->
        val rawNumber = match.groupValues[1].replace(",", "")
        val suffix =
          when (match.groupValues[2]) {
            "k",
            "K" -> "thousand"
            "M" -> "million"
            "B" -> "billion"
            "T" -> "trillion"
            else -> return@replace match.value
          }
        val numWords = decimalOrIntToWords(rawNumber) ?: return@replace match.value
        "$numWords $suffix"
      }

    return result
  }

  private fun normalizeDecades(text: String): String {
    if (!text.contains('s')) return text
    var result =
      FullDecadeRegex.replace(text) { match ->
        val century = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val decade = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val centuryWord = numberToWords(century.toLong())
        val decadeWord = if (decade == 0) "hundreds" else TensPlural[decade / 10]
        "$centuryWord $decadeWord"
      }
    result =
      ShortDecadeRegex.replace(result) { match ->
        val decade = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        TensPlural[decade / 10]
      }
    return result
  }

  private fun normalizeOrdinals(text: String): String {
    return OrdinalRegex.replace(text) { match ->
      val num = match.groupValues[1].toIntOrNull() ?: return@replace match.value
      val suffix = match.groupValues[2].lowercase()
      val expectedSuffix =
        when {
          num % 100 in 11..13 -> "th"
          num % 10 == 1 -> "st"
          num % 10 == 2 -> "nd"
          num % 10 == 3 -> "rd"
          else -> "th"
        }
      if (suffix == expectedSuffix) ordinalToWords(num) else match.value
    }
  }

  private fun normalizeMultipliers(text: String): String {
    if (!text.contains('x') && !text.contains('X')) return text
    return MultiplierRegex.replace(text) { match ->
      val raw = match.groupValues[1]
      val numWords = decimalOrIntToWords(raw) ?: return@replace match.value
      "$numWords times"
    }
  }

  private fun normalizeRanges(text: String): String {
    if (!text.contains('-') && !text.contains('–') && !text.contains('—')) return text
    var result =
      YearRangeRegex.replace(text) { match ->
        val startYear = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val endYear = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        "${yearToWords(startYear)} to ${yearToWords(endYear)}"
      }
    result =
      NumberRangeRegex.replace(result) { match ->
        val start = match.groupValues[1]
        val end = match.groupValues[2]
        "${numberToWordsOrDigits(start)} to ${numberToWordsOrDigits(end)}"
      }
    return result
  }

  private fun normalizeNumbers(text: String): String {
    return NegativeOrDecimalOrIntRegex.replace(text) { match ->
      val negative = match.groupValues[1].isNotEmpty()
      val raw = match.groupValues[2]
      val cleaned = raw.replace(",", "")
      val spoken =
        if (!cleaned.contains('.') && cleaned.length == 4 && !negative) {
          val year = cleaned.toIntOrNull()
          if (year != null && year in 1900..2099 && !raw.contains(',')) {
            yearToWords(year)
          } else {
            numberToWordsOrDigits(cleaned)
          }
        } else {
          decimalOrIntToWords(cleaned) ?: return@replace match.value
        }
      if (negative) "minus $spoken" else spoken
    }
  }

  private fun normalizeAbbreviationsAndSymbols(text: String): String {
    var result = text
    result = AbbrEgRegex.replace(result, "for example")
    result = AbbrIeRegex.replace(result, "that is")
    result = AbbrEtcRegex.replace(result, "et cetera")
    result = AbbrApproxRegex.replace(result, "approximately")
    result = AbbrVsDotRegex.replace(result, "versus")
    result = AbbrVsRegex.replace(result, "versus")
    result = AbbrMrRegex.replace(result, "Mister")
    result = AbbrMrsRegex.replace(result, "Missus")
    result = AbbrMsRegex.replace(result, "Miss")
    result = AbbrDrRegex.replace(result, "Doctor")
    result = AbbrProfRegex.replace(result, "Professor")
    result = AbbrSrRegex.replace(result, "Senior")
    result = AbbrJrRegex.replace(result, "Junior")
    result = AndOrRegex.replace(result, "and or")
    result = WithoutRegex.replace(result, "without")
    result = WithSlashRegex.replace(result, "with ")
    result = result.replace("&", " and ")
    return result
  }

  private fun decimalOrIntToWords(cleaned: String): String? {
    val dotIndex = cleaned.indexOf('.')
    if (dotIndex < 0) return numberToWordsOrDigits(cleaned)
    val wholePart = cleaned.substring(0, dotIndex)
    val fracPart = cleaned.substring(dotIndex + 1)
    if (wholePart.isEmpty() || fracPart.isEmpty()) return null
    val wholeWords = numberToWordsOrDigits(wholePart)
    val fracWords = digitsToWords(fracPart)
    return "$wholeWords point $fracWords"
  }

  private fun numberToWordsOrDigits(digits: String): String {
    if (digits.isEmpty()) return ""
    if (digits.length > 1 && digits[0] == '0') {
      return digitsToWords(digits)
    }
    if (digits.length > 12) {
      return digitsToWords(digits)
    }
    val value = digits.toLongOrNull() ?: return digitsToWords(digits)
    return numberToWords(value)
  }

  private fun digitsToWords(digits: String): String =
    digits.mapNotNull { ch -> if (ch in '0'..'9') Ones[ch - '0'] else null }.joinToString(" ")

  private fun yearToWords(year: Int): String {
    return when {
      year == 2000 -> "two thousand"
      year in 2001..2009 -> "two thousand ${Ones[year - 2000]}"
      year in 1000..2999 -> {
        val high = year / 100
        val low = year % 100
        val highWords = numberToWords(high.toLong())
        when {
          low == 0 -> "$highWords hundred"
          low < 10 -> "$highWords oh ${Ones[low]}"
          else -> "$highWords ${numberToWords(low.toLong())}"
        }
      }
      else -> numberToWords(year.toLong())
    }
  }

  private fun ordinalToWords(number: Int): String {
    OrdinalExact[number]?.let {
      return it
    }
    if (number < 0) return "minus ${ordinalToWords(abs(number))}"
    if (number < 100) {
      val tenPart = (number / 10) * 10
      val onePart = number % 10
      return "${Tens[tenPart / 10]}-${OrdinalExact[onePart]}"
    }
    if (number < 1000) {
      val hundreds = number / 100
      val remainder = number % 100
      return if (remainder == 0) {
        "${Ones[hundreds]} hundredth"
      } else {
        "${Ones[hundreds]} hundred ${ordinalToWords(remainder)}"
      }
    }
    val thousands = number / 1000
    val remainder = number % 1000
    return if (remainder == 0) {
      "${numberToWords(thousands.toLong())} thousandth"
    } else {
      "${numberToWords(thousands.toLong())} thousand ${ordinalToWords(remainder)}"
    }
  }

  private fun numberToWords(value: Long): String {
    if (value == 0L) return Ones[0]
    if (value < 0L) return "minus ${numberToWords(-value)}"

    val parts = mutableListOf<String>()
    var remaining = value

    val scales = arrayOf(1_000_000_000L to "billion", 1_000_000L to "million", 1_000L to "thousand")
    for ((divisor, label) in scales) {
      if (remaining >= divisor) {
        val count = remaining / divisor
        parts += "${underThousandToWords(count.toInt())} $label"
        remaining %= divisor
      }
    }
    if (remaining > 0L) {
      parts += underThousandToWords(remaining.toInt())
    }
    return parts.joinToString(" ")
  }

  private fun underThousandToWords(number: Int): String {
    if (number < 20) return Ones[number]
    if (number < 100) {
      val ten = number / 10
      val one = number % 10
      return if (one == 0) Tens[ten] else "${Tens[ten]}-${Ones[one]}"
    }
    val hundred = number / 100
    val remainder = number % 100
    return if (remainder == 0) {
      "${Ones[hundred]} hundred"
    } else {
      "${Ones[hundred]} hundred ${underThousandToWords(remainder)}"
    }
  }
}
