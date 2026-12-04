# Krypton Vault

**Offline, zero-cloud Android credential vault protected by AES-256-GCM encryption, hardware-bound device keys, and removable SD card persistence.**

> **GitHub Repository About:**
> `Offline AES-256-GCM Android password & account vault stored on a removable SD card (krypton_vault.aes), featuring Android Keystore / IMEI + Owner PIN two-factor binding, cross-device recovery, and zero cloud dependencies.`
>
> **Suggested Topics:** `android` `kotlin` `jetpack-compose` `aes-256-gcm` `password-manager` `offline-vault` `sd-card` `android-keystore`

---

## Overview

**Krypton Vault** is an offline Android password and account manager built with Kotlin and Jetpack Compose. Instead of syncing credentials to external servers or losing them during a factory reset, the entire vault is encrypted into a single portable file (`krypton_vault.aes`) stored in a user-selected SD card folder via Android's Storage Access Framework (SAF).

---

## Key Features

- **SD Card Persistence (Zero Cloud):** Stores all accounts inside `krypton_vault.aes` on any folder chosen via Storage Access Framework (`OpenDocumentTree`), surviving app uninstalls and factory resets.
- **Hybrid Device Authentication:**
  - **Android 10+ (API 29+):** Binds the vault to a non-exportable 256-bit AES key inside **Android Keystore** combined with a mandatory **Owner Master PIN** (no IMEI typing or phone permissions required).
  - **Android 7.0 – 9.0 (API 24–28):** Supports automatic hardware **IMEI** reading (`READ_PHONE_STATE`) or manual `*#06#` Luhn-verified IMEI input combined with a mandatory **Owner Master PIN**.
- **Cross-Device Recovery & Re-Keying:** Dual-slot key wrapping lets you move your SD card to a new phone or fresh install, decrypt all accounts using your **Recovery PIN**, and immediately rotate keys and bind the new device.
- **Account Management & Generator:**
  - Categorized accounts (*Banking, Social, Work, Cloud & Dev, Shopping, Personal*) with real-time search.
  - Built-in cryptographic `SecureRandom` password generator with live entropy estimation and configurable character sets.
- **Hardened Runtime Defenses:**
  - **310,000-round PBKDF2-HMAC-SHA256** key derivation and **AES-256-GCM** authenticated encryption with fresh 12-byte IVs on every write.
  - **Persistent brute-force lockout** with exponential cooldown after 3 failed attempts.
  - **Auto-lock inactivity timer** (5-minute default; configurable from 1 to 15 minutes) and lock-on-background option.
  - **Clipboard auto-purge:** Marks copied secrets as sensitive and clears matching clipboard contents automatically after 45 seconds or immediately on vault lock.
  - **Shoulder-surfing & UI protections:** Auto-masks revealed passwords after 30 seconds, covers unlocked screens with a privacy veil on pause/Recents, blocks obscured overlay touches (tapjacking), and offers an optional screenshot shield (`FLAG_SECURE`).
  - **Strict offline isolation:** Zero internet permissions, `allowBackup="false"`, `usesCleartextTraffic="false"`, and explicit backup/device-transfer exclusions.
- **Themes & Bilingual Support:** Supports **System / Light / Dark** themes and **English / Tiếng Việt (Vietnamese)** with automatic system detection and instant in-app switching.

---

## Requirements & Compatibility

- **Minimum Android Version:** Android 7.0 (API 24)
- **Target Android Version:** Android 16 (API 36)
- **Permissions:**
  - No network/internet permissions.
  - `READ_PHONE_STATE` is strictly scoped with `android:maxSdkVersion="28"` (only used on Android 7–9 for optional IMEI auto-read).

---

## How Encryption Works

1. A random 256-bit Data Encryption Key (**DEK**) encrypts your account list using **AES-256-GCM** with authenticated associated data (`KRYPTON_VAULT_V2_PAYLOAD`).
2. The DEK is independently wrapped into two key slots using **PBKDF2-HMAC-SHA256** (310,000 iterations, random 16-byte salt, fresh 12-byte IV):
   - **Slot 1 (Device Unlock):** Hardware Keystore sealed secret (Android 10+) or Device IMEI (Android 7–9) + **Owner Master PIN**.
   - **Slot 2 (New-Device Recovery):** Independent **Recovery PIN** (6+ characters) for migrating the SD card to a replacement phone.

---

## Prebuilt APK & Building from Source

- **Prebuilt Debug APK:** [`app/app-debug.apk`](app/app-debug.apk)
- **Build Debug APK:**
  ```bash
  gradle :app:assembleDebug
  ```
- **Run Cryptographic & Validation Unit Tests:**
  ```bash
  gradle :app:testDebugUnitTest --tests com.example.VaultCryptoAndImeiTest --tests com.example.ExampleUnitTest
  ```
