# Release Notes — Krypton Vault v1.0

**Package ID:** `com.aistudio.kryptonvault.xrmqzv`  
**Version:** `1.0` (`versionCode: 1`)  
**Compatibility:** Android 7.0 (API 24) – Android 16 (API 36) • 32-bit (`armeabi-v7a`, `x86`) & 64-bit (`arm64-v8a`, `x86_64`)

---

## Highlights

- **SD Card Encrypted Vault (`krypton_vault.aes`):** Store all accounts inside a single AES-256-GCM encrypted container on any removable SD card folder selected via Storage Access Framework (`OpenDocumentTree`), preserving your credentials across factory resets and app reinstalls.
- **Hybrid Device & Owner Authentication:**
  - **Android 10+ (API 29+):** Uses a non-exportable **Android Keystore** hardware key combined with your mandatory **Owner Master PIN** (4+ characters)—no IMEI entry or phone permissions required.
  - **Android 7.0 – 9.0 (API 24–28):** Supports automatic hardware **IMEI** detection (`READ_PHONE_STATE`) or manual `*#06#` Luhn-verified IMEI input combined with your mandatory **Owner Master PIN**.
- **Cross-Device Recovery & Key Rotation:** Move your SD card to a new phone or fresh install, unlock with your **Recovery PIN** (6+ characters), and re-key the vault to the new device's hardware security credentials.
- **Account Management & Cryptographic Password Generator:**
  - Organize logins across 6 categories (*Banking, Social, Work, Cloud & Dev, Shopping, Personal*) with instant search and filtering.
  - Built-in `SecureRandom` password generator with live entropy estimation and configurable character sets.
- **Security Hardening:**
  - **AES-256-GCM** encryption with fresh 12-byte IVs per save and **310,000-round PBKDF2-HMAC-SHA256** key derivation.
  - **45-second clipboard auto-purge** (plus immediate clear on vault lock) with sensitive-clip flags.
  - **30-second auto-masking** for revealed passwords, **Recent Apps privacy veil** on pause, **tapjacking touch filtering** (`filterTouchesWhenObscured`), and optional `FLAG_SECURE` screenshot shield.
  - **Persistent brute-force lockout** with exponential cooldowns after 3 wrong attempts, **5-minute default auto-lock timer** (1–15 min configurable), and strict header/size bounds (`10 MB` cap, algorithm & KDF iteration checks).
  - **Zero cloud / zero backup exposure:** Zero internet permissions, `allowBackup="false"`, `usesCleartextTraffic="false"`, and explicit Android cloud-backup & device-transfer exclusions.
- **Themes & Bilingual Localization:**
  - **System, Light, and Dark** Material 3 themes.
  - Full **English** and **Tiếng Việt (Vietnamese)** localization with automatic system detection and an instant in-app language switcher.
- **Transparency:** Includes an **About & Privacy Disclosure** card in Security Settings summarizing version, offline guarantees, and permissions.

---

## Installation Notes

- **Debug Test APK:** [`app/app-debug.apk`](app/app-debug.apk) (`20 MB`, universal 32-bit & 64-bit).
- **Important for Public Distribution:** `app-debug.apk` is signed with a development debug certificate (`debuggable=true`) and bundles un-minified libraries, which may trigger Android installer / Play Protect warnings and slower installation on entry-level devices. For public release, generate a release-signed APK/AAB with your private release keystore.
