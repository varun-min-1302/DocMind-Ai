package com.example.presentation.home

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ingestion.DocumentFileUtils
import com.example.data.ingestion.DocumentSource
import com.example.data.update.UpdateState
import com.example.domain.model.AttentionActionType
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.presentation.components.CategoryIcon
import com.example.presentation.components.DocumentActionBottomSheet
import com.example.presentation.components.DocumentThumbnailView
import com.example.presentation.components.FileInfoBottomSheet
import com.example.presentation.components.ProcessingIndicator
import com.example.presentation.components.UpdateBanner
import com.example.presentation.components.UpdateDetailsDialog
import com.example.presentation.home.components.EmptyVaultIllustration
import com.example.ui.theme.SwissArchival
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeIndexFilter(val label: String) {
    ALL("All"),
    PDF("PDFs"),
    NOTES("Notes"),
    IMAGES("Images"),
    OTHERS("Others")
}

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
    onNavigateToCategories: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allDocs by viewModel.allDocuments.collectAsState()
    val recentDocs by viewModel.recentDocuments.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val categoryDocCounts by viewModel.categoryDocCounts.collectAsState()
    val expiringDocs by viewModel.expiringDocuments.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val processingStatus by viewModel.processingStatus.collectAsState()
    val attentionItems by viewModel.attentionItems.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val isUpdateBannerVisible by viewModel.isUpdateBannerVisible.collectAsState()

    var showAddBottomSheet by remember { mutableStateOf(false) }
    var selectedTargetCategory by remember { mutableStateOf<CategoryItem?>(null) }
    var showUpdateDetailsDialog by remember { mutableStateOf(false) }
    var contextualDoc by remember { mutableStateOf<DocumentItem?>(null) }
    var showFileInfoSheet by remember { mutableStateOf(false) }
    var docForFileInfo by remember { mutableStateOf<DocumentItem?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showMoveCategoryDialog by remember { mutableStateOf(false) }
    var selectedTypeFilter by remember { mutableStateOf(HomeIndexFilter.ALL) }
    val duplicatePrompt by viewModel.duplicatePromptState.collectAsState()

    val sheetState = rememberModalBottomSheetState()
    val actionSheetState = rememberModalBottomSheetState()
    val context = LocalContext.current
    val swiss = SwissArchival.palette

    val expiringCount = remember(expiringDocs) { expiringDocs.count { it.isExpiringSoon || it.isExpired } }

    // Computed real counts for document types from Room stream
    val pdfCount = remember(allDocs) { allDocs.count { it.mimeType.contains("pdf", ignoreCase = true) } }
    val notesCount = remember(allDocs) {
        allDocs.count {
            it.mimeType.contains("text", ignoreCase = true) ||
                    it.mimeType.contains("markdown", ignoreCase = true) ||
                    it.name.endsWith(".txt", ignoreCase = true) ||
                    it.name.endsWith(".md", ignoreCase = true)
        }
    }
    val imagesCount = remember(allDocs) { allDocs.count { it.mimeType.startsWith("image/", ignoreCase = true) } }
    val othersCount = remember(allDocs) {
        allDocs.count {
            !it.mimeType.contains("pdf", ignoreCase = true) &&
                    !it.mimeType.contains("text", ignoreCase = true) &&
                    !it.mimeType.contains("markdown", ignoreCase = true) &&
                    !it.mimeType.startsWith("image/", ignoreCase = true)
        }
    }

    val filteredIndexDocs = remember(recentDocs, allDocs, selectedTypeFilter) {
        val source = if (selectedTypeFilter == HomeIndexFilter.ALL) recentDocs else allDocs
        when (selectedTypeFilter) {
            HomeIndexFilter.ALL -> source
            HomeIndexFilter.PDF -> source.filter { it.mimeType.contains("pdf", ignoreCase = true) }
            HomeIndexFilter.NOTES -> source.filter {
                it.mimeType.contains("text", ignoreCase = true) ||
                        it.mimeType.contains("markdown", ignoreCase = true) ||
                        it.name.endsWith(".txt", ignoreCase = true) ||
                        it.name.endsWith(".md", ignoreCase = true)
            }
            HomeIndexFilter.IMAGES -> source.filter { it.mimeType.startsWith("image/", ignoreCase = true) }
            HomeIndexFilter.OTHERS -> source.filter {
                !it.mimeType.contains("pdf", ignoreCase = true) &&
                        !it.mimeType.contains("text", ignoreCase = true) &&
                        !it.mimeType.contains("markdown", ignoreCase = true) &&
                        !it.mimeType.startsWith("image/", ignoreCase = true)
            }
        }
    }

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
            viewModel.processMultipleDocuments(sources, targetCategoryId = selectedTargetCategory?.id) { createdIds ->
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
            viewModel.processMultipleDocuments(sources, targetCategoryId = selectedTargetCategory?.id) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(swiss.canvas)
            .testTag("home_screen")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 118.dp)
        ) {
            // ─── 1. MINIMAL SWISS EDITORIAL HEADER ────────────────────────────────
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(swiss.paper)
                                .border(SwissArchival.HairlineWidth, swiss.hairline, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            val markInk = swiss.ink
                            val markAccent = swiss.accent
                            Canvas(modifier = Modifier.size(20.dp)) {
                                val s = size.minDimension / 120f
                                val ox = (size.width - 120f * s) / 2f
                                val oy = (size.height - 120f * s) / 2f
                                val dPath = Path().apply {
                                    fillType = PathFillType.EvenOdd
                                    // Centered from x:28..96 (cx=62->60 => dx=-2), y:24..96
                                    val dx = -2f
                                    moveTo(ox + (28f + dx) * s, oy + 24f * s)
                                    lineTo(ox + (60f + dx) * s, oy + 24f * s)
                                    cubicTo(
                                        ox + (83f + dx) * s, oy + 24f * s,
                                        ox + (96f + dx) * s, oy + 38f * s,
                                        ox + (96f + dx) * s, oy + 60f * s
                                    )
                                    cubicTo(
                                        ox + (96f + dx) * s, oy + 82f * s,
                                        ox + (83f + dx) * s, oy + 96f * s,
                                        ox + (60f + dx) * s, oy + 96f * s
                                    )
                                    lineTo(ox + (28f + dx) * s, oy + 96f * s)
                                    close()

                                    moveTo(ox + (46f + dx) * s, oy + 40f * s)
                                    lineTo(ox + (46f + dx) * s, oy + 80f * s)
                                    lineTo(ox + (59f + dx) * s, oy + 80f * s)
                                    cubicTo(
                                        ox + (72f + dx) * s, oy + 80f * s,
                                        ox + (78f + dx) * s, oy + 72f * s,
                                        ox + (78f + dx) * s, oy + 60f * s
                                    )
                                    cubicTo(
                                        ox + (78f + dx) * s, oy + 48f * s,
                                        ox + (72f + dx) * s, oy + 40f * s,
                                        ox + (59f + dx) * s, oy + 40f * s
                                    )
                                    close()
                                }
                                drawPath(path = dPath, color = markInk)
                                drawCircle(
                                    color = markAccent,
                                    radius = 8.5f * s,
                                    center = Offset(ox + 60f * s, oy + 60f * s)
                                )
                                drawRoundRect(
                                    color = markAccent,
                                    topLeft = Offset(ox + 26f * s, oy + 24f * s),
                                    size = Size(18f * s, 10f * s),
                                    cornerRadius = CornerRadius(2f * s, 2f * s)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "DocMind",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.8).sp,
                                color = swiss.ink
                            )
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Live Vault Status Pill
                        Surface(
                            shape = SwissArchival.PillShape,
                            color = swiss.paper,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                        ) {
                            Text(
                                text = if (isProcessing) {
                                    "INDEXING..."
                                } else {
                                    "${allDocs.size} DOCS · READY"
                                },
                                style = SwissArchival.monoLabel(
                                    color = if (isProcessing) swiss.accent else swiss.inkSecondary,
                                    fontSizeSp = 10f,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        // Alerts button
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(swiss.paper)
                                .border(SwissArchival.HairlineWidth, swiss.hairline, CircleShape)
                                .clickable { onNavigateToExpiring() }
                                .testTag("expiring_alerts_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Expiring document notifications",
                                tint = swiss.ink,
                                modifier = Modifier.size(18.dp)
                            )
                            if (attentionItems.isNotEmpty() || expiringCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-5).dp, y = 5.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(swiss.accent)
                                )
                            }
                        }

                        // Security & Settings button
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(swiss.paper)
                                .border(SwissArchival.HairlineWidth, swiss.hairline, CircleShape)
                                .clickable { onNavigateToSettings() }
                                .testTag("settings_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = "Security and settings",
                                tint = swiss.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Processing banner (when active)
            if (isProcessing) {
                item(key = "processing_indicator") {
                    Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                        ProcessingIndicator(statusText = processingStatus)
                    }
                }
            }

            // Update Banner (if available)
            if (isUpdateBannerVisible && updateState is UpdateState.UpdateAvailable) {
                val info = (updateState as UpdateState.UpdateAvailable).info
                item(key = "update_banner") {
                    Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                        UpdateBanner(
                            info = info,
                            onViewUpdate = { showUpdateDetailsDialog = true },
                            onDismiss = { viewModel.dismissUpdate(info.release.tagName) }
                        )
                    }
                }
            }

            // ─── 2. ACTIONABLE VAULT ATTENTION STRIP (REAL DATA ONLY) ───────────
            if (attentionItems.isNotEmpty() || expiringCount > 0) {
                val primaryAttention = attentionItems.firstOrNull()
                val headline = when {
                    primaryAttention != null -> primaryAttention.title
                    expiringCount == 1 -> "1 document expiring soon"
                    else -> "$expiringCount documents expiring soon"
                }
                item(key = "attention_strip") {
                    Surface(
                        onClick = {
                            when (primaryAttention?.actionType) {
                                AttentionActionType.NAVIGATE_EXPIRING, null -> onNavigateToExpiring()
                                AttentionActionType.NAVIGATE_SEARCH_INDEXING -> onNavigateToSettings()
                                AttentionActionType.NAVIGATE_DOCUMENT -> primaryAttention.targetId?.let(onNavigateToDocument) ?: onNavigateToExpiring()
                                AttentionActionType.RETRY_FAILED -> viewModel.rebuildSearchIndex()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        shape = SwissArchival.SmallCardShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(swiss.accent)
                                )
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = swiss.ink
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "REVIEW →",
                                style = SwissArchival.monoLabel(
                                    color = swiss.accent,
                                    fontSizeSp = 10.5f,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            // ─── 3. SEARCH & QUICK ACTIONS STRIP ──────────────────────────────────
            item(key = "search_and_actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { onNavigateToSearch(null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_search_card"),
                        shape = SwissArchival.PillShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search",
                                tint = swiss.inkMuted,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Search your documents",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = swiss.inkMuted
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onNavigateToSearch(null) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Filters",
                                    tint = swiss.inkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwissQuickActionPill(
                            label = "Add File",
                            icon = Icons.Default.Add,
                            isPrimary = true,
                            onClick = { showAddBottomSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_add")
                        )
                        SwissQuickActionPill(
                            label = "Scan",
                            icon = Icons.Default.CameraAlt,
                            isPrimary = false,
                            onClick = onNavigateToScanner,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_scan")
                        )
                        SwissQuickActionPill(
                            label = "Ask AI",
                            icon = Icons.Default.AutoAwesome,
                            isPrimary = false,
                            onClick = onNavigateToAssistant,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_ask_ai")
                        )
                    }
                }
            }

            // ─── 4. RECENT COVERS VISUAL SHELF (OR EMPTY VAULT) ──────────────────
            if (recentDocs.isEmpty()) {
                item(key = "recent_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        SwissSectionHeader(
                            title = "RECENT COVERS",
                            actionLabel = "All files ›",
                            onAction = onNavigateToDocuments
                        )
                        val dashedColor = swiss.hairline
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp)
                                .clip(SwissArchival.CardShape)
                                .background(swiss.paper)
                                .drawBehind {
                                    val stroke = Stroke(
                                        width = 1.2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                    )
                                    drawRoundRect(
                                        color = dashedColor,
                                        size = size,
                                        cornerRadius = CornerRadius(16.dp.toPx()),
                                        style = stroke
                                    )
                                }
                                .padding(vertical = 26.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                EmptyVaultIllustration()
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No documents yet",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = swiss.ink
                                    )
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Add or scan your first paper to build an offline, searchable archive.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = swiss.inkSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { showAddBottomSheet = true },
                                    shape = SwissArchival.PillShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = swiss.accent,
                                        contentColor = swiss.onAccent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("add_document_fab")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Add Document",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "recent_covers_header") {
                    SwissSectionHeader(
                        title = "RECENT COVERS",
                        actionLabel = "All files ›",
                        onAction = onNavigateToDocuments,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                item(key = "recent_covers_shelf") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentDocs.take(6), key = { "cover_${it.id}" }) { doc ->
                            SwissCoverCard(
                                document = doc,
                                onClick = { onNavigateToDocument(doc.id) }
                            )
                        }
                    }
                }
            }

            // ─── 5. TYPE & CATEGORY FILTER CHIPS ──────────────────────────────────
            item(key = "category_filter_chips") {
                Column(modifier = Modifier.padding(top = 18.dp)) {
                    SwissSectionHeader(
                        title = "COLLECTIONS",
                        actionLabel = "All folders ›",
                        onAction = onNavigateToCategories
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "filter_all") {
                            SwissCountChip(
                                label = "All ${allDocs.size}",
                                selected = selectedTypeFilter == HomeIndexFilter.ALL,
                                onClick = { selectedTypeFilter = HomeIndexFilter.ALL }
                            )
                        }
                        item(key = "filter_pdfs") {
                            SwissCountChip(
                                label = "PDFs $pdfCount",
                                selected = selectedTypeFilter == HomeIndexFilter.PDF,
                                onClick = { selectedTypeFilter = HomeIndexFilter.PDF }
                            )
                        }
                        item(key = "filter_notes") {
                            SwissCountChip(
                                label = "Notes $notesCount",
                                selected = selectedTypeFilter == HomeIndexFilter.NOTES,
                                onClick = { selectedTypeFilter = HomeIndexFilter.NOTES }
                            )
                        }
                        item(key = "filter_images") {
                            SwissCountChip(
                                label = "Images $imagesCount",
                                selected = selectedTypeFilter == HomeIndexFilter.IMAGES,
                                onClick = { selectedTypeFilter = HomeIndexFilter.IMAGES }
                            )
                        }
                        item(key = "filter_others") {
                            SwissCountChip(
                                label = "Others $othersCount",
                                selected = selectedTypeFilter == HomeIndexFilter.OTHERS,
                                onClick = { selectedTypeFilter = HomeIndexFilter.OTHERS }
                            )
                        }
                        items(categories, key = { "cat_chip_${it.id}" }) { category ->
                            val docCount = categoryDocCounts[category.id] ?: category.documentCount
                            SwissUserCategoryPill(
                                category = category,
                                count = docCount,
                                onClick = { onNavigateToCategory(category.id) }
                            )
                        }
                    }
                }
            }

            // ─── 6. VAULT INDEX PAPER CONTAINER ───────────────────────────────────
            if (filteredIndexDocs.isNotEmpty()) {
                item(key = "vault_index_header") {
                    SwissSectionHeader(
                        title = "VAULT INDEX",
                        actionLabel = if (selectedTypeFilter == HomeIndexFilter.ALL) "Sort: Recent" else "Show All",
                        onAction = {
                            if (selectedTypeFilter != HomeIndexFilter.ALL) {
                                selectedTypeFilter = HomeIndexFilter.ALL
                            } else {
                                onNavigateToDocuments()
                            }
                        },
                        modifier = Modifier.padding(top = 18.dp)
                    )
                }

                item(key = "vault_index_sheet") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        shape = SwissArchival.CardShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            filteredIndexDocs.forEachIndexed { index, doc ->
                                SwissVaultIndexRow(
                                    document = doc,
                                    onClick = { onNavigateToDocument(doc.id) },
                                    onFavoriteToggle = { viewModel.toggleFavorite(doc.id, doc.isFavorite) },
                                    onMoreClick = { contextualDoc = doc }
                                )
                                if (index < filteredIndexDocs.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.75.dp,
                                        color = swiss.hairlineSubtle,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tactile International Orange '+' orb when vault is populated
        if (recentDocs.isNotEmpty()) {
            Surface(
                onClick = { showAddBottomSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 88.dp)
                    .size(52.dp)
                    .testTag("add_document_fab"),
                shape = CircleShape,
                color = swiss.accent,
                contentColor = swiss.onAccent,
                shadowElevation = 6.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Document",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }

    // Modal BottomSheet for Document Ingestion
    if (showAddBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddBottomSheet = false },
            sheetState = sheetState,
            containerColor = swiss.paper,
            contentColor = swiss.ink,
            shape = SwissArchival.SheetShape,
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
                    fontWeight = FontWeight.Bold,
                    color = swiss.ink
                )
                Text(
                    text = "OCR text recognition and AI metadata will run automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = swiss.inkSecondary
                )

                if (categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "CATEGORY (OPTIONAL)",
                        style = SwissArchival.monoLabel(swiss.inkMuted, fontSizeSp = 10f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedTargetCategory == null,
                                onClick = { selectedTargetCategory = null },
                                label = { Text("Auto / Default") }
                            )
                        }
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedTargetCategory?.id == cat.id,
                                onClick = {
                                    selectedTargetCategory = if (selectedTargetCategory?.id == cat.id) null else cat
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                ListItem(
                    headlineContent = { Text("Scan with Camera", fontWeight = FontWeight.SemiBold, color = swiss.ink) },
                    supportingContent = { Text("Capture physical papers with instant OCR", color = swiss.inkSecondary) },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(swiss.accentSubtle)
                                .border(1.dp, swiss.accentBorder, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = swiss.accent)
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
                    headlineContent = { Text("Import Documents (PDF, Word, PPT...)", fontWeight = FontWeight.SemiBold, color = swiss.ink) },
                    supportingContent = { Text("Select one or multiple documents from storage", color = swiss.inkSecondary) },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(swiss.paperRecessed)
                                .border(1.dp, swiss.hairline, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = swiss.ink)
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
                    headlineContent = { Text("Import from Photos", fontWeight = FontWeight.SemiBold, color = swiss.ink) },
                    supportingContent = { Text("Select one or multiple photos from gallery", color = swiss.inkSecondary) },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(swiss.paperRecessed)
                                .border(1.dp, swiss.hairline, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = swiss.ink)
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

    // Contextual Document Actions Bottom Sheet
    if (contextualDoc != null) {
        DocumentActionBottomSheet(
            document = contextualDoc!!,
            onDismiss = { contextualDoc = null },
            sheetState = actionSheetState,
            onOpen = { target ->
                contextualDoc = null
                onNavigateToDocument(target.id)
            },
            onOpenWith = { target ->
                contextualDoc = null
                DocumentFileUtils.openWithDocumentFile(context, target.fileUri, target.mimeType, target.name)
            },
            onShare = { target ->
                contextualDoc = null
                DocumentFileUtils.shareDocumentFile(context, target.fileUri, target.mimeType, target.name)
            },
            onRename = { target ->
                renameInputText = target.name
                showRenameDialog = true
            },
            onMove = { _ ->
                showMoveCategoryDialog = true
            },
            onCopy = { target ->
                contextualDoc = null
                viewModel.copyDocument(target.id)
            },
            onToggleFavorite = { target ->
                contextualDoc = null
                viewModel.toggleFavorite(target.id, target.isFavorite)
            },
            onArchiveToggle = { target ->
                contextualDoc = null
                if (target.isArchived) {
                    viewModel.restoreDocument(target.id)
                } else {
                    viewModel.archiveDocument(target.id)
                }
            },
            onShowFileInfo = { target ->
                docForFileInfo = target
                showFileInfoSheet = true
            },
            onDelete = { _ ->
                showDeleteConfirmDialog = true
            }
        )
    }

    if (showFileInfoSheet && docForFileInfo != null) {
        FileInfoBottomSheet(
            document = docForFileInfo!!,
            onDismiss = {
                showFileInfoSheet = false
                docForFileInfo = null
            }
        )
    }

    if (showMoveCategoryDialog && contextualDoc != null) {
        val targetDoc = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showMoveCategoryDialog = false },
            containerColor = swiss.paper,
            title = { Text("Move to Category", color = swiss.ink) },
            text = {
                Column {
                    Text(
                        text = "Select a category for '${targetDoc.name}':",
                        style = MaterialTheme.typography.bodyMedium,
                        color = swiss.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    categories.forEach { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    showMoveCategoryDialog = false
                                    contextualDoc = null
                                    viewModel.updateDocumentCategory(targetDoc.id, category.id)
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = targetDoc.categoryId == category.id,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (targetDoc.categoryId == category.id) FontWeight.Bold else FontWeight.Normal,
                                color = swiss.ink
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRenameDialog && contextualDoc != null) {
        val targetDoc = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = swiss.paper,
            title = { Text("Rename Document", color = swiss.ink) },
            text = {
                OutlinedTextField(
                    value = renameInputText,
                    onValueChange = { renameInputText = it },
                    label = { Text("Document name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = renameInputText.trim()
                        if (trimmed.isNotBlank()) {
                            showRenameDialog = false
                            contextualDoc = null
                            viewModel.renameDocument(targetDoc.id, trimmed)
                        }
                    },
                    enabled = renameInputText.isNotBlank()
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirmDialog && contextualDoc != null) {
        val targetDoc = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = swiss.paper,
            title = { Text("Delete Document?", color = swiss.ink) },
            text = {
                Text(
                    "Are you sure you want to delete \"${targetDoc.name}\"? This action cannot be undone.",
                    color = swiss.inkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        contextualDoc = null
                        viewModel.deleteDocument(targetDoc.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = swiss.danger)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (duplicatePrompt != null) {
        val prompt = duplicatePrompt!!
        AlertDialog(
            onDismissRequest = { viewModel.dismissDuplicatePrompt() },
            containerColor = swiss.paper,
            title = { Text("Duplicate Document Detected", color = swiss.ink) },
            text = {
                Text(
                    "A document with this content already exists in your vault: \"${prompt.duplicateDoc.name}\". Keep both or cancel?",
                    color = swiss.inkSecondary
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmDuplicateImport() }) {
                    Text("Import Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDuplicatePrompt() }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SwissSectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = SwissArchival.monoLabel(
                color = swiss.inkMuted,
                fontSizeSp = 10.5f,
                fontWeight = FontWeight.SemiBold,
                letterSpacingSp = 1.0f
            )
        )
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = swiss.ink
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SwissQuickActionPill(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        shape = SwissArchival.SmallCardShape,
        color = if (isPrimary) swiss.ink else swiss.paper,
        border = if (isPrimary) null else BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isPrimary) swiss.canvas else swiss.accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPrimary) swiss.canvas else swiss.ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SwissCoverCard(
    document: DocumentItem,
    onClick: () -> Unit
) {
    val swiss = SwissArchival.palette
    val dateFormatter = remember { SimpleDateFormat("MMM dd", Locale.getDefault()) }
    val displayDate = remember(document.modifiedAt, document.createdAt) {
        val time = if (document.modifiedAt > 0) document.modifiedAt else document.createdAt
        if (time > 0) dateFormatter.format(Date(time)) else "Recent"
    }
    val typeTag = remember(document.mimeType, document.pageCount) {
        when {
            document.mimeType.contains("pdf", ignoreCase = true) ->
                if (document.pageCount > 0) "PDF ${document.pageCount}P" else "PDF"
            document.mimeType.startsWith("image/", ignoreCase = true) -> "IMG"
            else -> "DOC"
        }
    }

    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(SwissArchival.CoverShape)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier
                .width(108.dp)
                .height(142.dp),
            shape = SwissArchival.CoverShape,
            color = swiss.paper,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
            shadowElevation = 2.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            ) {
                DocumentThumbnailView(
                    fileUri = document.fileUri,
                    mimeType = document.mimeType,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(6.dp))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(swiss.badgeBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = typeTag,
                        style = SwissArchival.monoLabel(
                            color = swiss.badgeInk,
                            fontSizeSp = 8.5f,
                            fontWeight = FontWeight.Bold,
                            letterSpacingSp = 0.4f
                        )
                    )
                }
            }
        }

        Text(
            text = document.name,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = swiss.ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${document.formattedSize} · $displayDate",
            style = SwissArchival.monoLabel(
                color = swiss.inkMuted,
                fontSizeSp = 9.5f,
                letterSpacingSp = 0.1f
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SwissCountChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = SwissArchival.PillShape,
        color = if (selected) swiss.ink else swiss.paper,
        border = BorderStroke(
            SwissArchival.HairlineWidth,
            if (selected) swiss.ink else swiss.hairline
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                fontFeatureSettings = "tnum",
                color = if (selected) swiss.canvas else swiss.inkSecondary
            ),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun SwissUserCategoryPill(
    category: CategoryItem,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("category_card_${category.id}"),
        shape = SwissArchival.PillShape,
        color = swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CategoryIcon(
                iconName = category.iconName,
                modifier = Modifier.size(13.dp),
                tint = swiss.accent
            )
            Text(
                text = "${category.name} $count",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    fontFeatureSettings = "tnum",
                    color = swiss.ink
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SwissVaultIndexRow(
    document: DocumentItem,
    onClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onMoreClick: () -> Unit
) {
    val swiss = SwissArchival.palette
    val dateFormatter = remember { SimpleDateFormat("MMM dd", Locale.getDefault()) }
    val displayDate = remember(document.modifiedAt, document.createdAt) {
        val time = if (document.modifiedAt > 0) document.modifiedAt else document.createdAt
        if (time > 0) dateFormatter.format(Date(time)).uppercase(Locale.getDefault()) else "RECENT"
    }
    val typeCode = remember(document.mimeType) {
        when {
            document.mimeType.contains("pdf", ignoreCase = true) -> "PDF"
            document.mimeType.startsWith("image/", ignoreCase = true) -> "IMG"
            else -> "DOC"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 34.dp, height = 44.dp)
                .clip(SwissArchival.MiniCoverShape)
                .background(swiss.paperSubtle)
                .border(0.75.dp, swiss.hairline, SwissArchival.MiniCoverShape)
                .padding(2.dp)
        ) {
            DocumentThumbnailView(
                fileUri = document.fileUri,
                mimeType = document.mimeType,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(3.dp))
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = document.name,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = swiss.ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            val catPart = if (document.categoryName.isNotBlank() && document.categoryName != "Other") {
                " · ${document.categoryName.uppercase(Locale.getDefault())}"
            } else {
                ""
            }
            Text(
                text = "$typeCode · ${document.formattedSize}$catPart · $displayDate",
                style = SwissArchival.monoLabel(
                    color = swiss.inkMuted,
                    fontSizeSp = 10f,
                    letterSpacingSp = 0.2f
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onFavoriteToggle,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = if (document.isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                contentDescription = "Favorite",
                tint = if (document.isFavorite) swiss.accent else swiss.inkMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "More actions",
                tint = swiss.inkSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// ─── PRESERVED COMPATIBILITY HELPERS ──────────────────────────────────────────

@Composable
fun CategoryCard(
    category: CategoryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(108.dp)
            .height(82.dp)
            .testTag("category_card_${category.id}"),
        shape = SwissArchival.SmallCardShape,
        color = swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            CategoryIcon(
                iconName = category.iconName,
                modifier = Modifier.size(18.dp),
                tint = swiss.accent
            )
            Column {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = swiss.ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${category.documentCount} docs",
                    style = SwissArchival.monoLabel(swiss.inkMuted, fontSizeSp = 9.5f)
                )
            }
        }
    }
}
