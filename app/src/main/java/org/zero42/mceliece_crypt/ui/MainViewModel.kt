package org.zero42.mceliece_crypt.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.zero42.mceliece_crypt.crypto.JsonOutputOptions
import org.zero42.mceliece_crypt.crypto.McElieceCryptoEngine
import org.zero42.mceliece_crypt.crypto.McElieceVariant
import org.zero42.mceliece_crypt.storage.KeyStorageManager

data class VariantKeyStatus(
    val variant: McElieceVariant,
    val hasPublic: Boolean,
    val hasSecret: Boolean,
    val publicSizeBytes: Int,
    val secretSizeBytes: Int
)

data class McElieceUiState(
    val isDarkTheme: Boolean = true,
    val isDynamicColor: Boolean = true,
    val requireHash: Boolean = false,
    val showOpennessBanner: Boolean = true,
    val selectedVariant: McElieceVariant = McElieceVariant.MCELIECE_8192128F,
    val jsonOptions: JsonOutputOptions = JsonOutputOptions(),
    val keyStatuses: List<VariantKeyStatus> = emptyList(),
    val isBusy: Boolean = false,
    val progressMessage: String? = null,
    val statusBanner: String? = null,
    val isError: Boolean = false,
    val plainTextInput: String = "",
    val jsonTextOutput: String = "",
    val selectedSourceFileUri: Uri? = null,
    val selectedSourceFileName: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = KeyStorageManager(application.applicationContext)

    private val _uiState = MutableStateFlow(
        McElieceUiState(
            isDarkTheme = storage.isDarkTheme(),
            isDynamicColor = storage.isDynamicColor(),
            requireHash = storage.isRequireHash(),
            showOpennessBanner = !storage.isOpennessBannerDismissed(),
            jsonOptions = storage.getJsonOutputOptions()
        )
    )
    val uiState: StateFlow<McElieceUiState> = _uiState.asStateFlow()

    init {
        refreshKeyStatuses()
        if (!storage.hasKeyPair(_uiState.value.selectedVariant)) {
            regenerateSingleKey(_uiState.value.selectedVariant)
        }
    }

    fun dismissOpennessBanner() {
        storage.dismissOpennessBanner()
        _uiState.update { it.copy(showOpennessBanner = false) }
    }

    fun setDarkTheme(enabled: Boolean) {
        storage.saveDarkTheme(enabled)
        _uiState.update { it.copy(isDarkTheme = enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        storage.saveDynamicColor(enabled)
        _uiState.update { it.copy(isDynamicColor = enabled) }
    }

    fun setRequireHash(required: Boolean) {
        storage.saveRequireHash(required)
        _uiState.update { it.copy(requireHash = required) }
    }

    fun updateJsonOptions(updated: JsonOutputOptions) {
        storage.saveJsonOutputOptions(updated)
        _uiState.update { it.copy(jsonOptions = updated) }
    }

    fun selectVariant(variant: McElieceVariant) {
        _uiState.update { it.copy(selectedVariant = variant, statusBanner = null) }
    }

    fun updatePlainText(text: String) {
        _uiState.update { it.copy(plainTextInput = text) }
    }

    fun updateJsonText(json: String) {
        _uiState.update { it.copy(jsonTextOutput = json) }
    }

    fun refreshKeyStatuses() {
        val statuses = McElieceVariant.entries.map { variant ->
            val pub = storage.getPublicKey(variant)
            val sec = storage.getSecretKey(variant)
            VariantKeyStatus(
                variant = variant,
                hasPublic = pub != null,
                hasSecret = sec != null,
                publicSizeBytes = pub?.size ?: 0,
                secretSizeBytes = sec?.size ?: 0
            )
        }
        _uiState.update { it.copy(keyStatuses = statuses) }
    }

    fun regenerateSingleKey(variant: McElieceVariant) {
        viewModelScope.launch {
            setBusy(true, "Generating keys for ${variant.id}...")
            try {
                withContext(Dispatchers.Default) {
                    val pair = McElieceCryptoEngine.generateKeyPair(variant)
                    storage.saveKeyPair(pair)
                }
                refreshKeyStatuses()
                showMessage("Keys for ${variant.id} regenerated successfully", isError = false)
            } catch (e: Exception) {
                showMessage("Key generation error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun regenerateAllKeys() {
        viewModelScope.launch {
            val allVariants = McElieceVariant.entries
            setBusy(true, "Preparing...")
            try {
                withContext(Dispatchers.Default) {
                    allVariants.forEachIndexed { index, variant ->
                        _uiState.update {
                            it.copy(progressMessage = "Generating [${index + 1}/${allVariants.size}]: ${variant.id}...")
                        }
                        val pair = McElieceCryptoEngine.generateKeyPair(variant)
                        storage.saveKeyPair(pair)
                    }
                }
                refreshKeyStatuses()
                showMessage("All ${allVariants.size} key pairs regenerated successfully", isError = false)
            } catch (e: Exception) {
                showMessage("Batch generation error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun exportKeysToDirectory(treeUri: Uri, exportAll: Boolean) {
        viewModelScope.launch {
            setBusy(true, "Exporting keys...")
            try {
                val exportedCount = withContext(Dispatchers.IO) {
                    if (exportAll) {
                        val readyVariants = McElieceVariant.entries.filter { storage.hasKeyPair(it) }
                        require(readyVariants.isNotEmpty()) { "No generated keys found to export" }
                        readyVariants.forEach { storage.exportVariantToDirectory(treeUri, it) }
                        readyVariants.size
                    } else {
                        storage.exportVariantToDirectory(treeUri, _uiState.value.selectedVariant)
                        1
                    }
                }
                val msg = if (exportAll) {
                    "Exported key pairs: $exportedCount"
                } else {
                    val id = _uiState.value.selectedVariant.id
                    "Saved public-mceliece-$id.txt and secret-mceliece-$id.txt"
                }
                showMessage(msg, isError = false)
            } catch (e: Exception) {
                showMessage("Export error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun importKeysFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            setBusy(true, "Importing keys...")
            try {
                val results = withContext(Dispatchers.IO) {
                    uris.map { uri -> storage.importKeyFromUri(uri) }
                }
                refreshKeyStatuses()
                showMessage(results.joinToString("\n"), isError = false)
            } catch (e: Exception) {
                showMessage("Import error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun encryptText() {
        val text = _uiState.value.plainTextInput
        if (text.isEmpty()) {
            showMessage("Enter text to encrypt", isError = true)
            return
        }
        val variant = _uiState.value.selectedVariant
        val options = _uiState.value.jsonOptions
        viewModelScope.launch {
            setBusy(true, "Encrypting text (${variant.id})...")
            try {
                val jsonResult = withContext(Dispatchers.Default) {
                    val pubKey = storage.getPublicKey(variant)
                        ?: throw IllegalStateException("Public key for ${variant.id} not found. Generate or import a key first.")
                    McElieceCryptoEngine.encryptToJson(
                        variant = variant,
                        publicKeyBytes = pubKey,
                        plaintext = text.toByteArray(Charsets.UTF_8),
                        options = options
                    )
                }
                _uiState.update { it.copy(jsonTextOutput = jsonResult) }
                showMessage("Text encrypted (${variant.id})", isError = false)
            } catch (e: Exception) {
                showMessage("Encryption error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun decryptText() {
        val jsonInput = _uiState.value.jsonTextOutput
        if (jsonInput.isBlank()) {
            showMessage("Paste JSON ciphertext first", isError = true)
            return
        }
        val requireHash = _uiState.value.requireHash
        viewModelScope.launch {
            setBusy(true, "Decrypting & verifying text...")
            try {
                val result = withContext(Dispatchers.Default) {
                    McElieceCryptoEngine.decryptFromJson(
                        jsonString = jsonInput,
                        requireHash = requireHash
                    ) { variant ->
                        storage.getSecretKey(variant)
                            ?: throw IllegalStateException("Secret key for algorithm ${variant.id} is missing")
                    }
                }
                _uiState.update {
                    it.copy(
                        selectedVariant = result.variant,
                        plainTextInput = result.plaintext.toString(Charsets.UTF_8)
                    )
                }
                val suffix = if (result.verifiedChecks.isNotEmpty()) {
                    "\nVerified: ${result.verifiedChecks.joinToString(" • ")}"
                } else {
                    ""
                }
                showMessage("Text decrypted (${result.variant.id})$suffix", isError = false)
            } catch (e: Exception) {
                showMessage("Decryption / verification error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun onSourceFileSelected(uri: Uri) {
        val name = resolveFileName(uri) ?: "file"
        _uiState.update {
            it.copy(
                selectedSourceFileUri = uri,
                selectedSourceFileName = name,
                statusBanner = null
            )
        }
    }

    fun encryptSelectedFileToUri(destinationUri: Uri) {
        val sourceUri = _uiState.value.selectedSourceFileUri ?: return
        val variant = _uiState.value.selectedVariant
        val options = _uiState.value.jsonOptions

        viewModelScope.launch {
            setBusy(true, "Encrypting file (${variant.id})...")
            try {
                withContext(Dispatchers.IO) {
                    val pubKey = storage.getPublicKey(variant)
                        ?: throw IllegalStateException("Public key for ${variant.id} not found")
                    val resolver = getApplication<Application>().contentResolver
                    val fileBytes = resolver.openInputStream(sourceUri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Failed to read source file")

                    val jsonOutput = McElieceCryptoEngine.encryptToJson(
                        variant = variant,
                        publicKeyBytes = pubKey,
                        plaintext = fileBytes,
                        options = options
                    )

                    resolver.openOutputStream(destinationUri, "wt")?.use { out ->
                        out.write(jsonOutput.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Failed to write encrypted file")
                }
                showMessage("File encrypted successfully (${variant.id})", isError = false)
            } catch (e: Exception) {
                showMessage("File encryption error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    fun decryptSelectedFileToUri(destinationUri: Uri) {
        val sourceUri = _uiState.value.selectedSourceFileUri ?: return
        val requireHash = _uiState.value.requireHash

        viewModelScope.launch {
            setBusy(true, "Decrypting & verifying file...")
            try {
                val result = withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val jsonContent = resolver.openInputStream(sourceUri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("Failed to read .enc file")

                    val decryptResult = McElieceCryptoEngine.decryptFromJson(
                        jsonString = jsonContent,
                        requireHash = requireHash
                    ) { v ->
                        storage.getSecretKey(v)
                            ?: throw IllegalStateException("Secret key for algorithm ${v.id} not found")
                    }

                    resolver.openOutputStream(destinationUri, "wt")?.use { out ->
                        out.write(decryptResult.plaintext)
                    } ?: throw IllegalStateException("Failed to save decrypted file")

                    decryptResult
                }
                val suffix = if (result.verifiedChecks.isNotEmpty()) {
                    "\nVerified: ${result.verifiedChecks.joinToString(" • ")}"
                } else {
                    ""
                }
                showMessage("File decrypted (${result.variant.id})$suffix", isError = false)
            } catch (e: Exception) {
                showMessage("File decryption / verification error: ${e.message}", isError = true)
            } finally {
                setBusy(false, null)
            }
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        val cursor = getApplication<Application>().contentResolver.query(uri, null, null, null, null)
        return cursor?.use {
            val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (it.moveToFirst() && nameIndex >= 0) it.getString(nameIndex) else null
        }
    }

    private fun setBusy(busy: Boolean, message: String?) {
        _uiState.update { it.copy(isBusy = busy, progressMessage = message) }
    }

    private fun showMessage(message: String, isError: Boolean) {
        _uiState.update { it.copy(statusBanner = message, isError = isError) }
    }
}
