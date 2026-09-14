package com.example.presentation.home

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import com.example.data.update.UpdateState
import com.example.presentation.components.UpdateBanner
import com.example.presentation.components.UpdateDetailsDialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import com.example.domain.model.AttentionActionType
import com.example.domain.model.AttentionIconType
import com.example.domain.model.AttentionItem
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ingestion.DocumentFileUtils
import com.example.data.ingestion.DocumentSource
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.presentation.components.CategoryIcon
import com.example.presentation.components.DocumentListItem
import com.example.presentation.components.EmptyState
import com.example.presentation.components.ProcessingIndicator
import com.example.presentation.viewer.shareDocumentFile
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToDocument: (Long) -> Unit,
    onNavigateToCategory: (Long) -> Unit,
    onNavigateToSearch: (String?) -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToExpiring: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAssistant: () -> Unit = {},
    onNavigateToDocuments: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allDocs by viewModel.allDocuments.collectAsState()
    val recentDocs by viewModel.recentDocuments.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val expiringDocs by viewModel.expiringDocuments.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val processingStatus by viewModel.processingStatus.collectAsState()
    val attentionItems by viewModel.attentionItems.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val isUpdateBannerVisible by viewModel.isUpdateBannerVisible.collectAsState()

    var showAddBottomSheet by remember { mutableStateOf(false) }
    var showUpdateDetailsDialog by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun openUpdateUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    // SAF Multi-Document Picker
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val sources = uris.map { uri ->
                val fileName = DocumentFileUtils.queryDisplayName(context, uri)
                val mimeType = DocumentFileUtils.resolveMimeType(context, uri, fileName)
                DocumentSource.PickedFile(uri, fileName, mimeType)
            }
            viewModel.processMultipleDocuments(sources) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    // Photo Multi-Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val sources = uris.mapIndexed { index, uri ->
                val base = DocumentFileUtils.queryDisplayName(context, uri)
                val fileName = if (base.startsWith("image", ignoreCase = true) || base.contains(".")) {
                    base
                } else {
                    "Scanned_Photo_${System.currentTimeMillis() % 10000}_$index.jpg"
                }
                val mimeType = DocumentFileUtils.resolveMimeType(context, uri, fileName)
                DocumentSource.GalleryImage(
                    uri = uri,
                    fileName = fileName,
                    mimeType = mimeType
                )
            }
            viewModel.processMultipleDocuments(sources) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    val expiringCount = expiringDocs.count { it.isExpiringSoon || it.isExpired }
    val favoritesCount = allDocs.count { it.isFavorite }

    Scaffold(
        modifier = modifier.testTag("home_screen"),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "DocMind",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onNavigateToExpiring,
                            modifier = Modifier.testTag("expiring_alerts_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (expiringCount > 0) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                                            Text(expiringCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Expiring document notifications"
                                )
                            }
                        }

                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Security and settings"
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddBottomSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Document") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("add_document_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            // Update Banner (shown when update is available and not dismissed)
            if (isUpdateBannerVisible && updateState is UpdateState.UpdateAvailable) {
                val info = (updateState as UpdateState.UpdateAvailable).info
                item(key = "update_banner") {
                    UpdateBanner(
                        info = info,
                        onViewUpdate = { showUpdateDetailsDialog = true },
                        onDismiss = { viewModel.dismissUpdate(info.release.tagName) }
                    )
                }
            }

            // 1. Search Bar Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onNavigateToSearch(null) }
                        .testTag("home_search_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Search your documents",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. Quick Actions: [ + Add ] [ Scan ] [ Ask AI ]
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeQuickActionButton(
                        icon = Icons.Default.Add,
                        label = "Add",
                        onClick = { showAddBottomSheet = true },
                        modifier = Modifier.weight(1f).testTag("quick_action_add")
                    )

                    HomeQuickActionButton(
                        icon = Icons.Default.CameraAlt,
                        label = "Scan",
                        onClick = onNavigateToScanner,
                        modifier = Modifier.weight(1f).testTag("quick_action_scan")
                    )

                    HomeQuickActionButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "Ask AI",
                        onClick = onNavigateToAssistant,
                        isPrimary = true,
                        modifier = Modifier.weight(1f).testTag("quick_action_ask_ai")
                    )
                }
            }

            // 2.5 Attention Needed (Real-data only: expiring, indexing, processing, failed)
            if (attentionItems.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Vault Attention",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        attentionItems.forEach { item ->
                            val containerColor = when (item.iconType) {
                                AttentionIconType.ERROR -> MaterialTheme.colorScheme.errorContainer
                                AttentionIconType.EXPIRY, AttentionIconType.WARNING -> MaterialTheme.colorScheme.tertiaryContainer
                                AttentionIconType.PENDING -> MaterialTheme.colorScheme.secondaryContainer
                            }
                            val contentColor = when (item.iconType) {
                                AttentionIconType.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                                AttentionIconType.EXPIRY, AttentionIconType.WARNING -> MaterialTheme.colorScheme.onTertiaryContainer
                                AttentionIconType.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
                            }
                            val icon = when (item.iconType) {
                                AttentionIconType.ERROR -> Icons.Default.ErrorOutline
                                AttentionIconType.EXPIRY -> Icons.Default.Schedule
                                AttentionIconType.WARNING -> Icons.Default.Warning
                                AttentionIconType.PENDING -> Icons.Default.HourglassTop
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = containerColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        when (item.actionType) {
                                            AttentionActionType.NAVIGATE_EXPIRING -> onNavigateToExpiring()
                                            AttentionActionType.NAVIGATE_SEARCH_INDEXING -> onNavigateToSettings()
                                            AttentionActionType.NAVIGATE_DOCUMENT -> item.targetId?.let(onNavigateToDocument)
                                            AttentionActionType.RETRY_FAILED -> viewModel.rebuildSearchIndex()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = contentColor
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = contentColor.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Recent Documents Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Documents",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onNavigateToDocuments) {
                        Text("View all (${allDocs.size})")
                    }
                }
            }

            // 4. Recent Documents list
            if (recentDocs.isEmpty()) {
                item {
                    EmptyState(
                        title = "No documents yet",
                        message = "Add your first document to start building your private document intelligence vault.",
                        actionButtonText = "Add Document",
                        onActionClick = { showAddBottomSheet = true }
                    )
                }
            } else {
                items(recentDocs, key = { it.id }) { document ->
                    DocumentListItem(
                        document = document,
                        onClick = { onNavigateToDocument(document.id) },
                        onFavoriteToggle = { viewModel.toggleFavorite(document.id, document.isFavorite) },
                        onShareClick = {
                            shareDocumentFile(context, document.fileUri, document.mimeType, document.name)
                        }
                    )
                }
            }

            // 5. Attention Section (Actionable states only)
            if (expiringCount > 0 || isProcessing) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Attention",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        if (isProcessing) {
                            ProcessingIndicator(statusText = processingStatus)
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (expiringCount > 0) {
                            Surface(
                                onClick = onNavigateToExpiring,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("attention_expiring_card"),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                tonalElevation = 1.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Documents Expiring Soon",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Text(
                                            text = "$expiringCount document(s) require action within 30 days",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "View expiring documents",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Categories Section
            if (categories.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Categories",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { onNavigateToCategory(-1L) }) {
                                Text("${categories.size} categories")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(categories) { category ->
                                CategoryCard(
                                    category = category,
                                    onClick = { onNavigateToCategory(category.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal BottomSheet for Document Ingestion
    if (showAddBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddBottomSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("add_document_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "Add Document to Vault",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "OCR text recognition and AI metadata will run automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                ListItem(
                    headlineContent = { Text("Scan with Camera", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Capture physical papers with instant OCR") },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAddBottomSheet = false
                            onNavigateToScanner()
                        }
                        .testTag("scan_camera_option")
                )

                ListItem(
                    headlineContent = { Text("Import Documents (PDF, Word, PPT...)", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Select one or multiple documents from storage") },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAddBottomSheet = false
                            docPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "application/vnd.ms-powerpoint",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-excel",
                                    "text/plain",
                                    "text/csv",
                                    "text/markdown",
                                    "text/html",
                                    "*/*"
                                )
                            )
                        }
                        .testTag("import_file_option")
                )

                ListItem(
                    headlineContent = { Text("Import from Photos", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Select one or multiple photos from gallery") },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAddBottomSheet = false
                            photoPickerLauncher.launch("image/*")
                        }
                        .testTag("import_photo_option")
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showUpdateDetailsDialog && updateState is UpdateState.UpdateAvailable) {
        val info = (updateState as UpdateState.UpdateAvailable).info
        UpdateDetailsDialog(
            info = info,
            onUpdateNow = {
                showUpdateDetailsDialog = false
                val downloadUrl = info.apkAsset?.downloadUrl ?: info.release.htmlUrl
                openUpdateUrl(downloadUrl)
            },
            onDismiss = {
                showUpdateDetailsDialog = false
                viewModel.dismissUpdate(info.release.tagName)
            }
        )
    }
}

@Composable
fun HomeQuickActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = if (isPrimary) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isPrimary) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isPrimary) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun VaultMetricTile(
    label: String,
    count: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    onClick: () -> Unit = {}
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CategoryCard(
    category: CategoryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(136.dp)
            .height(108.dp)
            .testTag("category_card_${category.id}"),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                CategoryIcon(
                    iconName = category.iconName,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Column {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${category.documentCount} docs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}
