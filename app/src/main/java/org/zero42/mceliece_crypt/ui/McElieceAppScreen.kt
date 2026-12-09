package org.zero42.mceliece_crypt.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.zero42.mceliece_crypt.crypto.McElieceVariant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McElieceAppScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Classic McEliece PQC") }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.TextFields, contentDescription = null) },
                    label = { Text("Text") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.InsertDriveFile, contentDescription = null) },
                    label = { Text("Files") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Key, contentDescription = null) },
                    label = { Text("Keys") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.progressMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = state.showOpennessBanner,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                KeepAndroidOpenBanner(
                    onOpenLink = {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://keepandroidopen.org/")
                        )
                        runCatching { context.startActivity(intent) }
                    },
                    onDismiss = { viewModel.dismissOpennessBanner() }
                )
            }

            state.statusBanner?.let { banner ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.isError)
                            MaterialTheme.colorScheme.errorContainer
                        else
                            MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = banner,
                        modifier = Modifier.padding(12.dp),
                        color = if (state.isError)
                            MaterialTheme.colorScheme.onErrorContainer
                        else
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (selectedTab != 3) {
                VariantDropdownSelector(
                    selected = state.selectedVariant,
                    onSelect = { viewModel.selectVariant(it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            when (selectedTab) {
                0 -> TextCryptoTab(state = state, viewModel = viewModel)
                1 -> FileCryptoTab(state = state, viewModel = viewModel)
                2 -> KeyManagerTab(state = state, viewModel = viewModel)
                3 -> SettingsTab(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
fun KeepAndroidOpenBanner(
    onOpenLink: () -> Unit,
    onDismiss: () -> Unit
) {
    val bannerBg = Color(0xFF7D1D1D)
    val bannerFg = Color(0xFFFEE2E2)
    val shape = RoundedCornerShape(16.dp)

    Surface(
        color = bannerBg,
        contentColor = bannerFg,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(shape)
            .clickable(onClick = onOpenLink)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.NewReleases,
                contentDescription = null,
                tint = bannerFg,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Android's openness and F-Droid are threatened by Google. We need your help:\nhttps://keepandroidopen.org/",
                style = MaterialTheme.typography.bodyMedium,
                color = bannerFg,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = bannerFg
                )
            }
        }
    }
}

@Composable
fun SettingsTab(state: McElieceUiState, viewModel: MainViewModel) {
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                SettingsSwitchRow(
                    title = "Dark Theme",
                    subtitle = "Use dark Material 3 color scheme",
                    checked = state.isDarkTheme,
                    onCheckedChange = { viewModel.setDarkTheme(it) }
                )
                SettingsSwitchRow(
                    title = "Material You (Dynamic Color)",
                    subtitle = if (supportsDynamicColor) {
                        "Adapt app palette to system wallpaper colors"
                    } else {
                        "Requires Android 12 or higher (using fallback palette)"
                    },
                    checked = state.isDynamicColor && supportsDynamicColor,
                    onCheckedChange = { if (supportsDynamicColor) viewModel.setDynamicColor(it) }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Decryption Security",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                SettingsSwitchRow(
                    title = "Require Hash",
                    subtitle = "Reject decryption if JSON lacks cipher_sha256 or cipher_sha1",
                    checked = state.requireHash,
                    onCheckedChange = { viewModel.setRequireHash(it) }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "JSON Output Generation",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                SettingsSwitchRow(
                    title = "cipher_sha256",
                    subtitle = "Include SHA-256 hash of ciphertext",
                    monospaceTitle = true,
                    checked = state.jsonOptions.includeCipherSha256,
                    onCheckedChange = {
                        viewModel.updateJsonOptions(
                            state.jsonOptions.copy(includeCipherSha256 = it)
                        )
                    }
                )
                SettingsSwitchRow(
                    title = "cipher_sha1",
                    subtitle = "Include SHA-1 hash of ciphertext",
                    monospaceTitle = true,
                    checked = state.jsonOptions.includeCipherSha1,
                    onCheckedChange = {
                        viewModel.updateJsonOptions(
                            state.jsonOptions.copy(includeCipherSha1 = it)
                        )
                    }
                )
                SettingsSwitchRow(
                    title = "encrypt_date",
                    subtitle = "Include exact UTC timestamp (ISO-8601)",
                    monospaceTitle = true,
                    checked = state.jsonOptions.includeEncryptDate,
                    onCheckedChange = {
                        viewModel.updateJsonOptions(
                            state.jsonOptions.copy(includeEncryptDate = it)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    monospaceTitle: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                fontFamily = if (monospaceTitle) FontFamily.Monospace else FontFamily.Default,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VariantDropdownSelector(
    selected: McElieceVariant,
    onSelect: (McElieceVariant) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = "${selected.id} (${selected.displayName})",
            onValueChange = {},
            readOnly = true,
            label = { Text("Classic McEliece Variant") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            McElieceVariant.entries.forEach { variant ->
                DropdownMenuItem(
                    text = { Text("${variant.id} — ${variant.displayName}") },
                    onClick = {
                        onSelect(variant)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun TextCryptoTab(state: McElieceUiState, viewModel: MainViewModel) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = state.plainTextInput,
            onValueChange = { viewModel.updatePlainText(it) },
            label = { Text("Plaintext / Decrypted Text") },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.encryptText() },
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Encrypt")
            }

            OutlinedButton(
                onClick = { viewModel.decryptText() },
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.LockOpen, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Decrypt")
            }
        }

        OutlinedTextField(
            value = state.jsonTextOutput,
            onValueChange = { viewModel.updateJsonText(it) },
            label = { Text("JSON Output") },
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("McEliece JSON", state.jsonTextOutput))
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Copy JSON")
            }

            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val pasted = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                    if (pasted.isNotEmpty()) viewModel.updateJsonText(pasted)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Paste JSON")
            }
        }
    }
}

@Composable
fun FileCryptoTab(state: McElieceUiState, viewModel: MainViewModel) {
    val pickSourceFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.onSourceFileSelected(it) }
    }

    val createEncryptedFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let { viewModel.encryptSelectedFileToUri(it) }
    }

    val createDecryptedFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        uri?.let { viewModel.decryptSelectedFileToUri(it) }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Selected file:", style = MaterialTheme.typography.labelMedium)
                Text(
                    text = state.selectedSourceFileName ?: "No file selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { pickSourceFileLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.isBusy
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Select File")
                }
            }
        }

        val sourceName = state.selectedSourceFileName
        val hasFile = state.selectedSourceFileUri != null && sourceName != null

        Button(
            onClick = {
                val targetName = "${sourceName}.enc"
                createEncryptedFileLauncher.launch(targetName)
            },
            enabled = hasFile && !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.EnhancedEncryption, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Encrypt to ${sourceName ?: "(filename)"}.enc")
        }

        OutlinedButton(
            onClick = {
                val restoredName = sourceName?.removeSuffix(".enc")?.ifBlank { "decrypted_file" }
                    ?: "decrypted_file"
                createDecryptedFileLauncher.launch(restoredName)
            },
            enabled = hasFile && !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.NoEncryption, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Decrypt .enc File")
        }
    }
}

