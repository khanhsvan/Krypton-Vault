package com.example.crypto

import com.example.model.AccountEntry
import com.example.model.DeviceBindingType
import com.example.model.EncryptedVaultEnvelope
import com.example.model.VaultPayload
import com.example.model.WrappedKeySlot
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class VaultAuthenticationException(message: String, cause: Throwable? = null) :
  Exception(message, cause)

sealed class DeviceBindingCredential {
  data class Imei(val imei: String) : DeviceBindingCredential()
  data class HardwareKey(val deviceSecretHex: String) : DeviceBindingCredential()
}

data class VaultCredentials(
  val binding: DeviceBindingCredential,
  val secondaryPin: String,
  val recoveryPin: String,
) {
  constructor(
    imei: String,
    secondaryPin: String? = null,
    recoveryPin: String,
  ) : this(
    binding = DeviceBindingCredential.Imei(imei),
    secondaryPin = secondaryPin.orEmpty(),
    recoveryPin = recoveryPin,
  )
}

class DecryptedVaultSession(
  val accounts: List<AccountEntry>,
  val dekBytes: ByteArray,
)

class AesVaultCryptoEngine(
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) {
  private val payloadAdapter = moshi.adapter(VaultPayload::class.java)
  private val envelopeAdapter = moshi.adapter(EncryptedVaultEnvelope::class.java)
  private val secureRandom = SecureRandom()

  companion object {
    const val AES_KEY_SIZE_BYTES = 32 // 256-bit AES
    const val SALT_SIZE_BYTES = 16
    const val GCM_IV_SIZE_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val DEFAULT_PBKDF2_ITERATIONS = 310_000
    const val MIN_PBKDF2_ITERATIONS = 1_000
    const val MAX_PBKDF2_ITERATIONS = 1_000_000
    const val MAX_ENVELOPE_BYTES = 10 * 1024 * 1024
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val HMAC_SHA256 = "HmacSHA256"
    private val PAYLOAD_AAD = "KRYPTON_VAULT_V2_PAYLOAD".toByteArray(StandardCharsets.UTF_8)
    private val IMEI_SLOT_AAD = "KRYPTON_VAULT_V2_IMEI_SLOT".toByteArray(StandardCharsets.UTF_8)
    private val RECOVERY_SLOT_AAD = "KRYPTON_VAULT_V2_RECOVERY_SLOT".toByteArray(StandardCharsets.UTF_8)
  }

  /**
   * Generates a fresh 256-bit DEK, encrypts [accounts] with AES-256-GCM, and wraps the DEK
   * independently into both Slot 1 (Device IMEI or Android Keystore secret + Owner Master PIN)
   * and Slot 2 (Recovery PIN).
   */
  fun createEncryptedVault(
    accounts: List<AccountEntry>,
    credentials: VaultCredentials,
    iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
  ): Pair<EncryptedVaultEnvelope, ByteArray> {
    val cleanRecoveryPin = credentials.recoveryPin.trim()
    require(cleanRecoveryPin.length >= 6) {
      "Recovery PIN must be at least 6 characters to protect new-device recovery."
    }
    val cleanSecondaryPin = credentials.secondaryPin.trim()
    require(cleanSecondaryPin.length >= 4) {
      "Owner Master PIN (at least 4 characters) is required."
    }

    val (bindingType, slotSecret) =
      when (val binding = credentials.binding) {
        is DeviceBindingCredential.Imei -> {
          val normalizedImei = ImeiValidator.normalize(binding.imei)
          require(ImeiValidator.isValidImei(normalizedImei)) {
            "A valid 15-digit IMEI is required for AES-256 encryption."
          }
          DeviceBindingType.IMEI to buildImeiSecret(normalizedImei, cleanSecondaryPin)
        }
        is DeviceBindingCredential.HardwareKey -> {
          val cleanHex = binding.deviceSecretHex.trim()
          require(cleanHex.length >= 32) {
            "Hardware Keystore device secret is invalid or missing."
          }
          DeviceBindingType.ANDROID_KEYSTORE to buildHardwareKeySecret(cleanHex, cleanSecondaryPin)
        }
      }

    val dek = ByteArray(AES_KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val dataIv = ByteArray(GCM_IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }

    val now = System.currentTimeMillis()
    val ciphertext = encryptPayloadBytes(accounts, dek, dataIv, now)

    val primarySlot = wrapDek(dek, slotSecret, IMEI_SLOT_AAD, iterations)
    val recoverySecret = buildRecoverySecret(cleanRecoveryPin)
    val recoverySlot = wrapDek(dek, recoverySecret, RECOVERY_SLOT_AAD, iterations)

    val envelope =
      EncryptedVaultEnvelope(
        deviceBindingType = bindingType,
        dataIvBase64 = Base64Codec.encode(dataIv),
        imeiSlot = primarySlot,
        recoverySlot = recoverySlot,
        hasSecondaryPin = true,
        accountCountHint = accounts.size,
        updatedAt = now,
        ciphertextBase64 = Base64Codec.encode(ciphertext),
      )
    return envelope to dek
  }

  /**
   * Re-encrypts [accounts] with a fresh random 12-byte GCM IV using the active session DEK,
   * preserving existing wrapped key slots on the SD card.
   */
  fun reEncryptPayloadWithDek(
    accounts: List<AccountEntry>,
    dek: ByteArray,
    templateEnvelope: EncryptedVaultEnvelope,
  ): EncryptedVaultEnvelope {
    require(dek.size == AES_KEY_SIZE_BYTES) { "Invalid 256-bit DEK length." }
    val freshIv = ByteArray(GCM_IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val now = System.currentTimeMillis()
    val ciphertext = encryptPayloadBytes(accounts, dek, freshIv, now)
    return templateEnvelope.copy(
      dataIvBase64 = Base64Codec.encode(freshIv),
      accountCountHint = accounts.size,
      updatedAt = now,
      ciphertextBase64 = Base64Codec.encode(ciphertext),
    )
  }

  fun decryptWithImei(
    envelope: EncryptedVaultEnvelope,
    imei: String,
    secondaryPin: String? = null,
  ): DecryptedVaultSession {
    if (envelope.deviceBindingType != DeviceBindingType.IMEI) {
      throw VaultAuthenticationException(
        "This vault uses an Android Keystore hardware key. Use Owner PIN or Recovery PIN."
      )
    }
    val normalizedImei = ImeiValidator.normalize(imei)
    if (!ImeiValidator.isValidImei(normalizedImei)) {
      throw VaultAuthenticationException("Enter a valid 15-digit IMEI matching this device.")
    }

    val cleanSecondaryPin = secondaryPin?.trim()?.takeIf { it.isNotEmpty() }
    if (envelope.hasSecondaryPin && cleanSecondaryPin == null) {
      throw VaultAuthenticationException("Owner Master PIN is required alongside your device IMEI.")
    }

    val imeiSecret = buildImeiSecret(normalizedImei, cleanSecondaryPin)
    val dek =
      unwrapDek(
        slot = envelope.imeiSlot,
        secret = imeiSecret,
        aad = IMEI_SLOT_AAD,
        failureMessage = "Device IMEI or Owner PIN authentication failed.",
      )
    return decryptSessionWithDek(envelope, dek)
  }

  fun decryptWithHardwareKey(
    envelope: EncryptedVaultEnvelope,
    deviceSecretHex: String,
    ownerPin: String,
  ): DecryptedVaultSession {
    if (envelope.deviceBindingType != DeviceBindingType.ANDROID_KEYSTORE) {
      throw VaultAuthenticationException(
        "This vault is bound to a device IMEI. Enter the original IMEI or use Recovery PIN."
      )
    }
    val cleanHex = deviceSecretHex.trim()
    if (cleanHex.length < 32) {
      throw VaultAuthenticationException(
        "Hardware security key unavailable. Use Recovery PIN to restore on this device."
      )
    }
    val cleanPin = ownerPin.trim()
    if (cleanPin.isEmpty()) {
      throw VaultAuthenticationException("Owner Master PIN is required.")
    }

    val secret = buildHardwareKeySecret(cleanHex, cleanPin)
    val dek =
      unwrapDek(
        slot = envelope.imeiSlot,
        secret = secret,
        aad = IMEI_SLOT_AAD,
        failureMessage = "Incorrect Owner PIN or device hardware key mismatch.",
      )
    return decryptSessionWithDek(envelope, dek)
  }

  fun decryptWithRecoveryPin(
    envelope: EncryptedVaultEnvelope,
    recoveryPin: String,
  ): List<AccountEntry> {
    val recoverySlot =
      envelope.recoverySlot
        ?: throw VaultAuthenticationException(
          "This vault does not have a Recovery PIN slot configured."
        )
    val cleanPin = recoveryPin.trim()
    if (cleanPin.length < 6) {
      throw VaultAuthenticationException("Enter your Recovery PIN (at least 6 characters).")
    }

    val recoverySecret = buildRecoverySecret(cleanPin)
    val dek =
      unwrapDek(
        slot = recoverySlot,
        secret = recoverySecret,
        aad = RECOVERY_SLOT_AAD,
        failureMessage = "Incorrect Recovery PIN. AES-256-GCM verification rejected.",
      )
    return try {
      decryptPayloadWithDek(envelope, dek)
    } finally {
      dek.fill(0)
    }
  }

  private fun decryptSessionWithDek(
    envelope: EncryptedVaultEnvelope,
    dek: ByteArray,
  ): DecryptedVaultSession {
    return try {
      val accounts = decryptPayloadWithDek(envelope, dek)
      DecryptedVaultSession(accounts = accounts, dekBytes = dek)
    } catch (e: Exception) {
      dek.fill(0)
      throw e
    }
  }

  private fun encryptPayloadBytes(
    accounts: List<AccountEntry>,
    dek: ByteArray,
    iv: ByteArray,
    timestamp: Long,
  ): ByteArray {
    require(iv.size == GCM_IV_SIZE_BYTES) { "Invalid GCM IV length." }
    val payloadJson = payloadAdapter.toJson(VaultPayload(accounts = accounts, updatedAt = timestamp))
    val plaintext = payloadJson.toByteArray(StandardCharsets.UTF_8)
    return try {
      val dataCipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      dataCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      dataCipher.updateAAD(PAYLOAD_AAD)
      dataCipher.doFinal(plaintext)
    } finally {
      plaintext.fill(0)
    }
  }

  private fun wrapDek(
    dek: ByteArray,
    secret: String,
    aad: ByteArray,
    iterations: Int,
  ): WrappedKeySlot {
    require(iterations in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
      "PBKDF2 iteration count out of safe bounds."
    }
    val salt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val iv = ByteArray(GCM_IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val secretBytes = secret.toByteArray(StandardCharsets.UTF_8)
    val kek =
      try {
        pbkdf2HmacSha256(secretBytes, salt, iterations, AES_KEY_SIZE_BYTES)
      } finally {
        secretBytes.fill(0)
      }
    return try {
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(aad)
      val wrapped = cipher.doFinal(dek)
      WrappedKeySlot(
        saltBase64 = Base64Codec.encode(salt),
        ivBase64 = Base64Codec.encode(iv),
        wrappedKeyBase64 = Base64Codec.encode(wrapped),
        kdfIterations = iterations,
      )
    } finally {
      kek.fill(0)
    }
  }

  private fun unwrapDek(
    slot: WrappedKeySlot,
    secret: String,
    aad: ByteArray,
    failureMessage: String,
  ): ByteArray {
    validateKeySlot(slot)
    val salt = Base64Codec.decode(slot.saltBase64)
    val iv = Base64Codec.decode(slot.ivBase64)
    val wrapped = Base64Codec.decode(slot.wrappedKeyBase64)
    val secretBytes = secret.toByteArray(StandardCharsets.UTF_8)
    val kek =
      try {
        pbkdf2HmacSha256(secretBytes, salt, slot.kdfIterations, AES_KEY_SIZE_BYTES)
      } finally {
        secretBytes.fill(0)
      }
    return try {
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(aad)
      cipher.doFinal(wrapped)
    } catch (e: AEADBadTagException) {
      throw VaultAuthenticationException(failureMessage, e)
    } catch (e: Exception) {
      throw VaultAuthenticationException("Unable to unwrap vault key: ${e.message}", e)
    } finally {
      kek.fill(0)
    }
  }

  private fun decryptPayloadWithDek(
    envelope: EncryptedVaultEnvelope,
    dek: ByteArray,
  ): List<AccountEntry> {
    val dataIv = Base64Codec.decode(envelope.dataIvBase64)
    if (dataIv.size != GCM_IV_SIZE_BYTES) {
      throw VaultAuthenticationException("Invalid payload GCM nonce length.")
    }
    val ciphertext = Base64Codec.decode(envelope.ciphertextBase64)
    if (ciphertext.size < GCM_TAG_BITS / 8) {
      throw VaultAuthenticationException("Truncated vault ciphertext.")
    }
    var plaintext: ByteArray? = null
    return try {
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, dataIv))
      cipher.updateAAD(PAYLOAD_AAD)
      plaintext = cipher.doFinal(ciphertext)
      val json = String(plaintext, StandardCharsets.UTF_8)
      val payload =
        payloadAdapter.fromJson(json)
          ?: throw VaultAuthenticationException("Corrupted vault payload.")
      payload.accounts
    } catch (e: AEADBadTagException) {
      throw VaultAuthenticationException("Vault ciphertext integrity check failed.", e)
    } finally {
      plaintext?.fill(0)
    }
  }

  fun serializeEnvelope(envelope: EncryptedVaultEnvelope): ByteArray =
    envelopeAdapter.toJson(envelope).toByteArray(StandardCharsets.UTF_8)

  fun parseEnvelope(bytes: ByteArray): EncryptedVaultEnvelope {
    require(bytes.isNotEmpty() && bytes.size <= MAX_ENVELOPE_BYTES) {
      "Vault file size is invalid or exceeds safety limit."
    }
    val json = String(bytes, StandardCharsets.UTF_8)
    val parsed =
      envelopeAdapter.fromJson(json)
        ?: throw IllegalArgumentException("Unrecognized vault file format.")
    require(parsed.magic == "KRYPTON_VAULT_AES256") { "Invalid Krypton Vault signature." }
    require(parsed.version in 1..2) { "Unsupported vault envelope version." }
    require(parsed.kdfAlgorithm == "PBKDF2WithHmacSHA256") { "Unsupported KDF algorithm." }
    require(parsed.cipherAlgorithm == CIPHER_TRANSFORMATION) { "Unsupported cipher algorithm." }
    val dataIv = Base64Codec.decode(parsed.dataIvBase64)
    require(dataIv.size == GCM_IV_SIZE_BYTES) { "Invalid payload GCM IV size." }
    val ciphertext = Base64Codec.decode(parsed.ciphertextBase64)
    require(ciphertext.size >= GCM_TAG_BITS / 8) { "Invalid vault ciphertext length." }
    validateKeySlot(parsed.imeiSlot)
    parsed.recoverySlot?.let { validateKeySlot(it) }
    return parsed
  }

  private fun validateKeySlot(slot: WrappedKeySlot) {
    require(slot.kdfIterations in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
      "Invalid KDF iteration count in vault header."
    }
    val salt = Base64Codec.decode(slot.saltBase64)
    require(salt.size >= SALT_SIZE_BYTES) { "Cryptographic salt is too short." }
    val iv = Base64Codec.decode(slot.ivBase64)
    require(iv.size == GCM_IV_SIZE_BYTES) { "Invalid key slot GCM IV size." }
    val wrapped = Base64Codec.decode(slot.wrappedKeyBase64)
    require(wrapped.size >= AES_KEY_SIZE_BYTES + GCM_TAG_BITS / 8) {
      "Invalid wrapped key slot length."
    }
  }

  private fun buildImeiSecret(normalizedImei: String, secondaryPin: String?): String =
    if (secondaryPin != null) {
      "KRYPTON-IMEI:$normalizedImei|PIN:$secondaryPin"
    } else {
      "KRYPTON-IMEI:$normalizedImei"
    }

  private fun buildHardwareKeySecret(deviceSecretHex: String, ownerPin: String): String =
    "KRYPTON-HWKEY:$deviceSecretHex|PIN:$ownerPin"

  private fun buildRecoverySecret(recoveryPin: String): String =
    "KRYPTON-RECOVERY-PIN:$recoveryPin"

  internal fun pbkdf2HmacSha256(
    password: ByteArray,
    salt: ByteArray,
    iterations: Int,
    keyLengthBytes: Int,
  ): ByteArray {
    // Prefer native Conscrypt/JCE PBKDF2WithHmacSHA256 (API 26+ & JVM) for ~100x faster C execution
    val passwordChars = String(password, StandardCharsets.UTF_8).toCharArray()
    val nativeKey =
      runCatching {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passwordChars, salt, iterations, keyLengthBytes * 8)
        factory.generateSecret(spec).encoded
      }.getOrNull()
    passwordChars.fill('\u0000')
    if (nativeKey != null && nativeKey.size == keyLengthBytes) {
      return nativeKey
    }

    // Fallback RFC 2898 PBKDF2-HMAC-SHA256 for Android API 24-25
    val mac = Mac.getInstance(HMAC_SHA256)
    mac.init(SecretKeySpec(password, HMAC_SHA256))
    val hashLen = mac.macLength
    val blockCount = (keyLengthBytes + hashLen - 1) / hashLen
    val output = ByteArray(blockCount * hashLen)
    val intBuffer = ByteBuffer.allocate(4)

    for (blockIndex in 1..blockCount) {
      intBuffer.clear()
      intBuffer.putInt(blockIndex)
      mac.update(salt)
      mac.update(intBuffer.array())
      var u = mac.doFinal()
      val t = u.copyOf()
      for (iter in 2..iterations) {
        u = mac.doFinal(u)
        for (k in t.indices) {
          t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
        }
      }
      System.arraycopy(t, 0, output, (blockIndex - 1) * hashLen, hashLen)
    }
    return output.copyOf(keyLengthBytes)
  }
}

