package com.example.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SealedHardwareToken(
  val ivBase64: String,
  val ciphertextBase64: String,
)

/**
 * Manages a non-exportable AES-256-GCM key inside the hardware-backed Android Keystore
 * (used on Android 10+ where IMEI access is restricted) to seal a 256-bit random device secret.
 */
class HardwareDeviceKeyManager {
  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "krypton_hw_device_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val DEVICE_SECRET_BYTES = 32
  }

  private val secureRandom = SecureRandom()

  fun shouldUseKeystoreByDefault(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

  fun hasHardwareKeystoreAlias(): Boolean {
    return runCatching {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      ks.containsAlias(KEY_ALIAS)
    }.getOrDefault(false)
  }

  fun createAndSealNewDeviceSecret(): Pair<String, SealedHardwareToken> {
    val secretKey = getOrCreateKeystoreSecretKey()
    val rawSecret = ByteArray(DEVICE_SECRET_BYTES).also { secureRandom.nextBytes(it) }
    val secretHex = rawSecret.joinToString("") { "%02x".format(it) }
    rawSecret.fill(0)

    val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, secretKey)
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(secretHex.toByteArray(Charsets.UTF_8))

    val token =
      SealedHardwareToken(
        ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
        ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
      )
    return secretHex to token
  }

  fun unsealDeviceSecret(token: SealedHardwareToken?): String? {
    if (token == null) return null
    return runCatching {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      val secretKey = ks.getKey(KEY_ALIAS, null) as? SecretKey ?: return null
      val iv = Base64.decode(token.ivBase64, Base64.DEFAULT)
      val ciphertext = Base64.decode(token.ciphertextBase64, Base64.DEFAULT)
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      val plain = cipher.doFinal(ciphertext)
      val decoded = String(plain, Charsets.UTF_8)
      plain.fill(0)
      decoded.takeIf { it.length >= 32 }
    }.getOrNull()
  }

  private fun getOrCreateKeystoreSecretKey(): SecretKey {
    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val builder =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)

    keyGenerator.init(builder.build())
    return keyGenerator.generateKey()
  }
}