@Composable
fun KeyManagerTab(state: McElieceUiState, viewModel: MainViewModel) {
    var exportAllMode by remember { mutableStateOf(false) }

    val exportDirLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.exportKeysToDirectory(it, exportAll = exportAllMode) }
    }

    val importFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importKeysFromUris(uris)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.regenerateSingleKey(state.selectedVariant) },
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Regenerate ${state.selectedVariant.id}")
            }

            OutlinedButton(
                onClick = { viewModel.regenerateAllKeys() },
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Autorenew, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Regenerate ALL (10)")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    exportAllMode = false
                    exportDirLauncher.launch(null)
                },
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Upload, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Export (${state.selectedVariant.id})")
            }

            OutlinedButton(
                onClick = {
                    exportAllMode = true
                    exportDirLauncher.launch(null)
                },
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.DriveFolderUpload, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Export ALL")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Button(
            onClick = { importFilesLauncher.launch(arrayOf("text/plain", "*/*")) },
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Import Keys (secret/public-mceliece-*.txt)")
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(state.keyStatuses) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.variant == state.selectedVariant)
                            MaterialTheme.colorScheme.primaryContainer
                        else
                            MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.variant.displayName,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (item.hasPublic && item.hasSecret) {
                                    "Public: ${item.publicSizeBytes} B | Secret: ${item.secretSizeBytes} B"
                                } else {
                                    "Public: ${if (item.hasPublic) "OK" else "missing"} | Secret: ${if (item.hasSecret) "OK" else "missing"}"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        IconButton(
                            onClick = { viewModel.regenerateSingleKey(item.variant) },
                            enabled = !state.isBusy
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Regenerate")
                        }
                    }
                }
            }
        }
    }
}
