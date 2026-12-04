package com.example

import com.example.crypto.AesVaultCryptoEngine
import com.example.crypto.DeviceBindingCredential
import com.example.crypto.ImeiValidator
import com.example.crypto.PasswordGenerator
import com.example.crypto.PasswordOptions
import com.example.crypto.PasswordStrength
import com.example.crypto.VaultAuthenticationException
import com.example.crypto.VaultCredentials
import com.example.model.AccountCategory
import com.example.model.AccountEntry
import com.example.model.DeviceBindingType
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoAndImeiTest {

  private val deviceOneImei = "356938035643809"
  private val deviceTwoImei = "490154203237518"

  @Test
  fun luhnImeiValidation_acceptsValidAndRejectsTampered() {
    assertTrue(ImeiValidator.isValidImei(deviceOneImei))
    assertTrue(ImeiValidator.isValidImei(deviceTwoImei))
    assertFalse(ImeiValidator.isValidImei("356938035643800"))
    assertFalse(ImeiValidator.isValidImei("12345"))
    assertEquals('9', ImeiValidator.computeCheckDigit("35693803564380"))
  }

  @Test
  fun pbkdf2HmacSha256_matchesJavaStandardImplementation() {
    val engine = AesVaultCryptoEngine()
    val password = "KRYPTON-IMEI:$deviceOneImei".toCharArray()
    val salt = ByteArray(16) { it.toByte() }
    val iterations = 1000

    val expected =
      SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(password, salt, iterations, 256))
        .encoded

    val actual =
      engine.pbkdf2HmacSha256(
        password = String(password).toByteArray(Charsets.UTF_8),
        salt = salt,
        iterations = iterations,
        keyLengthBytes = 32,
      )

    assertArrayEquals(expected, actual)
  }

  @Test
  fun twoSlotVault_supportsImeiUnlock_andCrossDevicePinRecovery_andKeyRotation() {
    val engine = AesVaultCryptoEngine()
    val entries =
      listOf(
        AccountEntry(
          id = "acc-1",
          title = "Proton Mail",
          category = AccountCategory.PERSONAL,
          username = "alice@proton.me",
          password = "S3cur3#Vault!Password",
          website = "https://proton.me",
          notes = "Recovery phrase on SD",
        ),
        AccountEntry(
          id = "acc-2",
          title = "Chase Bank",
          category = AccountCategory.BANKING,
          username = "alice_chase",
          password = "Bank$9928!Strong",
        ),
      )

    // 1. Initialize on Device 1
    val (envelope1, dek1) =
      engine.createEncryptedVault(
        accounts = entries,
        credentials =
          VaultCredentials(
            imei = deviceOneImei,
            secondaryPin = "8421",
            recoveryPin = "recover-9942",
          ),
        iterations = 1000,
      )
    val parsed1 = engine.parseEnvelope(engine.serializeEnvelope(envelope1))

    // 2. Unlock on Device 1 via IMEI + Master PIN
    val session1 = engine.decryptWithImei(parsed1, deviceOneImei, secondaryPin = "8421")
    assertEquals(entries, session1.accounts)

    // Wrong IMEI on Device 1 must fail
    var wrongImeiFailed = false
    try {
      engine.decryptWithImei(parsed1, deviceTwoImei, secondaryPin = "8421")
    } catch (_: VaultAuthenticationException) {
      wrongImeiFailed = true
    }
    assertTrue(wrongImeiFailed)

    // 3. Re-encrypt with active DEK on account addition (fresh IV)
    val updatedEntries =
      entries +
        AccountEntry(
          id = "acc-3",
          title = "GitHub",
          category = AccountCategory.CLOUD,
          username = "alice-dev",
          password = "GH!Token2026",
        )
    val envelope2 = engine.reEncryptPayloadWithDek(updatedEntries, dek1, parsed1)
    assertNotEquals(parsed1.dataIvBase64, envelope2.dataIvBase64)

    // 4. Move SD card to Device 2 and recover via Recovery PIN
    val wrongPinRejected =
      try {
        engine.decryptWithRecoveryPin(envelope2, "wrong-pin")
        false
      } catch (_: VaultAuthenticationException) {
        true
      }
    assertTrue(wrongPinRejected)

    val recovered = engine.decryptWithRecoveryPin(envelope2, "recover-9942")
    assertEquals(updatedEntries, recovered)

    // 5. Re-key vault for Device 2 (new DEK, new IMEI, new Owner PIN, new Recovery PIN)
    val (migratedEnvelope, _) =
      engine.createEncryptedVault(
        accounts = recovered,
        credentials =
          VaultCredentials(
            imei = deviceTwoImei,
            secondaryPin = "9137",
            recoveryPin = "new-device-pin-77",
          ),
        iterations = 1000,
      )

    // Old Device 1 IMEI must no longer unlock migrated vault
    var oldImeiRejected = false
    try {
      engine.decryptWithImei(migratedEnvelope, deviceOneImei, secondaryPin = "8421")
    } catch (_: VaultAuthenticationException) {
      oldImeiRejected = true
    }
    assertTrue(oldImeiRejected)

    // New Device 2 IMEI + Owner PIN unlocks all recovered accounts
    val session2 = engine.decryptWithImei(migratedEnvelope, deviceTwoImei, secondaryPin = "9137")
    assertEquals(updatedEntries, session2.accounts)
  }

  @Test
  fun ownerMasterPin_isMandatory_andBlocksImeiOnlyUnlock() {
    val engine = AesVaultCryptoEngine()
    val entries =
      listOf(
        AccountEntry(
          id = "acc-owner",
          title = "Vault Email",
          category = AccountCategory.PERSONAL,
          username = "owner@example.com",
          password = "Owner#Secret!Password",
        )
      )

    var shortPinRejected = false
    try {
      engine.createEncryptedVault(
        accounts = entries,
        credentials =
          VaultCredentials(
            imei = deviceOneImei,
            secondaryPin = "123",
            recoveryPin = "recover-9942",
          ),
        iterations = 1000,
      )
    } catch (_: IllegalArgumentException) {
      shortPinRejected = true
    }
    assertTrue(shortPinRejected)

    val (envelope, _) =
      engine.createEncryptedVault(
        accounts = entries,
        credentials =
          VaultCredentials(
            imei = deviceOneImei,
            secondaryPin = "owner-4421",
            recoveryPin = "recover-9942",
          ),
        iterations = 1000,
      )

    // Knowing hardware IMEI alone without Owner PIN must fail
    var imeiOnlyRejected = false
    try {
      engine.decryptWithImei(envelope, deviceOneImei, secondaryPin = null)
    } catch (_: VaultAuthenticationException) {
      imeiOnlyRejected = true
    }
    assertTrue(imeiOnlyRejected)

    var wrongOwnerPinRejected = false
    try {
      engine.decryptWithImei(envelope, deviceOneImei, secondaryPin = "wrong-pin")
    } catch (_: VaultAuthenticationException) {
      wrongOwnerPinRejected = true
    }
    assertTrue(wrongOwnerPinRejected)

    val unlocked = engine.decryptWithImei(envelope, deviceOneImei, secondaryPin = "owner-4421")
    assertEquals(entries, unlocked.accounts)
  }

  @Test
  fun passwordGenerator_respectsOptionsAndEntropy() {
    val pwd =
      PasswordGenerator.generate(
        PasswordOptions(
          length = 24,
          includeUppercase = true,
          includeLowercase = true,
          includeDigits = true,
          includeSymbols = true,
          excludeAmbiguous = true,
        )
      )
    assertEquals(24, pwd.length)
    assertFalse(pwd.any { it in "0O1lI|" })
    assertTrue(PasswordGenerator.estimateEntropyBits(pwd) > 100.0)
    assertEquals(PasswordStrength.FORTRESS, PasswordGenerator.evaluateStrength(pwd))
  }

  @Test
  fun hardwareKeyVault_supportsKeystoreUnlock_andCrossDeviceRecovery() {
    val engine = AesVaultCryptoEngine()
    val entries =
      listOf(
        AccountEntry(
          id = "acc-hw-1",
          title = "Corporate SSO",
          category = AccountCategory.WORK,
          username = "owner@corp.io",
          password = "HwKey!2026#Vault",
        )
      )
    val hwSecretOne = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
    val hwSecretOther = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"

    val (envelope, _) =
      engine.createEncryptedVault(
        accounts = entries,
        credentials =
          VaultCredentials(
            binding = DeviceBindingCredential.HardwareKey(hwSecretOne),
            secondaryPin = "5521",
            recoveryPin = "recover-hw-88",
          ),
        iterations = 1000,
      )
    val parsed = engine.parseEnvelope(engine.serializeEnvelope(envelope))
    assertEquals(DeviceBindingType.ANDROID_KEYSTORE, parsed.deviceBindingType)

    // Same phone Keystore secret + correct Owner PIN unlocks
    val unlocked = engine.decryptWithHardwareKey(parsed, hwSecretOne, ownerPin = "5521")
    assertEquals(entries, unlocked.accounts)

    // Wrong Keystore secret (different phone) must fail even with correct Owner PIN
    var wrongHwRejected = false
    try {
      engine.decryptWithHardwareKey(parsed, hwSecretOther, ownerPin = "5521")
    } catch (_: VaultAuthenticationException) {
      wrongHwRejected = true
    }
    assertTrue(wrongHwRejected)

    // Wrong Owner PIN must fail even on the original phone
    var wrongPinRejected = false
    try {
      engine.decryptWithHardwareKey(parsed, hwSecretOne, ownerPin = "0000")
    } catch (_: VaultAuthenticationException) {
      wrongPinRejected = true
    }
    assertTrue(wrongPinRejected)

    // Recovery PIN recovers accounts so they can be re-keyed on a new Android 10+ or <10 device
    val recovered = engine.decryptWithRecoveryPin(parsed, "recover-hw-88")
    assertEquals(entries, recovered)
  }

  @Test
  fun tamperedEnvelope_rejectsKdfDos_downgrade_andMalformedCryptoParameters() {
    val engine = AesVaultCryptoEngine()
    val entries =
      listOf(
        AccountEntry(
          id = "acc-sec-1",
          title = "Security Audit Entry",
          category = AccountCategory.BANKING,
          username = "auditor",
          password = "Audit#2026!Secret",
        )
      )
    val (validEnvelope, _) =
      engine.createEncryptedVault(
        accounts = entries,
        credentials =
          VaultCredentials(
            imei = deviceOneImei,
            secondaryPin = "8421",
            recoveryPin = "recover-9942",
          ),
        iterations = 1000,
      )

    val validBytes = engine.serializeEnvelope(validEnvelope)
    val validJson = String(validBytes, Charsets.UTF_8)

    // 1. Reject KDF iteration CPU DoS inflation (2 billion rounds)
    val dosEnvelope =
      validEnvelope.copy(imeiSlot = validEnvelope.imeiSlot.copy(kdfIterations = 2_000_000_000))
    val dosRejected =
      runCatching { engine.parseEnvelope(engine.serializeEnvelope(dosEnvelope)) }.isFailure
    assertTrue(dosRejected)

    // 2. Reject weak KDF iteration downgrade (1 round)
    val weakIterEnvelope =
      validEnvelope.copy(imeiSlot = validEnvelope.imeiSlot.copy(kdfIterations = 1))
    val weakIterRejected =
      runCatching { engine.parseEnvelope(engine.serializeEnvelope(weakIterEnvelope)) }.isFailure
    assertTrue(weakIterRejected)

    // 3. Reject cipher downgrade (e.g., AES/ECB/PKCS5Padding)
    val downgradeJson = validJson.replace("AES/GCM/NoPadding", "AES/ECB/PKCS5Padding")
    val downgradeRejected =
      runCatching { engine.parseEnvelope(downgradeJson.toByteArray(Charsets.UTF_8)) }.isFailure
    assertTrue(downgradeRejected)

    // 4. Reject short salt or invalid 4-byte IV
    val badIvEnvelope = validEnvelope.copy(dataIvBase64 = "AAAA")
    val badIvRejected =
      runCatching { engine.parseEnvelope(engine.serializeEnvelope(badIvEnvelope)) }.isFailure
    assertTrue(badIvRejected)

    // 5. Reject malformed Base64 cleanly
    val badB64Envelope = validEnvelope.copy(dataIvBase64 = "!!!not-base64!!!")
    val badB64Rejected =
      runCatching { engine.parseEnvelope(engine.serializeEnvelope(badB64Envelope)) }.isFailure
    assertTrue(badB64Rejected)
  }
}
