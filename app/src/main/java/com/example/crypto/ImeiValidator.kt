package com.example.crypto

object ImeiValidator {
  const val IMEI_LENGTH = 15

  fun normalize(input: String): String = input.filter { it.isDigit() }.take(IMEI_LENGTH)

  /**
   * Validates a 15-digit IMEI using the standard GSM Luhn (Mod-10) check digit algorithm.
   */
  fun isValidImei(rawInput: String): Boolean {
    val digits = rawInput.filter { it.isDigit() }
    if (digits.length != IMEI_LENGTH) return false
    var sum = 0
    for (i in 0 until IMEI_LENGTH) {
      val digit = digits[i] - '0'
      val value =
        if (i % 2 == 1) {
          val doubled = digit * 2
          if (doubled > 9) doubled - 9 else doubled
        } else {
          digit
        }
      sum += value
    }
    return sum % 10 == 0
  }

  /**
   * Computes the 15th Luhn check digit for a 14-digit TAC+SNR prefix.
   */
  fun computeCheckDigit(fourteenDigits: String): Char {
    require(fourteenDigits.length == 14 && fourteenDigits.all { it.isDigit() })
    var sum = 0
    for (i in 0 until 14) {
      val digit = fourteenDigits[i] - '0'
      val value =
        if (i % 2 == 1) {
          val doubled = digit * 2
          if (doubled > 9) doubled - 9 else doubled
        } else {
          digit
        }
      sum += value
    }
    val check = (10 - (sum % 10)) % 10
    return ('0'.code + check).toChar()
  }

  fun maskForDisplay(rawImei: String): String {
    val digits = normalize(rawImei)
    if (digits.length < 8) return "•••••••••••••••"
    return "${digits.take(4)} •••••• ${digits.takeLast(4)}"
  }
}
