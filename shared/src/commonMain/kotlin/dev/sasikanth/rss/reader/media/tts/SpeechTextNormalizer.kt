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
  private const val MONTH_BEFORE_DIGIT = 1
  private const val DIGIT_BEFORE_MONTH = 2

  private val NumberScales =
    arrayOf(1_000_000_000L to "billion", 1_000_000L to "million", 1_000L to "thousand")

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
    "Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?"
  private const val MONTH_PATTERN = "$MONTH_PATTERN_NO_MAY|May"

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
    Regex("(?<![\\w.])(-?)((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?)(?!\\w)")

  private val AbbrVsRegex = Regex("\\bvs\\b", RegexOption.IGNORE_CASE)
  private val AndOrRegex = Regex("\\band/or\\b", RegexOption.IGNORE_CASE)
  private val WithoutRegex = Regex("\\bw/o\\b", RegexOption.IGNORE_CASE)
  private val WithSlashRegex = Regex("\\bw/(?=\\s*\\w)", RegexOption.IGNORE_CASE)

  fun normalize(text: String): String {
    if (text.isBlank()) return text

    var letterCount = 0
    var asciiLetterCount = 0
    var hasDigit = false
    var hasDot = false
    var hasSymbol = false
    var hasCurrency = false
    var hasPercent = false
    var hasHash = false
    var hasSlash = false
    var hasAmpersand = false
    var hasTrademark = false
    var hasDegree = false
    var hasMathSymbol = false
    var hasTimesSign = false
    var hasArrow = false
    var hasVs = false

    for (i in text.indices) {
      val ch = text[i]
      when (ch) {
        in 'a'..'z',
        in 'A'..'Z' -> {
          letterCount++
          asciiLetterCount++
          if ((ch == 's' || ch == 'S') && i > 0 && (text[i - 1] == 'v' || text[i - 1] == 'V')) {
            hasVs = true
          }
        }
        in '0'..'9' -> hasDigit = true
        '.' -> hasDot = true
        '$',
        '€',
        '£',
        '₹',
        '¥' -> {
          hasSymbol = true
          hasCurrency = true
        }
        '%' -> {
          hasSymbol = true
          hasPercent = true
        }
        '#' -> {
          hasSymbol = true
          hasHash = true
        }
        '/' -> {
          hasSymbol = true
          hasSlash = true
        }
        '&' -> {
          hasSymbol = true
          hasAmpersand = true
        }
        '™',
        '®',
        '©' -> {
          hasSymbol = true
          hasTrademark = true
        }
        '°' -> {
          hasSymbol = true
          hasDegree = true
        }
        '±',
        '≈',
        '≤',
        '≥' -> {
          hasSymbol = true
          hasMathSymbol = true
        }
        '×' -> {
          hasSymbol = true
          hasTimesSign = true
        }
        '→' -> {
          hasSymbol = true
          hasArrow = true
        }
        '+',
        '=',
        '@' -> hasSymbol = true
        '>' -> {
          if (i > 0 && text[i - 1] == '-') {
            hasArrow = true
          }
        }
        else -> {
          if (ch.isLetter()) letterCount++
        }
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
      if (hasTrademark) {
        result = result.filterNot { it == '™' || it == '®' || it == '©' }
      }
      if (hasDegree) {
        result = result.replace(CelsiusRegex, " degrees Celsius")
        result = result.replace(FahrenheitRegex, " degrees Fahrenheit")
        if (result.contains('°')) {
          result = result.replace("°", " degrees")
        }
      }
      if (hasMathSymbol) {
        if (result.contains('±')) result = result.replace("±", " plus or minus ")
        if (result.contains('≈')) result = result.replace("≈", " approximately ")
        if (result.contains('≥')) result = result.replace("≥", " greater than or equal to ")
        if (result.contains('≤')) result = result.replace("≤", " less than or equal to ")
      }
      if (hasArrow) {
        result = result.replace(ArrowRegex, " to ")
      }
      if (hasTimesSign) {
        result = result.replace(TimesBetweenDigitsRegex, "$1 by $2")
      }
    }

    if (hasDigit) {
      result = normalizeDates(result)
      result = normalizeTimes(result)
      if (hasCurrency) {
        result = normalizeCurrencies(result)
      }
      if (hasPercent) {
        result = normalizePercentages(result)
      }
      result = normalizeVersions(result)
      result = normalizeUnitsAndMagnitudes(result)
      if (hasHash) {
        result =
          IssueNumberRegex.replace(result) { match ->
            "number ${numberToWordsOrDigits(match.groupValues[1])}"
          }
      }
      if (hasSlash && result.contains('/')) {
        result = result.replace("24/7", "twenty-four seven")
        if (result.contains('/')) {
          result =
            FractionRegex.replace(result) { match -> CommonFractions[match.value] ?: match.value }
        }
      }
      result = normalizeDecades(result)
      result = normalizeOrdinals(result)
      result = normalizeMultipliers(result)
      result = normalizeRanges(result)
      result = normalizeNumbers(result)
    }

    if (hasDot || hasSymbol || hasVs) {
      result =
        normalizeAbbreviationsAndSymbols(
          text = result,
          hasDot = hasDot,
          hasVs = hasVs,
          hasSlash = hasSlash,
          hasAmpersand = hasAmpersand,
        )
    }

    return collapseWhitespace(result)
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
    if (result.contains('-')) {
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
    }

    var monthCandidates = scanMonthDateCandidates(result)
    if ((monthCandidates and MONTH_BEFORE_DIGIT) != 0) {
      var matched = false
      result =
        MonthDayYearRegex.replace(result) { match ->
          val month = MonthNames[match.groupValues[1].lowercase()] ?: return@replace match.value
          val day = match.groupValues[2].toIntOrNull() ?: return@replace match.value
          val year = match.groupValues[3].toIntOrNull() ?: return@replace match.value
          if (day in 1..31 && year in 1000..2999) {
            matched = true
            "$month ${ordinalToWords(day)}, ${yearToWords(year)}"
          } else {
            match.value
          }
        }
      if (matched) monthCandidates = scanMonthDateCandidates(result)
    }

    if ((monthCandidates and DIGIT_BEFORE_MONTH) != 0) {
      var matched = false
      result =
        DayMonthYearRegex.replace(result) { match ->
          val day = match.groupValues[1].toIntOrNull() ?: return@replace match.value
          val month = MonthNames[match.groupValues[2].lowercase()] ?: return@replace match.value
          val year = match.groupValues[3].toIntOrNull() ?: return@replace match.value
          if (day in 1..31 && year in 1000..2999) {
            matched = true
            "$month ${ordinalToWords(day)}, ${yearToWords(year)}"
          } else {
            match.value
          }
        }
      if (matched) monthCandidates = scanMonthDateCandidates(result)
    }

    if ((monthCandidates and MONTH_BEFORE_DIGIT) != 0) {
      var matched = false
      result =
        MonthDayRegex.replace(result) { match ->
          val rawMonth = match.groupValues[1].ifEmpty { match.groupValues[3] }
          val rawDay = match.groupValues[2].ifEmpty { match.groupValues[4] }
          val month = MonthNames[rawMonth.lowercase()] ?: return@replace match.value
          val day = rawDay.toIntOrNull() ?: return@replace match.value
          if (day in 1..31) {
            matched = true
            "$month ${ordinalToWords(day)}"
          } else {
            match.value
          }
        }
      if (matched) monthCandidates = scanMonthDateCandidates(result)
    }

    if ((monthCandidates and MONTH_BEFORE_DIGIT) != 0) {
      result =
        MonthYearRegex.replace(result) { match ->
          val month = MonthNames[match.groupValues[1].lowercase()] ?: return@replace match.value
          val year = match.groupValues[2].toIntOrNull() ?: return@replace match.value
          "$month ${yearToWords(year)}"
        }
    }

    if (result.contains('/')) {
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

    if (!result.contains(':')) return result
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

  private fun containsCurrency(text: String): Boolean {
    for (i in text.indices) {
      when (text[i]) {
        '$',
        '€',
        '£',
        '₹',
        '¥' -> return true
      }
    }
    return false
  }

  private fun normalizeCurrencies(text: String): String {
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

    if (!containsCurrency(result)) return result

    if (result.contains('.')) {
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
      if (!containsCurrency(result)) return result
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
    return PercentRegex.replace(text) { match ->
      val raw = match.groupValues[1]
      val negative = raw.startsWith('-')
      val cleaned = raw.removePrefix("-").replace(",", "")
      val numWords = decimalOrIntToWords(cleaned) ?: return@replace match.value
      if (negative) "minus $numWords percent" else "$numWords percent"
    }
  }

  private fun normalizeVersions(text: String): String {
    if (!hasDigitDotDigit(text)) return text
    var result = text
    if (result.contains('v', ignoreCase = true)) {
      var matched = false
      result =
        PrefixedVersionRegex.replace(result) { match ->
          matched = true
          val parts =
            match.groupValues[1].split('.').joinToString(" point ") { numberToWordsOrDigits(it) }
          "version $parts"
        }
      if (matched && !hasDigitDotDigit(result)) return result
    }
    result =
      MultiDotNumberRegex.replace(result) { match ->
        match.groupValues[1].split('.').joinToString(" point ") { numberToWordsOrDigits(it) }
      }
    return result
  }

  private fun normalizeUnitsAndMagnitudes(text: String): String {
    var result = text
    if (hasDigitFollowedByUnit(result)) {
      result =
        DataAndTechUnitsRegex.replace(result) { match ->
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
    }

    if (hasDigitFollowedByMagnitudeSuffix(result)) {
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
    }

    return result
  }

  private fun normalizeDecades(text: String): String {
    if (!text.contains("0s")) return text
    var result =
      FullDecadeRegex.replace(text) { match ->
        val century = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val decade = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        val centuryWord = numberToWords(century.toLong())
        val decadeWord = if (decade == 0) "hundreds" else TensPlural[decade / 10]
        "$centuryWord $decadeWord"
      }
    if (result.contains("0s") && (result.contains('\'') || result.contains('’'))) {
      result =
        ShortDecadeRegex.replace(result) { match ->
          val decade = match.groupValues[1].toIntOrNull() ?: return@replace match.value
          TensPlural[decade / 10]
        }
    }
    return result
  }

  private fun normalizeOrdinals(text: String): String {
    if (!hasDigitFollowedByOrdinalSuffix(text)) return text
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
    if (!hasDigitFollowedByX(text)) return text
    return MultiplierRegex.replace(text) { match ->
      val raw = match.groupValues[1]
      val numWords = decimalOrIntToWords(raw) ?: return@replace match.value
      "$numWords times"
    }
  }

  private fun normalizeRanges(text: String): String {
    if (!hasDigitDashDigit(text)) return text
    var matched = false
    var result =
      YearRangeRegex.replace(text) { match ->
        val startYear = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        val endYear = match.groupValues[2].toIntOrNull() ?: return@replace match.value
        matched = true
        "${yearToWords(startYear)} to ${yearToWords(endYear)}"
      }
    if (matched && !hasDigitDashDigit(result)) return result
    result =
      NumberRangeRegex.replace(result) { match ->
        val start = match.groupValues[1]
        val end = match.groupValues[2]
        "${numberToWordsOrDigits(start)} to ${numberToWordsOrDigits(end)}"
      }
    return result
  }

  private fun normalizeNumbers(text: String): String {
    if (!containsDigit(text)) return text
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

  private fun normalizeAbbreviationsAndSymbols(
    text: String,
    hasDot: Boolean,
    hasVs: Boolean,
    hasSlash: Boolean,
    hasAmpersand: Boolean,
  ): String {
    var result = text
    if (hasDot) {
      result = replaceDotAbbreviations(result)
    }
    if (hasVs && result.contains("vs", ignoreCase = true)) {
      result = AbbrVsRegex.replace(result, "versus")
    }
    if (hasSlash && result.contains('/')) {
      result = AndOrRegex.replace(result, "and or")
      result = WithoutRegex.replace(result, "without")
      result = WithSlashRegex.replace(result, "with ")
    }
    if (hasAmpersand) {
      result = result.replace("&", " and ")
    }
    return result
  }

  private fun replaceDotAbbreviations(text: String): String {
    var sb: StringBuilder? = null
    var lastCopied = 0
    var searchFrom = 1
    val len = text.length

    while (searchFrom < len) {
      val dotIdx = text.indexOf('.', searchFrom)
      if (dotIdx < 0) break

      var matchedPatternLen = 0
      var replacement: String? = null
      val prev = text[dotIdx - 1]
      when (prev) {
        'g',
        'G' ->
          if (matchesAbbreviation(text, dotIdx, "e.g.", ignoreCase = true)) {
            matchedPatternLen = 4
            replacement = "for example"
          }
        'e',
        'E' ->
          if (matchesAbbreviation(text, dotIdx, "i.e.", ignoreCase = true)) {
            matchedPatternLen = 4
            replacement = "that is"
          }
        'c',
        'C' ->
          if (matchesAbbreviation(text, dotIdx, "etc.", ignoreCase = true)) {
            matchedPatternLen = 4
            replacement = "et cetera"
          }
        'x',
        'X' ->
          if (matchesAbbreviation(text, dotIdx, "approx.", ignoreCase = true)) {
            matchedPatternLen = 7
            replacement = "approximately"
          }
        'f' ->
          if (matchesAbbreviation(text, dotIdx, "Prof.", ignoreCase = false)) {
            matchedPatternLen = 5
            replacement = "Professor"
          }
        's' ->
          when {
            matchesAbbreviation(text, dotIdx, "Mrs.", ignoreCase = false) -> {
              matchedPatternLen = 4
              replacement = "Missus"
            }
            matchesAbbreviation(text, dotIdx, "Ms.", ignoreCase = false) -> {
              matchedPatternLen = 3
              replacement = "Miss"
            }
            matchesAbbreviation(text, dotIdx, "vs.", ignoreCase = true) -> {
              matchedPatternLen = 3
              replacement = "versus"
            }
          }
        'S' ->
          if (matchesAbbreviation(text, dotIdx, "vs.", ignoreCase = true)) {
            matchedPatternLen = 3
            replacement = "versus"
          }
        'r' ->
          when {
            matchesAbbreviation(text, dotIdx, "Mr.", ignoreCase = false) -> {
              matchedPatternLen = 3
              replacement = "Mister"
            }
            matchesAbbreviation(text, dotIdx, "Dr.", ignoreCase = false) -> {
              matchedPatternLen = 3
              replacement = "Doctor"
            }
            matchesAbbreviation(text, dotIdx, "Sr.", ignoreCase = false) -> {
              matchedPatternLen = 3
              replacement = "Senior"
            }
            matchesAbbreviation(text, dotIdx, "Jr.", ignoreCase = false) -> {
              matchedPatternLen = 3
              replacement = "Junior"
            }
          }
      }

      if (replacement != null) {
        val start = dotIdx + 1 - matchedPatternLen
        if (start >= lastCopied) {
          val out = sb ?: StringBuilder(len + 16).also { sb = it }
          out.appendRange(text, lastCopied, start)
          out.append(replacement)
          lastCopied = dotIdx + 1
        }
      }

      searchFrom = dotIdx + 1
    }

    val out = sb ?: return text
    out.appendRange(text, lastCopied, len)
    return out.toString()
  }

  private fun matchesAbbreviation(
    text: String,
    dotIdx: Int,
    pattern: String,
    ignoreCase: Boolean,
  ): Boolean {
    val start = dotIdx + 1 - pattern.length
    if (start < 0) return false
    if (start > 0 && isWordChar(text[start - 1])) return false
    return text.regionMatches(start, pattern, 0, pattern.length, ignoreCase = ignoreCase)
  }

  private fun collapseWhitespace(text: String): String {
    val len = text.length
    if (len == 0) return text
    var needsChange = text[0].isWhitespace() || text[len - 1].isWhitespace()
    if (!needsChange) {
      var prevSpace = false
      for (i in 0 until len) {
        val ch = text[i]
        if (ch == ' ') {
          if (prevSpace) {
            needsChange = true
            break
          }
          prevSpace = true
        } else if (ch.isWhitespace()) {
          needsChange = true
          break
        } else {
          prevSpace = false
        }
      }
    }
    if (!needsChange) return text

    val sb = StringBuilder(len)
    var pendingSpace = false
    for (i in 0 until len) {
      val ch = text[i]
      if (ch.isWhitespace()) {
        if (sb.isNotEmpty()) pendingSpace = true
      } else {
        if (pendingSpace) {
          sb.append(' ')
          pendingSpace = false
        }
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  private fun isWordChar(ch: Char): Boolean =
    ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_'

  private fun isAsciiLetter(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z'

  private fun containsDigit(text: String): Boolean {
    for (i in text.indices) {
      if (text[i] in '0'..'9') return true
    }
    return false
  }

  private fun hasDigitDotDigit(text: String): Boolean {
    val len = text.length
    for (i in 1 until len - 1) {
      if (text[i] == '.' && text[i - 1] in '0'..'9' && text[i + 1] in '0'..'9') {
        return true
      }
    }
    return false
  }

  private fun hasDigitDashDigit(text: String): Boolean {
    val len = text.length
    for (i in 1 until len - 1) {
      val ch = text[i]
      if (ch == '-' || ch == '–' || ch == '—') {
        var left = i - 1
        while (left >= 0 && text[left].isWhitespace()) left--
        if (left < 0 || text[left] !in '0'..'9') continue
        var right = i + 1
        while (right < len && text[right].isWhitespace()) right++
        if (right < len && text[right] in '0'..'9') return true
      }
    }
    return false
  }

  private fun hasDigitFollowedByUnit(text: String): Boolean {
    val len = text.length
    for (i in 0 until len - 2) {
      if (text[i] !in '0'..'9') continue
      var j = i + 1
      while (j < len && text[j].isWhitespace()) j++
      if (j + 1 >= len) continue
      val unitStart = text[j]
      val isUnitStart =
        when (unitStart) {
          'G',
          'M',
          'K',
          'T',
          'P',
          'm',
          'f',
          'k',
          'H',
          'c',
          'p',
          'd' -> true
          else -> false
        }
      if (isUnitStart && isAsciiLetter(text[j + 1])) return true
    }
    return false
  }

  private fun hasDigitFollowedByMagnitudeSuffix(text: String): Boolean {
    val len = text.length
    for (i in 0 until len - 1) {
      if (text[i] !in '0'..'9') continue
      val next = text[i + 1]
      val isSuffix = next == 'k' || next == 'K' || next == 'M' || next == 'B' || next == 'T'
      if (isSuffix && (i + 2 == len || !isWordChar(text[i + 2]))) {
        return true
      }
    }
    return false
  }

  private fun hasDigitFollowedByOrdinalSuffix(text: String): Boolean {
    val len = text.length
    for (i in 0 until len - 2) {
      if (text[i] !in '0'..'9') continue
      val c1 = text[i + 1].lowercaseChar()
      val c2 = text[i + 2].lowercaseChar()
      val isOrdinal =
        (c1 == 's' && c2 == 't') ||
          (c1 == 'n' && c2 == 'd') ||
          (c1 == 'r' && c2 == 'd') ||
          (c1 == 't' && c2 == 'h')
      if (isOrdinal && (i + 3 == len || !isWordChar(text[i + 3]))) {
        return true
      }
    }
    return false
  }

  private fun hasDigitFollowedByX(text: String): Boolean {
    val len = text.length
    for (i in 0 until len - 1) {
      if (text[i] !in '0'..'9') continue
      val next = text[i + 1]
      if ((next == 'x' || next == 'X') && (i + 2 == len || !isWordChar(text[i + 2]))) {
        return true
      }
    }
    return false
  }

  private fun scanMonthDateCandidates(text: String): Int {
    var mask = 0
    val len = text.length
    var i = 0
    while (i < len - 2) {
      val ch = text[i]
      val isMonthStart =
        when (ch) {
          'j',
          'J',
          'f',
          'F',
          'm',
          'M',
          'a',
          'A',
          's',
          'S',
          'o',
          'O',
          'n',
          'N',
          'd',
          'D' -> true
          else -> false
        }
      if (isMonthStart && (i == 0 || !isWordChar(text[i - 1]))) {
        val monthLen = matchMonthTokenLength(text, i)
        if (monthLen > 0) {
          val end = i + monthLen
          if ((mask and MONTH_BEFORE_DIGIT) == 0 && isFollowedByOptionalDotSpaceDigit(text, end)) {
            mask = mask or MONTH_BEFORE_DIGIT
          }
          if ((mask and DIGIT_BEFORE_MONTH) == 0 && isPrecededByDayAndSpace(text, i)) {
            mask = mask or DIGIT_BEFORE_MONTH
          }
          if (mask == (MONTH_BEFORE_DIGIT or DIGIT_BEFORE_MONTH)) return mask
          i = end
          continue
        }
      }
      i++
    }
    return mask
  }

  private fun matchMonthTokenLength(text: String, start: Int): Int {
    val len =
      when (text[start].lowercaseChar()) {
        'j' ->
          when {
            text.regionMatches(start, "january", 0, 7, ignoreCase = true) -> 7
            text.regionMatches(start, "jan", 0, 3, ignoreCase = true) -> 3
            text.regionMatches(start, "june", 0, 4, ignoreCase = true) -> 4
            text.regionMatches(start, "jun", 0, 3, ignoreCase = true) -> 3
            text.regionMatches(start, "july", 0, 4, ignoreCase = true) -> 4
            text.regionMatches(start, "jul", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        'f' ->
          when {
            text.regionMatches(start, "february", 0, 8, ignoreCase = true) -> 8
            text.regionMatches(start, "feb", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        'm' ->
          when {
            text.regionMatches(start, "march", 0, 5, ignoreCase = true) -> 5
            text.regionMatches(start, "mar", 0, 3, ignoreCase = true) -> 3
            text.regionMatches(start, "may", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        'a' ->
          when {
            text.regionMatches(start, "april", 0, 5, ignoreCase = true) -> 5
            text.regionMatches(start, "apr", 0, 3, ignoreCase = true) -> 3
            text.regionMatches(start, "august", 0, 6, ignoreCase = true) -> 6
            text.regionMatches(start, "aug", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        's' ->
          when {
            text.regionMatches(start, "september", 0, 9, ignoreCase = true) -> 9
            text.regionMatches(start, "sept", 0, 4, ignoreCase = true) -> 4
            text.regionMatches(start, "sep", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        'o' ->
          when {
            text.regionMatches(start, "october", 0, 7, ignoreCase = true) -> 7
            text.regionMatches(start, "oct", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        'n' ->
          when {
            text.regionMatches(start, "november", 0, 8, ignoreCase = true) -> 8
            text.regionMatches(start, "nov", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        'd' ->
          when {
            text.regionMatches(start, "december", 0, 8, ignoreCase = true) -> 8
            text.regionMatches(start, "dec", 0, 3, ignoreCase = true) -> 3
            else -> 0
          }
        else -> 0
      }
    if (len == 0) return 0
    val end = start + len
    return if (end == text.length || !isWordChar(text[end])) len else 0
  }

  private fun isFollowedByOptionalDotSpaceDigit(text: String, endIndex: Int): Boolean {
    var pos = endIndex
    val len = text.length
    if (pos < len && text[pos] == '.') pos++
    if (pos >= len || !text[pos].isWhitespace()) return false
    while (pos < len && text[pos].isWhitespace()) pos++
    return pos < len && text[pos] in '0'..'9'
  }

  private fun isPrecededByDayAndSpace(text: String, startIndex: Int): Boolean {
    var pos = startIndex - 1
    if (pos < 0 || !text[pos].isWhitespace()) return false
    while (pos >= 0 && text[pos].isWhitespace()) pos--
    if (pos < 0) return false
    if (pos >= 2) {
      val c1 = text[pos - 1].lowercaseChar()
      val c2 = text[pos].lowercaseChar()
      val isOrdinal =
        (c1 == 's' && c2 == 't') ||
          (c1 == 'n' && c2 == 'd') ||
          (c1 == 'r' && c2 == 'd') ||
          (c1 == 't' && c2 == 'h')
      if (isOrdinal && text[pos - 2] in '0'..'9') {
        pos -= 2
      }
    }
    return text[pos] in '0'..'9'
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
    if (value < 1_000L) return underThousandToWords(value.toInt())

    val parts = mutableListOf<String>()
    var remaining = value

    for ((divisor, label) in NumberScales) {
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
