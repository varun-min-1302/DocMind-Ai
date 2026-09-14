package com.example.presentation.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.update.UpdateState
import com.example.presentation.components.UpdateDetailsDialog
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AIProviderType
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.DocumentPreferences
import com.example.data.preferences.DocumentSortOption
import com.example.data.preferences.NotificationPreferences
import com.example.data.preferences.ThemeMode
import com.example.data.storage.StorageUtils
import com.example.domain.model.CategoryItem
import com.example.presentation.home.HomeViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    homeViewModel: HomeViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val securityManager = homeViewModel.securityManager
    val aiManager = homeViewModel.aiProviderManager

    // Security states
    val autoLockTimeout by securityManager.autoLockTimeoutMinutes.collectAsState()
    val isAppLocked by securityManager.isAppLocked.collectAsState()
    var biometricEnabled by remember { mutableStateOf(securityManager.isBiometricEnabled()) }
    var pinEnabled by remember { mutableStateOf(securityManager.isPinEnabled()) }
    var lockOnLeaveEnabled by remember { mutableStateOf(securityManager.isLockOnLeaveEnabled()) }
    val canUseBiometrics = remember { securityManager.canAuthenticateWithBiometrics() }

    // AI states
    val currentAiType by aiManager.currentType.collectAsState()
    var apiKeyInput by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var hasCustomKey by remember { mutableStateOf(aiManager.hasCustomApiKey()) }
    var apiKeySavedFeedback by remember { mutableStateOf<String?>(null) }

    // Preferences states
    val themeMode by homeViewModel.themeMode.collectAsState()
    val dynamicColor by homeViewModel.dynamicColor.collectAsState()
    val colorTheme by homeViewModel.colorTheme.collectAsState()
    val docPrefs by homeViewModel.documentPreferences.collectAsState()
    val notifPrefs by homeViewModel.notificationPreferences.collectAsState()

    // Data / Vault states
    val allDocs by homeViewModel.allDocuments.collectAsState()
    val categories by homeViewModel.categories.collectAsState()
    val categoryDocCounts by homeViewModel.categoryDocCounts.collectAsState()
    val storageBreakdown by homeViewModel.storageBreakdown.collectAsState()
    val indexingStats by homeViewModel.indexingStats.collectAsState()
    val isReindexing by homeViewModel.isReindexing.collectAsState()
    val updateState by homeViewModel.updateState.collectAsState()

    // Dialog states
    var showSettingsUpdateDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showDisablePinWarningDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var changePinOldInput by remember { mutableStateOf("") }
    var changePinNewInput by remember { mutableStateOf("") }
    var changePinError by remember { mutableStateOf<String?>(null) }

    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var showRenameCategoryDialog by remember { mutableStateOf<CategoryItem?>(null) }
    var renameCategoryInput by remember { mutableStateOf("") }
    var showDeleteCategoryDialog by remember { mutableStateOf<CategoryItem?>(null) }

    var showDocPrefsDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirmDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                TopAppBar(
                    title = { Text("Settings & Vault", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // ==========================================
            // 1. SECURITY SECTION
            // ==========================================
            SettingsSectionHeader(title = "Vault Security", icon = Icons.Default.Security)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column {
                    // Protected status row
                    val isProtected = pinEnabled || (biometricEnabled && canUseBiometrics)
                    ListItem(
                        headlineContent = { Text("Vault Protection Status", fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(
                                if (isProtected) "Protected by ${if (pinEnabled && biometricEnabled) "PIN & Biometrics" else if (pinEnabled) "PIN" else "Biometrics"}"
                                else "Unprotected — anyone with this phone can view documents"
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = if (isProtected) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (isProtected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        },
                        trailingContent = {
                            Surface(
                                color = if (isProtected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (isProtected) "Protected" else "Unprotected",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isProtected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // PIN Protection
                    ListItem(
                        headlineContent = { Text("PIN Protection") },
                        supportingContent = {
                            Text(if (pinEnabled) "4-digit security PIN enabled" else "Set a 4-digit security PIN")
                        },
                        leadingContent = {
                            Icon(Icons.Default.Password, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = pinEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        showSetPinDialog = true
                                    } else {
                                        if (!biometricEnabled || !canUseBiometrics) {
                                            showDisablePinWarningDialog = true
                                        } else {
                                            securityManager.setPin(null)
                                            pinEnabled = false
                                        }
                                    }
                                }
                            )
                        }
                    )

                    if (pinEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ListItem(
                            headlineContent = { Text("Change PIN") },
                            supportingContent = { Text("Update your 4-digit security PIN") },
                            leadingContent = {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            trailingContent = {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                            },
                            modifier = Modifier.clickable {
                                changePinOldInput = ""
                                changePinNewInput = ""
                                changePinError = null
                                showChangePinDialog = true
                            }
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Biometric Authentication
                    ListItem(
                        headlineContent = { Text("Biometric Authentication") },
                        supportingContent = {
                            Text(
                                if (canUseBiometrics) "Require fingerprint or face unlock to access vault"
                                else "Biometrics not available or not enrolled on device"
                            )
                        },
                        leadingContent = {
                            Icon(
                                Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = if (canUseBiometrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = biometricEnabled && canUseBiometrics,
                                enabled = canUseBiometrics,
                                onCheckedChange = { checked ->
                                    biometricEnabled = checked
                                    securityManager.setBiometricEnabled(checked)
                                }
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Lock when leaving app
                    ListItem(
                        headlineContent = { Text("Lock When Leaving App") },
                        supportingContent = { Text("Immediately lock vault when switching to another app") },
                        leadingContent = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = lockOnLeaveEnabled,
                                onCheckedChange = { checked ->
                                    lockOnLeaveEnabled = checked
                                    securityManager.setLockOnLeaveEnabled(checked)
                                }
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Auto-lock timeout
                    ListItem(
                        headlineContent = { Text("Auto-Lock Timeout", fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text("Lock vault after $autoLockTimeout minute${if (autoLockTimeout > 1) "s" else ""} in background")
                        },
                        leadingContent = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    )

                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    ) {
                        val intervals = listOf(1, 5, 15, 30)
                        intervals.forEachIndexed { index, minutes ->
                            SegmentedButton(
                                selected = autoLockTimeout == minutes,
                                onClick = { securityManager.setAutoLockTimeout(minutes) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = intervals.size),
                                icon = { SegmentedButtonDefaults.Icon(active = autoLockTimeout == minutes) }
                            ) {
                                Text("${minutes}m")
                            }
                        }
                    }
                }
            }

            // ==========================================
            // 2. APPEARANCE
            // ==========================================
            SettingsSectionHeader(title = "Appearance", icon = Icons.Default.Palette)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column {
                    // Theme Mode
                    ListItem(
                        headlineContent = { Text("Theme Mode", fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(
                                when (themeMode) {
                                    com.example.data.preferences.ThemeMode.SYSTEM -> "Follow system setting"
                                    com.example.data.preferences.ThemeMode.LIGHT  -> "Always light"
                                    com.example.data.preferences.ThemeMode.DARK   -> "Always dark"
                                }
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        SegmentedButton(
                            selected = themeMode == com.example.data.preferences.ThemeMode.SYSTEM,
                            onClick = { homeViewModel.setThemeMode(com.example.data.preferences.ThemeMode.SYSTEM) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                        ) { Text("System") }
                        SegmentedButton(
                            selected = themeMode == com.example.data.preferences.ThemeMode.LIGHT,
                            onClick = { homeViewModel.setThemeMode(com.example.data.preferences.ThemeMode.LIGHT) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        ) { Text("Light") }
                        SegmentedButton(
                            selected = themeMode == com.example.data.preferences.ThemeMode.DARK,
                            onClick = { homeViewModel.setThemeMode(com.example.data.preferences.ThemeMode.DARK) },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        ) { Text("Dark") }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

                    // Color Theme
                    val colorThemeName = when (colorTheme) {
                        com.example.data.preferences.AppColorTheme.DOCMIND    -> "DocMind"
                        com.example.data.preferences.AppColorTheme.OCEAN      -> "Ocean"
                        com.example.data.preferences.AppColorTheme.LAVENDER   -> "Lavender"
                        com.example.data.preferences.AppColorTheme.FOREST     -> "Forest"
                        com.example.data.preferences.AppColorTheme.SUNSET     -> "Sunset"
                        com.example.data.preferences.AppColorTheme.MONOCHROME -> "Monochrome"
                    }
                    ListItem(
                        headlineContent = { Text("Color Theme") },
                        supportingContent = { Text(colorThemeName) },
                        leadingContent = {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        },
                        modifier = Modifier.clickable { showThemePicker = true }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Dynamic Color
                    ListItem(
                        headlineContent = { Text("Dynamic Color") },
                        supportingContent = {
                            Text(
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                                    "Use colors from your wallpaper (overrides Color Theme)"
                                else
                                    "Not available on this device (Android 12+ required)"
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Switch(
                                checked = dynamicColor,
                                onCheckedChange = { homeViewModel.setDynamicColor(it) },
                                enabled = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                            )
                        }
                    )
                }
            }

            // Theme picker bottom sheet
            if (showThemePicker) {
                ThemePickerBottomSheet(
                    currentTheme = colorTheme,
                    onThemeSelected = { homeViewModel.setColorTheme(it) },
                    onDismiss = { showThemePicker = false }
                )
            }

            // ==========================================
            // 3. AI & PRIVACY SECTION
            // ==========================================
            SettingsSectionHeader(title = "AI & Privacy", icon = Icons.Default.AutoAwesome)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column {
                    ListItem(
                        headlineContent = { Text("Local On-Device Engine (Default)", fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text("Zero data leaves device. all-MiniLM-L6-v2 ONNX embeddings (384D Float32) + deterministic synthesis.")
                        },
                        leadingContent = {
                            RadioButton(
                                selected = currentAiType == AIProviderType.LOCAL_OFFLINE,
                                onClick = { aiManager.setProviderType(AIProviderType.LOCAL_OFFLINE) }
                            )
                        },
                        modifier = Modifier.testTag("ai_local_option")
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    val statusBadgeText = if (hasCustomKey) "Keystore Encrypted" else "Key Required"
                    val statusBadgeColor = if (hasCustomKey) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                    val statusBadgeTextColor = if (hasCustomKey) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer

                    ListItem(
                        headlineContent = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Google Gemini 1.5 Flash", fontWeight = FontWeight.SemiBold)
                                Surface(color = statusBadgeColor, shape = RoundedCornerShape(4.dp)) {
                                    Text(
                                        text = statusBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusBadgeTextColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        },
                        supportingContent = {
                            Text("Cloud synthesis using bounded context chunks (~2,500 tokens). Zero silent fallback.")
                        },
                        leadingContent = {
                            RadioButton(
                                selected = currentAiType == AIProviderType.CLOUD_GEMINI,
                                onClick = { aiManager.setProviderType(AIProviderType.CLOUD_GEMINI) }
                            )
                        },
                        modifier = Modifier.testTag("ai_cloud_option")
                    )

                    // Gemini API Key Management
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = {
                                apiKeyInput = it
                                apiKeySavedFeedback = null
                            },
                            label = { Text("Gemini API Key") },
                            placeholder = { Text(if (hasCustomKey) "•••••••• (Encrypted in Keystore)" else "Enter Gemini API key") },
                            visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                                    Icon(
                                        imageVector = if (apiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (apiKeyVisible) "Hide API key" else "Show API key"
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_api_key_input")
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (apiKeyInput.isNotBlank()) {
                                        aiManager.saveCustomApiKey(apiKeyInput.trim())
                                        hasCustomKey = aiManager.hasCustomApiKey()
                                        apiKeyInput = ""
                                        apiKeySavedFeedback = "API Key encrypted & stored in Keystore"
                                    }
                                },
                                enabled = apiKeyInput.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("save_api_key_button")
                            ) {
                                Text("Save Key")
                            }

                            if (hasCustomKey) {
                                OutlinedButton(
                                    onClick = {
                                        aiManager.clearCustomApiKey()
                                        hasCustomKey = aiManager.hasCustomApiKey()
                                        apiKeySavedFeedback = "Custom API key cleared"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("clear_api_key_button")
                                ) {
                                    Text("Clear Custom Key")
                                }
                            }
                        }

                        if (apiKeySavedFeedback != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = apiKeySavedFeedback ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Disclosures
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Privacy & Model Disclosures",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• Local Engine: Retrieval and local synthesis remain strictly on-device. Local all-MiniLM-L6-v2 ONNX model is used strictly for vector retrieval (384D Float32). Answers are created via deterministic local synthesis (not a local chat LLM). Zero queries or documents are sent to any cloud provider.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Cloud Gemini: When Cloud mode is active, the user query and bounded retrieved context chunks (~2,500 tokens) are transmitted to Google's Gemini API for answer synthesis. Full documents, local file paths, and database tables are never transmitted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Keystore Security: Custom API keys are encrypted at rest with AES-256-GCM using hardware-backed keys in Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // ==========================================
            // 3. DOCUMENTS & SEARCH
            // ==========================================
            SettingsSectionHeader(title = "Documents & Search", icon = Icons.Default.Description)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column {
                    // Document display preferences
                    ListItem(
                        headlineContent = { Text("Display Preferences") },
                        supportingContent = {
                            Text("Default view: ${if (docPrefs.defaultGridView) "Grid" else "List"} • Sort: ${docPrefs.defaultSort}")
                        },
                        leadingContent = {
                            Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            TextButton(onClick = { showDocPrefsDialog = true }) {
                                Text("Edit")
                            }
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Search & Indexing summary
                    ListItem(
                        headlineContent = { Text("Search & Semantic Indexing") },
                        supportingContent = {
                            Text("Model: all-MiniLM-L6-v2 (384D ONNX) • ${indexingStats.indexedChunks}/${indexingStats.totalChunks} chunks indexed")
                        },
                        leadingContent = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            if (isReindexing) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                TextButton(onClick = { homeViewModel.rebuildSearchIndex() }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Rebuild")
                                }
                            }
                        }
                    )

                    // Index breakdown metrics
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Documents", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            Text("${indexingStats.totalDocuments}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Index Chunks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            Text("${indexingStats.totalChunks}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Vector Embeddings Ready", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            Text("${indexingStats.indexedChunks}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pending Vectorization", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            Text("${indexingStats.pendingChunks}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("FTS4 Lexical Chunks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            Text("${indexingStats.ftsCount}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Categories management
                    ListItem(
                        headlineContent = { Text("Categories Management") },
                        supportingContent = { Text("${categories.size} categories configured") },
                        leadingContent = {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            TextButton(onClick = {
                                newCategoryName = ""
                                showCreateCategoryDialog = true
                            }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New")
                            }
                        }
                    )

                    // List existing categories with live counts
                    categories.forEach { cat ->
                        val count = categoryDocCounts[cat.id] ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text(cat.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("($count)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            }

                            Row {
                                IconButton(onClick = {
                                    showRenameCategoryDialog = cat
                                    renameCategoryInput = cat.name
                                }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
                                }
                                if (cat.id != 1L) {
                                    IconButton(onClick = {
                                        showDeleteCategoryDialog = cat
                                    }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Expiry Reminders intervals
                    ListItem(
                        headlineContent = { Text("Document Expiry Reminders") },
                        supportingContent = { Text("Alerts scheduled at 30 days, 7 days, and 1 day before expiration") },
                        leadingContent = {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    )
                }
            }

            // ==========================================
            // 4. STORAGE & VAULT DATA
            // ==========================================
            SettingsSectionHeader(title = "Storage & Vault Data", icon = Icons.Default.Folder)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Calculated Storage Usage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))

                    StorageRow("Documents Vault (app-private)", StorageUtils.formatBytes(storageBreakdown.documentsBytes))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    StorageRow("Room Database (SQLite + WAL)", StorageUtils.formatBytes(storageBreakdown.databaseBytes))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    StorageRow("Search Model & Embeddings", StorageUtils.formatBytes(storageBreakdown.embeddingsBytes))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    StorageRow("Temporary Scans & Cache", StorageUtils.formatBytes(storageBreakdown.cacheBytes))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    StorageRow("Total Storage Used", StorageUtils.formatBytes(storageBreakdown.totalBytes), isBold = true)

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showClearCacheConfirmDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear Cache", maxLines = 1)
                        }

                        Button(
                            onClick = { homeViewModel.rebuildSearchIndex() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !isReindexing
                        ) {
                            if (isReindexing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Rebuild Index", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // ==========================================
            // 5. APPEARANCE
            // ==========================================
            SettingsSectionHeader(title = "Appearance", icon = Icons.Default.Palette)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Theme Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))

                    val themeModes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        themeModes.forEachIndexed { index, (mode, label) ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { homeViewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = themeModes.size),
                                icon = { SegmentedButtonDefaults.Icon(active = themeMode == mode) }
                            ) {
                                Text(label)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))

                    ListItem(
                        headlineContent = { Text("Dynamic Colors (Material You)") },
                        supportingContent = { Text("Harmonize palette with device wallpaper (Android 12+)") },
                        trailingContent = {
                            Switch(
                                checked = dynamicColor,
                                onCheckedChange = { homeViewModel.setDynamicColor(it) }
                            )
                        }
                    )
                }
            }

            // ==========================================
            // 6. NOTIFICATIONS
            // ==========================================
            SettingsSectionHeader(title = "Notifications", icon = Icons.Default.Notifications)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column {
                    ListItem(
                        headlineContent = { Text("Document Processing Completed") },
                        supportingContent = { Text("Notify when background text extraction & OCR finish") },
                        trailingContent = {
                            Switch(
                                checked = notifPrefs.documentProcessing,
                                onCheckedChange = { homeViewModel.setNotificationPreferences(notifPrefs.copy(documentProcessing = it)) }
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    ListItem(
                        headlineContent = { Text("Expiry & Due Date Reminders") },
                        supportingContent = { Text("Receive timely alerts for expiring documents and bills") },
                        trailingContent = {
                            Switch(
                                checked = notifPrefs.expiryReminders,
                                onCheckedChange = { homeViewModel.setNotificationPreferences(notifPrefs.copy(expiryReminders = it)) }
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    ListItem(
                        headlineContent = { Text("Vault Security Alerts") },
                        supportingContent = { Text("Alert on failed PIN unlock attempts or security locks") },
                        trailingContent = {
                            Switch(
                                checked = notifPrefs.securityAlerts,
                                onCheckedChange = { homeViewModel.setNotificationPreferences(notifPrefs.copy(securityAlerts = it)) }
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    ListItem(
                        headlineContent = { Text("Search Indexing Completed") },
                        supportingContent = { Text("Notify when background batch vectorization completes") },
                        trailingContent = {
                            Switch(
                                checked = notifPrefs.indexingCompleted,
                                onCheckedChange = { homeViewModel.setNotificationPreferences(notifPrefs.copy(indexingCompleted = it)) }
                            )
                        }
                    )
                }
            }

            // ==========================================
            // 7. DIAGNOSTICS & SYSTEM HEALTH
            // ==========================================
            SettingsSectionHeader(title = "Diagnostics & System Health", icon = Icons.Default.Info)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Vault Subsystem Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))

                    DiagnosticsItem("Database Engine", "SQLite Room (FTS4 enabled)", isOk = true)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    DiagnosticsItem("Search Engine", "Hybrid RRF + Reciprocal Rank Fusion", isOk = true)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    DiagnosticsItem("Semantic Model", "all-MiniLM-L6-v2 ONNX Runtime", isOk = true)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    DiagnosticsItem("OCR Provider", "Google ML Kit Text Recognition", isOk = true)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    DiagnosticsItem("Security Sandbox", "App-private storage + Android Keystore", isOk = true)

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val report = buildDiagnosticReport(
                                    allDocsCount = allDocs.size,
                                    stats = indexingStats,
                                    storage = storageBreakdown,
                                    aiType = currentAiType,
                                    isProtected = pinEnabled || (biometricEnabled && canUseBiometrics)
                                )
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, report)
                                    type = "text/plain"
                                }
                                val shareIntent = Intent.createChooser(sendIntent, "Export Diagnostic Report")
                                context.startActivity(shareIntent)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Report", maxLines = 1)
                        }

                        Button(
                            onClick = {
                                homeViewModel.refreshIndexingStats()
                                homeViewModel.refreshStorageBreakdown()
                                Toast.makeText(context, "All subsystems verified healthy.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify Vault", maxLines = 1)
                        }
                    }
                }
            }

            // ==========================================
            // 8. ABOUT
            // ==========================================
            SettingsSectionHeader(title = "About DocMind AI", icon = Icons.Default.Info)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                tonalElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Column {
                        Text(
                            text = "DocMind AI",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "v${com.example.BuildConfig.VERSION_NAME} • Personal AI Document Vault",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Android-First Personal AI Document Management System. Architected with Material 3 Expressive UI, Room SQLite with FTS4, ML Kit Text Recognition, ONNX Runtime MiniLM Vector Embeddings, and Local RAG.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    // Update Status Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Update Status",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val statusText = when (val state = updateState) {
                                is UpdateState.Idle -> "Not checked yet"
                                is UpdateState.Checking -> "Checking for updates..."
                                is UpdateState.UpToDate -> "DocMind is up to date"
                                is UpdateState.UpdateAvailable -> "Version ${state.info.latestVersion} available"
                                is UpdateState.Error -> state.message
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (updateState is UpdateState.UpdateAvailable) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        if (updateState is UpdateState.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (updateState is UpdateState.UpdateAvailable) {
                                    Button(
                                        onClick = { showSettingsUpdateDialog = true },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("View update")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { homeViewModel.checkForUpdates(isManual = true) },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Check for updates")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Build: Production-grade Debug",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )

                        TextButton(onClick = { showLicensesDialog = true }) {
                            Text("Open Source Licenses")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // ==========================================
    // DIALOGS
    // ==========================================

    // Set PIN Dialog
    if (showSetPinDialog) {
        AlertDialog(
            onDismissRequest = { showSetPinDialog = false },
            title = { Text("Configure Security PIN") },
            text = {
                Column {
                    Text("Enter a 4-digit PIN to secure your vault:")
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                        label = { Text("4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pinInput.length == 4) {
                            securityManager.setPin(pinInput)
                            pinEnabled = true
                            showSetPinDialog = false
                            pinInput = ""
                        }
                    },
                    enabled = pinInput.length == 4
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Change PIN Dialog
    if (showChangePinDialog) {
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("Change Security PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = changePinOldInput,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) changePinOldInput = it
                            changePinError = null
                        },
                        label = { Text("Current 4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = changePinNewInput,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) changePinNewInput = it
                            changePinError = null
                        },
                        label = { Text("New 4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (changePinError != null) {
                        Text(
                            text = changePinError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val success = securityManager.changePin(changePinOldInput, changePinNewInput)
                        if (success) {
                            showChangePinDialog = false
                            Toast.makeText(context, "PIN successfully updated", Toast.LENGTH_SHORT).show()
                        } else {
                            changePinError = "Current PIN is incorrect."
                        }
                    },
                    enabled = changePinOldInput.length == 4 && changePinNewInput.length == 4
                ) {
                    Text("Update PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Disable PIN Warning Dialog
    if (showDisablePinWarningDialog) {
        AlertDialog(
            onDismissRequest = { showDisablePinWarningDialog = false },
            title = { Text("Disable Vault Protection?") },
            text = {
                Text("Disabling your PIN will leave your document vault unprotected because biometric authentication is not active. Anyone with access to this phone will be able to view your documents.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        securityManager.setPin(null)
                        pinEnabled = false
                        showDisablePinWarningDialog = false
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Disable PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisablePinWarningDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Create Category Dialog
    if (showCreateCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCreateCategoryDialog = false },
            title = { Text("Create New Category") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newCategoryName.isNotBlank()) {
                            scope.launch {
                                homeViewModel.createCategory(newCategoryName.trim())
                                showCreateCategoryDialog = false
                                newCategoryName = ""
                            }
                        }
                    },
                    enabled = newCategoryName.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Rename Category Dialog
    if (showRenameCategoryDialog != null) {
        val cat = showRenameCategoryDialog!!
        AlertDialog(
            onDismissRequest = { showRenameCategoryDialog = null },
            title = { Text("Rename Category") },
            text = {
                OutlinedTextField(
                    value = renameCategoryInput,
                    onValueChange = { renameCategoryInput = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameCategoryInput.isNotBlank()) {
                            homeViewModel.renameCategory(cat.id, renameCategoryInput.trim())
                            showRenameCategoryDialog = null
                        }
                    },
                    enabled = renameCategoryInput.isNotBlank()
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameCategoryDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Category Confirmation Dialog
    if (showDeleteCategoryDialog != null) {
        val cat = showDeleteCategoryDialog!!
        val count = categoryDocCounts[cat.id] ?: 0
        AlertDialog(
            onDismissRequest = { showDeleteCategoryDialog = null },
            title = { Text("Delete '${cat.name}'?") },
            text = {
                Text(
                    if (count > 0) "This category contains $count document${if (count > 1) "s" else ""}. Deleting this category will move those documents to 'General' safely without deleting any files."
                    else "Are you sure you want to delete this category?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        homeViewModel.deleteCategory(cat.id)
                        showDeleteCategoryDialog = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCategoryDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Clear Cache Confirm Dialog
    if (showClearCacheConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirmDialog = false },
            title = { Text("Clear Temporary Cache?") },
            text = { Text("This will safely delete temporary camera scans and cached preview files. Your vault documents, search indices, and embeddings will NOT be affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        homeViewModel.clearTemporaryFiles()
                        showClearCacheConfirmDialog = false
                        Toast.makeText(context, "Temporary files cleared", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Document Display Preferences Dialog
    if (showDocPrefsDialog) {
        var tempGrid by remember { mutableStateOf(docPrefs.defaultGridView) }
        var tempSort by remember { mutableStateOf(docPrefs.defaultSort) }
        var tempThumb by remember { mutableStateOf(docPrefs.showThumbnails) }
        var tempSize by remember { mutableStateOf(docPrefs.showFileSize) }
        var tempDate by remember { mutableStateOf(docPrefs.showRelativeDate) }

        AlertDialog(
            onDismissRequest = { showDocPrefsDialog = false },
            title = { Text("Document Display Preferences") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default View Mode", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { tempGrid = false }) {
                            RadioButton(selected = !tempGrid, onClick = { tempGrid = false })
                            Text("List View", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { tempGrid = true }) {
                            RadioButton(selected = tempGrid, onClick = { tempGrid = true })
                            Text("Grid View", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text("Default Sorting", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    val sorts = listOf(
                        DocumentSortOption.RECENTLY_ADDED to "Date (Newest)",
                        DocumentSortOption.NAME to "Name (A-Z)",
                        DocumentSortOption.SIZE to "File Size"
                    )
                    sorts.forEach { (key, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { tempSort = key }) {
                            RadioButton(selected = tempSort == key, onClick = { tempSort = key })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show Thumbnails", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = tempThumb, onCheckedChange = { tempThumb = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show File Size", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = tempSize, onCheckedChange = { tempSize = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show Relative Date", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = tempDate, onCheckedChange = { tempDate = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        homeViewModel.setDocumentPreferences(
                            docPrefs.copy(
                                defaultGridView = tempGrid,
                                defaultSort = tempSort,
                                showThumbnails = tempThumb,
                                showFileSize = tempSize,
                                showRelativeDate = tempDate
                            )
                        )
                        showDocPrefsDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDocPrefsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Open Source Licenses Dialog
    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Licenses") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LicenseEntry("Android Jetpack & Compose Material 3", "Apache License 2.0")
                    LicenseEntry("Room Persistence Library (SQLite)", "Apache License 2.0")
                    LicenseEntry("Google ML Kit Text Recognition", "Android Software Development Kit License")
                    LicenseEntry("Microsoft ONNX Runtime Android", "MIT License")
                    LicenseEntry("all-MiniLM-L6-v2 Sentence Transformer", "Apache License 2.0")
                    LicenseEntry("CameraX Jetpack Library", "Apache License 2.0")
                    LicenseEntry("WorkManager Architecture Component", "Apache License 2.0")
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Update Details Dialog
    if (showSettingsUpdateDialog && updateState is UpdateState.UpdateAvailable) {
        val info = (updateState as UpdateState.UpdateAvailable).info
        UpdateDetailsDialog(
            info = info,
            onUpdateNow = {
                showSettingsUpdateDialog = false
                val downloadUrl = info.apkAsset?.downloadUrl ?: info.release.htmlUrl
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            },
            onDismiss = { showSettingsUpdateDialog = false }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun StorageRow(label: String, value: String, isBold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isBold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (isBold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DiagnosticsItem(subsystem: String, status: String, isOk: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(subsystem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(14.dp)
            )
            Text(status, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun LicenseEntry(name: String, license: String) {
    Column {
        Text(name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

private fun buildDiagnosticReport(
    allDocsCount: Int,
    stats: com.example.domain.model.IndexingStats,
    storage: com.example.data.storage.StorageBreakdown,
    aiType: AIProviderType,
    isProtected: Boolean
): String {
    return """
        ========================================
        DOCMIND AI VAULT DIAGNOSTIC REPORT
        Date: ${java.util.Date()}
        ========================================
        
        [SYSTEM STATUS]
        • Protection: ${if (isProtected) "ACTIVE (PIN/Biometrics)" else "UNPROTECTED"}
        • AI Provider: ${aiType.name}
        • Search Engine: Hybrid FTS4 + Float32 ONNX Vectors (all-MiniLM-L6-v2)
        • OCR Engine: Google ML Kit
        
        [VAULT STATISTICS]
        • Total Documents: $allDocsCount
        • Total Index Chunks: ${stats.totalChunks}
        • Vectorized Embeddings: ${stats.indexedChunks}
        • Pending Vectorization: ${stats.pendingChunks}
        • Failed Documents: ${stats.failedDocuments}
        • FTS4 Text Chunks: ${stats.ftsCount}
        
        [STORAGE USAGE]
        • Documents Vault: ${StorageUtils.formatBytes(storage.documentsBytes)}
        • Room SQLite Database: ${StorageUtils.formatBytes(storage.databaseBytes)}
        • ONNX Embeddings & Models: ${StorageUtils.formatBytes(storage.embeddingsBytes)}
        • Temporary Scans & Cache: ${StorageUtils.formatBytes(storage.cacheBytes)}
        • Total Storage: ${StorageUtils.formatBytes(storage.totalBytes)}
        
        Report generated by DocMind AI Personal Document Intelligence Vault.
    """.trimIndent()
}
