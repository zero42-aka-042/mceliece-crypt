# Classic McEliece PQC — Android Encryption App

[![Android CI](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Bouncy Castle](https://img.shields.io/badge/Crypto-Bouncy%20Castle%201.80-orange)](https://www.bouncycastle.org)

An Android application for post-quantum text and file encryption/decryption powered by **Classic McEliece** (NIST Round 4 / ISO candidate) paired with **AES-256-GCM** hybrid encryption. Built with Kotlin, Jetpack Compose (Material 3 Dark/Light themes), and Bouncy Castle (`bcprov-jdk18on`).

---

## ✨ Features

- **All 10 Classic McEliece Parameter Sets Supported:**
  - `348864` / `348864f`
  - `460896` / `460896f`
  - `6688128` / `6688128f`
  - `6960119` / `6960119f`
  - `8192128` / `8192128f`
- **Text Encryption & Decryption:** Encrypts UTF-8 text into a clean, portable JSON payload containing the algorithm ID and Base64 ciphertext. Automatically detects the algorithm version during decryption.
- **File Encryption & Decryption:** Encrypts any file into `<original_filename>.enc` and restores the original filename and binary contents upon decryption.
- **Key Management:**
  - Regenerate key pairs individually per algorithm or batch-regenerate all 10 key pairs at once.
  - **Export** public and secret keys to any user-selected directory via Android Storage Access Framework (`SAF`) using standardized filenames (`public-mceliece-<variant>.txt` and `secret-mceliece-<variant>.txt`).
  - **Import** single or multiple key files with automatic variant detection and Bouncy Castle cryptographic parameter validation.
- **Modern Material 3 UI:** Dark theme enabled by default with a one-tap Dark/Light mode toggle in the top bar.

---

## 🔐 Cryptographic Design (KEM + DEM)

Because Classic McEliece is a **Key Encapsulation Mechanism (KEM)**, this application implements a standard hybrid **KEM-DEM** construction:

1. **Key Encapsulation (KEM):** `CMCEKEMGenerator` generates an ephemeral shared secret and encapsulates it using the recipient's Classic McEliece public key.
2. **Key Derivation (KDF):** A 256-bit symmetric key is derived via `SHA-256("ClassicMcEliece-<variant_id>" || shared_secret)` to bind the key to the specific parameter set.
3. **Data Encapsulation (DEM):** The plaintext (UTF-8 text or raw file bytes) is encrypted with **AES-256-GCM** using a 96-bit `SecureRandom` IV and a 128-bit authentication tag.
4. **Payload Framing:**
   ```text
   [4-byte Big-Endian KEM Length] || [KEM Ciphertext] || [12-byte GCM IV] || [AES-GCM Ciphertext + Tag]
   ```
   The resulting binary packet is Base64-encoded and wrapped in JSON.

---

## 📦 Output & Key File Formats

### Encrypted JSON Output (Text & `.enc` Files)
```json
{
    "algorithm": "8192128",
    "ciphertext": "<Base64-encoded hybrid payload>"
}
```

### Exported Key Files
When exporting keys to a chosen folder, the app writes Base64-encoded keys with the following naming convention:
- `public-mceliece-8192128.txt`
- `secret-mceliece-8192128.txt`

*(Replacing `8192128` with the corresponding algorithm identifier such as `348864`, `6688128f`, etc.)*

---

## 🛠️ Building the APK

### Option 1: GitHub Actions (Cloud Build)
This repository includes a pre-configured workflow at `.github/workflows/build-apk.yml`.
1. Push the project to a GitHub repository.
2. Open the **Actions** tab and run the **Build Android APK** workflow (or push to `main`).
3. Download `app-debug.apk` from the **Artifacts** section once the build finishes.

### Option 2: Android Studio (Local Build)
1. Clone the repository and open the root directory in **Android Studio** (Ladybug or newer recommended).
2. Let Gradle sync all dependencies (`JDK 17`, `compileSdk 35`, `minSdk 26`).
3. Navigate to **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Locate the compiled APK at:
   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```

---

## 📁 Project Structure

```text
app/src/main/java/org/zero42/mceliece_crypt/
├── crypto/
│   ├── McElieceVariant.kt       # Enum of all 10 Classic McEliece parameter sets
│   └── McElieceCryptoEngine.kt  # Key generation, KEM + AES-256-GCM, JSON serialization
├── storage/
│   └── KeyStorageManager.kt     # Internal key storage + SAF directory export & file import
├── ui/
│   ├── MainViewModel.kt         # StateFlow management & background coroutine tasks
│   ├── McElieceAppScreen.kt     # Compose UI (Text, Files, and Keys tabs)
│   └── theme/
│       └── Theme.kt             # Material 3 Dark & Light color schemes
└── MainActivity.kt              # Edge-to-edge activity entry point
```

---

## ⚠️ Memory Note

Classic McEliece features large public keys (up to **~1.35 MB** for `8192128` / `8192128f`). `android:largeHeap="true"` is enabled in `AndroidManifest.xml` to ensure smooth batch key generation and large file processing on mobile devices.
