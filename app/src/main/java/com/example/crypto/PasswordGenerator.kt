package com.example.crypto

import java.security.SecureRandom
import kotlin.math.log2

data class PasswordOptions(
  val length: Int = 20,
  val includeUppercase: Boolean = true,
  val includeLowercase: Boolean = true,
  val includeDigits: Boolean = true,
  val includeSymbols: Boolean = true,
  val excludeAmbiguous: Boolean = false,
)

enum class PasswordStrength(val label: String, val fraction: Float) {
  WEAK("Weak", 0.25f),
  FAIR("Moderate", 0.50f),
  STRONG("Strong", 0.78f),
  FORTRESS("Cryptographic", 1.0f),
}

object PasswordGenerator {
  private val secureRandom = SecureRandom()

  private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
  private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
  private const val DIGITS = "0123456789"
  private const val SYMBOLS = "!@#\$%^&*()-_=+[]{};:,.<>?/"
  private const val AMBIGUOUS = "0O1lI|"

  fun generate(options: PasswordOptions): String {
    val safeLength = options.length.coerceIn(8, 64)
    val pools = buildPools(options)
    if (pools.isEmpty()) {
      return generate(options.copy(includeLowercase = true))
    }

    val combined = pools.joinToString("")
    val chars = CharArray(safeLength)

    // Guarantee at least one character from each enabled character pool
    val requiredCount = minOf(pools.size, safeLength)
    for (i in 0 until requiredCount) {
      val pool = pools[i]
      chars[i] = pool[secureRandom.nextInt(pool.length)]
    }
    for (i in requiredCount until safeLength) {
      chars[i] = combined[secureRandom.nextInt(combined.length)]
    }

    // Fisher-Yates shuffle with SecureRandom
    for (i in chars.lastIndex downTo 1) {
      val j = secureRandom.nextInt(i + 1)
      val tmp = chars[i]
      chars[i] = chars[j]
      chars[j] = tmp
    }
    return String(chars)
  }

  fun estimateEntropyBits(password: String): Double {
    if (password.isEmpty()) return 0.0
    var poolSize = 0
    if (password.any { it in 'a'..'z' }) poolSize += 26
    if (password.any { it in 'A'..'Z' }) poolSize += 26
    if (password.any { it in '0'..'9' }) poolSize += 10
    if (password.any { !it.isLetterOrDigit() }) poolSize += 28
    if (poolSize == 0) poolSize = 26
    return password.length * log2(poolSize.toDouble())
  }

  fun evaluateStrength(password: String): PasswordStrength {
    val bits = estimateEntropyBits(password)
    return when {
      bits < 45.0 -> PasswordStrength.WEAK
      bits < 65.0 -> PasswordStrength.FAIR
      bits < 95.0 -> PasswordStrength.STRONG
      else -> PasswordStrength.FORTRESS
    }
  }

  private fun buildPools(options: PasswordOptions): List<String> {
    val rawPools = buildList {
      if (options.includeUppercase) add(UPPER)
      if (options.includeLowercase) add(LOWER)
      if (options.includeDigits) add(DIGITS)
      if (options.includeSymbols) add(SYMBOLS)
    }
    return if (!options.excludeAmbiguous) {
      rawPools
    } else {
      rawPools.map { pool -> pool.filterNot { it in AMBIGUOUS } }.filter { it.isNotEmpty() }
    }
  }
}
