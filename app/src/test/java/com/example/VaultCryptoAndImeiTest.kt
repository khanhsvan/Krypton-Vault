package com.example

import com.example.crypto.AesVaultCryptoEngine
import com.example.crypto.ImeiValidator
import com.example.crypto.PasswordGenerator
import com.example.crypto.PasswordOptions
import com.example.crypto.PasswordStrength
import com.example.crypto.VaultAuthenticationException
import com.example.crypto.VaultCredentials
import com.example.model.AccountCategory
import com.example.model.AccountEntry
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

    // 5. Re-key vault for Device 2 (new DEK, new IMEI, new Recovery PIN)
    val (migratedEnvelope, _) =
      engine.createEncryptedVault(
        accounts = recovered,
        credentials =
          VaultCredentials(
            imei = deviceTwoImei,
            secondaryPin = null,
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

    // New Device 2 IMEI unlocks all recovered accounts
    val session2 = engine.decryptWithImei(migratedEnvelope, deviceTwoImei)
    assertEquals(updatedEntries, session2.accounts)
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
}