private object Base64Codec {
  private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
  private val DECODE_TABLE =
    IntArray(128) { -1 }.apply {
      for (i in ALPHABET.indices) {
        this[ALPHABET[i].code] = i
      }
    }

  fun encode(data: ByteArray): String {
    val out = StringBuilder(((data.size + 2) / 3) * 4)
    var i = 0
    while (i < data.size) {
      val b0 = data[i].toInt() and 0xFF
      val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else -1
      val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else -1

      out.append(ALPHABET[b0 shr 2])
      out.append(ALPHABET[((b0 and 0x03) shl 4) or (if (b1 >= 0) (b1 shr 4) else 0)])
      out.append(
        if (b1 >= 0) ALPHABET[((b1 and 0x0F) shl 2) or (if (b2 >= 0) (b2 shr 6) else 0)] else '='
      )
      out.append(if (b2 >= 0) ALPHABET[b2 and 0x3F] else '=')
      i += 3
    }
    return out.toString()
  }

  fun decode(input: String): ByteArray {
    val clean = input.trim().filterNot { it.isWhitespace() }
    if (clean.isEmpty()) return ByteArray(0)
    require(clean.length % 4 == 0) { "Malformed Base64 length." }
    val padding =
      when {
        clean.endsWith("==") -> 2
        clean.endsWith("=") -> 1
        else -> 0
      }
    val out = ByteArray((clean.length / 4) * 3 - padding)
    var outIdx = 0
    var i = 0
    while (i < clean.length) {
      val c0 = decodeChar(clean[i])
      val c1 = decodeChar(clean[i + 1])
      val c2 = if (clean[i + 2] == '=' && i + 4 == clean.length) 0 else decodeChar(clean[i + 2])
      val c3 = if (clean[i + 3] == '=' && i + 4 == clean.length) 0 else decodeChar(clean[i + 3])
      val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3

      out[outIdx++] = ((triple shr 16) and 0xFF).toByte()
      if (clean[i + 2] != '=' && outIdx < out.size) {
        out[outIdx++] = ((triple shr 8) and 0xFF).toByte()
      }
      if (clean[i + 3] != '=' && outIdx < out.size) {
        out[outIdx++] = (triple and 0xFF).toByte()
      }
      i += 4
    }
    return out
  }

  private fun decodeChar(ch: Char): Int {
    val code = ch.code
    require(code in 0 until DECODE_TABLE.size && DECODE_TABLE[code] >= 0) {
      "Invalid Base64 character."
    }
    return DECODE_TABLE[code]
  }
}
