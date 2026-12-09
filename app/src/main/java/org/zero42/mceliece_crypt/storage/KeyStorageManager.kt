package org.zero42.mceliece_crypt.storage

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import org.bouncycastle.pqc.crypto.cmce.CMCEPrivateKeyParameters
import org.bouncycastle.pqc.crypto.cmce.CMCEPublicKeyParameters
import org.zero42.mceliece_crypt.crypto.JsonOutputOptions
import org.zero42.mceliece_crypt.crypto.McElieceKeyPairBytes
import org.zero42.mceliece_crypt.crypto.McElieceVariant
import java.io.File
import java.io.IOException

class KeyStorageManager(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("mceliece_app_settings", Context.MODE_PRIVATE)
    }

    private val keysDir: File
        get() = File(context.filesDir, "mceliece_keys").apply { mkdirs() }

    private fun publicKeyFile(variant: McElieceVariant) =
        File(keysDir, "public-mceliece-${variant.id}.bin")

    private fun secretKeyFile(variant: McElieceVariant) =
        File(keysDir, "secret-mceliece-${variant.id}.bin")

    fun isDarkTheme(): Boolean = prefs.getBoolean("dark_theme", true)

    fun saveDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean("dark_theme", enabled).apply()
    }

    fun isDynamicColor(): Boolean = prefs.getBoolean("dynamic_color", true)

    fun saveDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun isRequireHash(): Boolean = prefs.getBoolean("require_hash", false)

    fun saveRequireHash(required: Boolean) {
        prefs.edit().putBoolean("require_hash", required).apply()
    }

    fun isOpennessBannerDismissed(): Boolean =
        prefs.getBoolean("openness_banner_dismissed", false)

    fun dismissOpennessBanner() {
        prefs.edit().putBoolean("openness_banner_dismissed", true).apply()
    }

    fun getJsonOutputOptions(): JsonOutputOptions = JsonOutputOptions(
        includeCipherSha256 = prefs.getBoolean("include_cipher_sha256", true),
        includeCipherSha1 = prefs.getBoolean("include_cipher_sha1", true),
        includeEncryptDate = prefs.getBoolean("include_encrypt_date", true)
    )

    fun saveJsonOutputOptions(options: JsonOutputOptions) {
        prefs.edit()
            .putBoolean("include_cipher_sha256", options.includeCipherSha256)
            .putBoolean("include_cipher_sha1", options.includeCipherSha1)
            .putBoolean("include_encrypt_date", options.includeEncryptDate)
            .apply()
    }

    fun hasKeyPair(variant: McElieceVariant): Boolean =
        publicKeyFile(variant).exists() && secretKeyFile(variant).exists()

    fun getPublicKey(variant: McElieceVariant): ByteArray? =
        publicKeyFile(variant).takeIf { it.exists() }?.readBytes()

    fun getSecretKey(variant: McElieceVariant): ByteArray? =
        secretKeyFile(variant).takeIf { it.exists() }?.readBytes()

    fun saveKeyPair(keyPair: McElieceKeyPairBytes) {
        publicKeyFile(keyPair.variant).writeBytes(keyPair.publicKey)
        secretKeyFile(keyPair.variant).writeBytes(keyPair.secretKey)
    }

    fun exportVariantToDirectory(treeUri: Uri, variant: McElieceVariant) {
        val pubBytes = getPublicKey(variant)
            ?: throw IllegalStateException("Public key for ${variant.id} not found")
        val secBytes = getSecretKey(variant)
            ?: throw IllegalStateException("Secret key for ${variant.id} not found")

        val treeDir = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IOException("Failed to open selected directory")

        val pubFileName = "public-mceliece-${variant.id}.txt"
        val secFileName = "secret-mceliece-${variant.id}.txt"

        val pubBase64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP)
        val secBase64 = Base64.encodeToString(secBytes, Base64.NO_WRAP)

        writeOrReplaceTextFile(treeDir, pubFileName, pubBase64)
        writeOrReplaceTextFile(treeDir, secFileName, secBase64)
    }

    fun importKeyFromUri(fileUri: Uri): String {
        val docFile = DocumentFile.fromSingleUri(context, fileUri)
        val fileName = docFile?.name?.lowercase()
            ?: throw IOException("Failed to determine file name")

        val isSecret = when {
            fileName.startsWith("secret-mceliece-") -> true
            fileName.startsWith("public-mceliece-") -> false
            else -> throw IllegalArgumentException(
                "File name must start with secret-mceliece- or public-mceliece- ($fileName)"
            )
        }

        val rawVariantId = fileName
            .removePrefix("secret-mceliece-")
            .removePrefix("public-mceliece-")
            .removeSuffix(".txt")

        val variant = McElieceVariant.fromId(rawVariantId)
            ?: throw IllegalArgumentException("Unknown algorithm variant in file name: $rawVariantId")

        val base64Content = context.contentResolver.openInputStream(fileUri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText().trim()
        } ?: throw IOException("Failed to read file $fileName")

        val keyBytes = Base64.decode(base64Content, Base64.DEFAULT)

        if (isSecret) {
            CMCEPrivateKeyParameters(variant.params, keyBytes)
            secretKeyFile(variant).writeBytes(keyBytes)
        } else {
            CMCEPublicKeyParameters(variant.params, keyBytes)
            publicKeyFile(variant).writeBytes(keyBytes)
        }

        val typeLabel = if (isSecret) "secret" else "public"
        return "Imported $typeLabel key (${variant.id})"
    }

    private fun writeOrReplaceTextFile(dir: DocumentFile, fileName: String, content: String) {
        dir.findFile(fileName)?.delete()
        val created = dir.createFile("text/plain", fileName)
            ?: throw IOException("Failed to create file $fileName")
        context.contentResolver.openOutputStream(created.uri, "wt")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: throw IOException("Failed to write to file $fileName")
    }
}
