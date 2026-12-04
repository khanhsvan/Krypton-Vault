package com.example.crypto

import com.example.model.AccountEntry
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

data class VaultCredentials(
  val imei: String,
  val secondaryPin: String? = null,
  val recoveryPin: String,
)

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
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val HMAC_SHA256 = "HmacSHA256"
    private val PAYLOAD_AAD = "KRYPTON_VAULT_V2_PAYLOAD".toByteArray(StandardCharsets.UTF_8)
    private val IMEI_SLOT_AAD = "KRYPTON_VAULT_V2_IMEI_SLOT".toByteArray(StandardCharsets.UTF_8)
    private val RECOVERY_SLOT_AAD = "KRYPTON_VAULT_V2_RECOVERY_SLOT".toByteArray(StandardCharsets.UTF_8)
  }

  /**
   * Generates a fresh 256-bit DEK, encrypts [accounts] with AES-256-GCM, and wraps the DEK
   * independently into both the Device IMEI slot and the Recovery PIN slot.
   */
  fun createEncryptedVault(
    accounts: List<AccountEntry>,
    credentials: VaultCredentials,
    iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
  ): Pair<EncryptedVaultEnvelope, ByteArray> {
    val normalizedImei = ImeiValidator.normalize(credentials.imei)
    require(ImeiValidator.isValidImei(normalizedImei)) {
      "A valid 15-digit IMEI is required for AES-256 encryption."
    }
    val cleanRecoveryPin = credentials.recoveryPin.trim()
    require(cleanRecoveryPin.length >= 6) {
      "Recovery PIN must be at least 6 characters to protect new-device recovery."
    }
    val cleanSecondaryPin = credentials.secondaryPin?.trim()?.takeIf { it.isNotEmpty() }

    val dek = ByteArray(AES_KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val dataIv = ByteArray(GCM_IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }

    val now = System.currentTimeMillis()
    val ciphertext = encryptPayloadBytes(accounts, dek, dataIv, now)

    val imeiSecret = buildImeiSecret(normalizedImei, cleanSecondaryPin)
    val imeiSlot = wrapDek(dek, imeiSecret, IMEI_SLOT_AAD, iterations)

    val recoverySecret = buildRecoverySecret(cleanRecoveryPin)
    val recoverySlot = wrapDek(dek, recoverySecret, RECOVERY_SLOT_AAD, iterations)

    val envelope =
      EncryptedVaultEnvelope(
        dataIvBase64 = Base64Codec.encode(dataIv),
        imeiSlot = imeiSlot,
        recoverySlot = recoverySlot,
        hasSecondaryPin = cleanSecondaryPin != null,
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
    val normalizedImei = ImeiValidator.normalize(imei)
    if (!ImeiValidator.isValidImei(normalizedImei)) {
      throw VaultAuthenticationException("Enter a valid 15-digit IMEI matching this device.")
    }

    val cleanSecondaryPin = secondaryPin?.trim()?.takeIf { it.isNotEmpty() }
    if (envelope.hasSecondaryPin && cleanSecondaryPin == null) {
      throw VaultAuthenticationException("Master PIN is required alongside your device IMEI.")
    }

    val imeiSecret = buildImeiSecret(normalizedImei, cleanSecondaryPin)
    val dek =
      unwrapDek(
        slot = envelope.imeiSlot,
        secret = imeiSecret,
        aad = IMEI_SLOT_AAD,
        failureMessage = "Device IMEI or PIN authentication failed.",
      )
    return try {
      val accounts = decryptPayloadWithDek(envelope, dek)
      DecryptedVaultSession(accounts = accounts, dekBytes = dek)
    } catch (e: Exception) {
      dek.fill(0)
      throw e
    }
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

  private fun encryptPayloadBytes(
    accounts: List<AccountEntry>,
    dek: ByteArray,
    iv: ByteArray,
    timestamp: Long,
  ): ByteArray {
    val payloadJson = payloadAdapter.toJson(VaultPayload(accounts = accounts, updatedAt = timestamp))
    val plaintext = payloadJson.toByteArray(StandardCharsets.UTF_8)
    val dataCipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
    dataCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
    dataCipher.updateAAD(PAYLOAD_AAD)
    return dataCipher.doFinal(plaintext)
  }

  private fun wrapDek(
    dek: ByteArray,
    secret: String,
    aad: ByteArray,
    iterations: Int,
  ): WrappedKeySlot {
    val salt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val iv = ByteArray(GCM_IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val kek =
      pbkdf2HmacSha256(
        secret.toByteArray(StandardCharsets.UTF_8),
        salt,
        iterations,
        AES_KEY_SIZE_BYTES,
      )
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
    val salt = Base64Codec.decode(slot.saltBase64)
    val iv = Base64Codec.decode(slot.ivBase64)
    val wrapped = Base64Codec.decode(slot.wrappedKeyBase64)
    val kek =
      pbkdf2HmacSha256(
        secret.toByteArray(StandardCharsets.UTF_8),
        salt,
        slot.kdfIterations,
        AES_KEY_SIZE_BYTES,
      )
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
    val ciphertext = Base64Codec.decode(envelope.ciphertextBase64)
    return try {
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, dataIv))
      cipher.updateAAD(PAYLOAD_AAD)
      val plaintext = cipher.doFinal(ciphertext)
      val json = String(plaintext, StandardCharsets.UTF_8)
      val payload =
        payloadAdapter.fromJson(json)
          ?: throw VaultAuthenticationException("Corrupted vault payload.")
      payload.accounts
    } catch (e: AEADBadTagException) {
      throw VaultAuthenticationException("Vault ciphertext integrity check failed.", e)
    }
  }

  fun serializeEnvelope(envelope: EncryptedVaultEnvelope): ByteArray =
    envelopeAdapter.toJson(envelope).toByteArray(StandardCharsets.UTF_8)

  fun parseEnvelope(bytes: ByteArray): EncryptedVaultEnvelope {
    val json = String(bytes, StandardCharsets.UTF_8)
    val parsed =
      envelopeAdapter.fromJson(json)
        ?: throw IllegalArgumentException("Unrecognized vault file format.")
    require(parsed.magic == "KRYPTON_VAULT_AES256") { "Invalid Krypton Vault signature." }
    return parsed
  }

  private fun buildImeiSecret(normalizedImei: String, secondaryPin: String?): String =
    if (secondaryPin != null) {
      "KRYPTON-IMEI:$normalizedImei|PIN:$secondaryPin"
    } else {
      "KRYPTON-IMEI:$normalizedImei"
    }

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
      val c0 = DECODE_TABLE[clean[i].code]
      val c1 = DECODE_TABLE[clean[i + 1].code]
      val c2 = if (clean[i + 2] == '=') 0 else DECODE_TABLE[clean[i + 2].code]
      val c3 = if (clean[i + 3] == '=') 0 else DECODE_TABLE[clean[i + 3].code]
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
}
