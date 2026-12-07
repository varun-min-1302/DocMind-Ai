package com.example.presentation.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import com.example.data.ingestion.DocumentFileUtils
import com.example.domain.model.DocumentHealth
import com.example.domain.model.DocumentItem
import com.example.presentation.components.FileInfoBottomSheet
import com.example.ui.theme.SwissArchival
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentViewerScreen(
    viewModel: DocumentViewerViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDocument: (Long) -> Unit = {},
    onAskAiAboutDoc: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val doc = uiState.document
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var newTagInput by remember { mutableStateOf("") }
    val categories by viewModel.categories.collectAsState(initial = emptyList())
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showFileInfoSheet by remember { mutableStateOf(false) }

    val swiss = SwissArchival.palette
    val dateFormat = remember { SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(swiss.canvas)
            .testTag("document_viewer_screen")
    ) {
        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = swiss.accent)
            }
        } else if (doc == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Document not found", style = MaterialTheme.typography.titleMedium, color = swiss.ink)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onNavigateBack, shape = SwissArchival.PillShape) {
                    Text("Go Back")
                }
            }
        } else {
            val mimeLabel = when {
                doc.mimeType.contains("pdf", ignoreCase = true) -> "PDF"
                doc.mimeType.startsWith("image/", ignoreCase = true) -> "IMG"
                doc.mimeType.contains("text", ignoreCase = true) -> "TXT"
                else -> "DOC"
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
            ) {
                // ─── 1. FLOATING EDITORIAL TOOLBAR ─────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onNavigateBack,
                        shape = SwissArchival.PillShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = swiss.ink,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Back",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = swiss.ink
                                )
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = { shareDocumentFile(context, doc.fileUri, doc.mimeType, doc.name) },
                            modifier = Modifier.testTag("share_document_button"),
                            shape = SwissArchival.PillShape,
                            color = swiss.paper,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share Document",
                                    tint = swiss.ink,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Share",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = swiss.ink
                                    )
                                )
                            }
                        }

                        Surface(
                            onClick = { viewModel.toggleFavorite() },
                            shape = CircleShape,
                            color = swiss.paper,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (doc.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (doc.isFavorite) swiss.accent else swiss.inkSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = { showDeleteDialog = true },
                            shape = CircleShape,
                            color = swiss.dangerSubtle,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.danger.copy(alpha = 0.25f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Document",
                                    tint = swiss.danger,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Box {
                            Surface(
                                onClick = { showMenu = true },
                                shape = CircleShape,
                                color = swiss.paper,
                                border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("viewer_more_options_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More options",
                                        tint = swiss.ink,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Open original") },
                                    onClick = {
                                        showMenu = false
                                        openDocumentFile(context, doc.fileUri, doc.mimeType, doc.name)
                                    },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open with...") },
                                    onClick = {
                                        showMenu = false
                                        DocumentFileUtils.openWithDocumentFile(context, doc.fileUri, doc.mimeType, doc.name)
                                    },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    onClick = {
                                        showMenu = false
                                        renameInputText = doc.name
                                        showRenameDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Edit, contentDescription = null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Move to category") },
                                    onClick = {
                                        showMenu = false
                                        showMoveDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Make a copy") },
                                    onClick = {
                                        showMenu = false
                                        viewModel.copyDocument { newId ->
                                            if (newId != null) {
                                                Toast.makeText(context, "Document copy created", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Failed to copy document", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (doc.isArchived) "Restore from archive" else "Archive document") },
                                    onClick = {
                                        showMenu = false
                                        if (doc.isArchived) {
                                            viewModel.restoreDocument {
                                                Toast.makeText(context, "Document restored", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            viewModel.archiveDocument {
                                                Toast.makeText(context, "Document archived", Toast.LENGTH_SHORT).show()
                                                onNavigateBack()
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (doc.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                            contentDescription = null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("File information") },
                                    onClick = {
                                        showMenu = false
                                        showFileInfoSheet = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Info, contentDescription = null)
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Delete", color = swiss.danger) },
                                    onClick = {
                                        showMenu = false
                                        showDeleteDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = swiss.danger)
                                    }
                                )
                            }
                        }
                    }
                }

                // ─── 2. TACTILE DOCUMENT PAPER STAGE ──────────────────────────
                Surface(
                    onClick = { openDocumentFile(context, doc.fileUri, doc.mimeType, doc.name) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .height(228.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = swiss.paper,
                    border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                    shadowElevation = 4.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                    ) {
                        DocumentThumbnailPreview(
                            fileUri = doc.fileUri,
                            mimeType = doc.mimeType,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                        )

                        // Crisp bottom-left page spec & bottom-right Open hint
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp),
                            shape = RoundedCornerShape(6.dp),
                            color = swiss.badgeBg
                        ) {
                            Text(
                                text = "PAGE 1 OF ${doc.pageCount.coerceAtLeast(1)} · $mimeLabel",
                                style = SwissArchival.monoLabel(
                                    color = swiss.badgeInk,
                                    fontSizeSp = 9f,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp),
                            shape = SwissArchival.PillShape,
                            color = swiss.paper.copy(alpha = 0.94f),
                            border = BorderStroke(0.75.dp, swiss.hairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = swiss.ink,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Open Full",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = swiss.ink,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ─── 3. ATTACHED PAPER INSPECTOR SHEET ─────────────────────────
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SwissArchival.SheetShape,
                    color = swiss.paper,
                    border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 24.dp)
                    ) {
                        // Drag handle indicator
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(SwissArchival.PillShape)
                                .background(swiss.hairline)
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Title + Monospace Spec Strip
                        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                            Text(
                                text = doc.name,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = swiss.ink
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$mimeLabel · ${doc.formattedSize} · ${doc.pageCount.coerceAtLeast(1)} PAGES · ${doc.categoryName.uppercase(Locale.getDefault())}",
                                style = SwissArchival.monoLabel(
                                    color = swiss.inkMuted,
                                    fontSizeSp = 10f
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Quick Action Pills Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ViewerActionPill(
                                label = "Summarize",
                                icon = Icons.Default.AutoAwesome,
                                isActive = uiState.selectedTab == 2,
                                onClick = { viewModel.runAiSummarize() },
                                testTag = "ai_summarize_chip"
                            )
                            ViewerActionPill(
                                label = "Extract Info",
                                icon = Icons.Default.FindInPage,
                                isActive = false,
                                onClick = { viewModel.runAiExtractEntities() },
                                testTag = "ai_extract_info_chip"
                            )
                            ViewerActionPill(
                                label = "Find Dates",
                                icon = Icons.Default.CalendarToday,
                                isActive = false,
                                onClick = { viewModel.runAiFindDates() },
                                testTag = "ai_find_dates_chip"
                            )
                            ViewerActionPill(
                                label = "Ask AI",
                                icon = Icons.AutoMirrored.Filled.Chat,
                                isActive = false,
                                isAccent = true,
                                onClick = { onAskAiAboutDoc("Summarize details in ${doc.name}") },
                                testTag = "ai_ask_chip"
                            )
                        }

                        if (uiState.isAiProcessing) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                color = swiss.accent,
                                trackColor = swiss.hairlineSubtle
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Segmented Control (Overview / Extracted Text / AI Insights)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            shape = SwissArchival.PillShape,
                            color = swiss.paperRecessed,
                            border = BorderStroke(0.75.dp, swiss.hairline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val tabs = listOf(
                                    Triple(0, "Overview", Icons.Default.Description),
                                    Triple(1, "Extracted Text", Icons.AutoMirrored.Filled.FormatAlignLeft),
                                    Triple(2, "AI Insights", Icons.Default.AutoAwesome)
                                )

                                tabs.forEach { (index, title, icon) ->
                                    val selected = uiState.selectedTab == index
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(SwissArchival.PillShape)
                                            .clickable { viewModel.selectTab(index) },
                                        shape = SwissArchival.PillShape,
                                        color = if (selected) swiss.ink else Color.Transparent
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = if (selected) swiss.canvas else swiss.inkSecondary
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 11.5.sp
                                                ),
                                                color = if (selected) swiss.canvas else swiss.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Tab Body inside Sheet
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                        ) {
                            when (uiState.selectedTab) {
                                0 -> DocumentOverviewTab(
                                    document = doc,
                                    dateFormat = dateFormat,
                                    health = uiState.health,
                                    isReindexing = uiState.isReindexing,
                                    onRetryIndexing = { viewModel.retryIndexing() },
                                    onRegenerateSummary = { viewModel.regenerateSummary() },
                                    onAddTagClick = { showAddTagDialog = true },
                                    onRemoveTag = { tagToRemove ->
                                        viewModel.updateTags(doc.tags.filter { it != tagToRemove })
                                    },
                                    onAskAiClick = { onAskAiAboutDoc("Summarize details in ${doc.name}") }
                                )
                                1 -> DocumentExtractedTextTab(
                                    text = doc.extractedText,
                                    onCopy = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("Extracted Text", doc.extractedText)
                                        clipboard.setPrimaryClip(clip)
                                        Toast.makeText(context, "Text copied to clipboard", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                2 -> DocumentAiInsightsTab(
                                    insightText = uiState.aiInsightText,
                                    summary = doc.summary,
                                    onAskQuestion = { onAskAiAboutDoc("Summarize details in ${doc.name}") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Document?") },
            text = { Text("Are you sure you want to permanently delete '${doc?.name}'? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteDocument {
                            onNavigateBack()
                        }
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddTagDialog && doc != null) {
        AlertDialog(
            onDismissRequest = { showAddTagDialog = false },
            title = { Text("Add Tag") },
            text = {
                OutlinedTextField(
                    value = newTagInput,
                    onValueChange = { newTagInput = it },
                    label = { Text("Tag name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = newTagInput.trim().removePrefix("#")
                        if (clean.isNotBlank() && !doc.tags.contains(clean)) {
                            viewModel.updateTags(doc.tags + clean)
                        }
                        newTagInput = ""
                        showAddTagDialog = false
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTagDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showFileInfoSheet && doc != null) {
        FileInfoBottomSheet(
            document = doc,
            onDismiss = { showFileInfoSheet = false }
        )
    }

    if (showRenameDialog && doc != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Document") },
            text = {
                OutlinedTextField(
                    value = renameInputText,
                    onValueChange = { renameInputText = it },
                    label = { Text("Document Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameInputText.isNotBlank()) {
                            viewModel.renameDocument(renameInputText) { success ->
                                if (!success) {
                                    Toast.makeText(context, "Failed to rename document", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        showRenameDialog = false
                    }
                ) {
                    Text("Rename", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMoveDialog && doc != null) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("Move to Category") },
            text = {
                Column {
                    Text(
                        text = "Select a category for '${doc.name}':",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    categories.forEach { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.moveDocument(category.id) { success ->
                                        if (success) {
                                            Toast.makeText(context, "Moved to ${category.name}", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Failed to move document", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    showMoveDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = doc.categoryId == category.id,
                                onClick = {
                                    viewModel.moveDocument(category.id) { success ->
                                        if (success) {
                                            Toast.makeText(context, "Moved to ${category.name}", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Failed to move document", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    showMoveDialog = false
                                }
                            )
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ViewerActionPill(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    isAccent: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val swiss = SwissArchival.palette
    val containerColor = when {
        isActive -> swiss.ink
        isAccent -> swiss.accentSubtle
        else -> swiss.paperSubtle
    }
    val contentColor = when {
        isActive -> swiss.canvas
        isAccent -> swiss.accent
        else -> swiss.ink
    }
    val borderColor = when {
        isActive -> swiss.ink
        isAccent -> swiss.accentBorder
        else -> swiss.hairline
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .clip(SwissArchival.SmallCardShape)
            .testTag(testTag),
        shape = SwissArchival.SmallCardShape,
        color = containerColor,
        border = BorderStroke(SwissArchival.HairlineWidth, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentOverviewTab(
    document: DocumentItem,
    dateFormat: SimpleDateFormat,
    health: DocumentHealth? = null,
    isReindexing: Boolean = false,
    onRetryIndexing: () -> Unit = {},
    onRegenerateSummary: () -> Unit = {},
    onAddTagClick: () -> Unit,
    onRemoveTag: (String) -> Unit,
    onAskAiClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val swiss = SwissArchival.palette

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // QUICK VAULT ACTIONS (Open, Share, Ask AI)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { openDocumentFile(context, document.fileUri, document.mimeType, document.name) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("open_document_button"),
                        shape = SwissArchival.PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = swiss.ink,
                            contentColor = swiss.canvas
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }

                    OutlinedButton(
                        onClick = { shareDocumentFile(context, document.fileUri, document.mimeType, document.name) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("share_document_overview_button"),
                        shape = SwissArchival.PillShape,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = swiss.paper,
                            contentColor = swiss.ink
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }

                Surface(
                    onClick = onAskAiClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("ask_ai_about_document_button"),
                    shape = SwissArchival.PillShape,
                    color = swiss.accentSubtle,
                    border = BorderStroke(SwissArchival.HairlineWidth, swiss.accentBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = swiss.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ask AI about this document",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = swiss.accent,
                                fontSize = 12.5.sp
                            )
                        )
                    }
                }
            }
        }

        // EXPIRY WARNING (if applicable)
        if (document.isExpiringSoon || document.isExpired) {
            Surface(
                color = if (document.isExpired) swiss.dangerSubtle else swiss.accentSubtle,
                border = BorderStroke(SwissArchival.HairlineWidth, if (document.isExpired) swiss.danger else swiss.accentBorder),
                shape = SwissArchival.SmallCardShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (document.isExpired) swiss.danger else swiss.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (document.isExpired) "Document is expired"
                        else "Expiring soon: ${document.expiryDate?.let { dateFormat.format(Date(it)) }}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (document.isExpired) swiss.danger else swiss.accent
                        )
                    )
                }
            }
        }

        // DOCUMENT SUMMARY CARD
        var isSummaryExpanded by remember { mutableStateOf(false) }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ON-DEVICE SUMMARY",
                        style = SwissArchival.monoLabel(
                            color = swiss.accent,
                            fontSizeSp = 10f,
                            fontWeight = FontWeight.Bold
                        )
                    )

                    Surface(
                        onClick = onRegenerateSummary,
                        shape = SwissArchival.PillShape,
                        color = swiss.paper,
                        border = BorderStroke(0.75.dp, swiss.hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp), tint = swiss.ink)
                            Text("Regenerate", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = swiss.ink))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val summaryText = document.summary.ifBlank { "No summary available for this document." }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = swiss.ink,
                        lineHeight = 20.sp
                    ),
                    maxLines = if (isSummaryExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis
                )

                if (summaryText.length > 180) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { isSummaryExpanded = !isSummaryExpanded }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSummaryExpanded) "Show less" else "Show more",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = swiss.accent
                            )
                        )
                        Icon(
                            imageVector = if (isSummaryExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = swiss.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // DOCUMENT PROPERTIES
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "PROPERTIES",
                    style = SwissArchival.monoLabel(
                        color = swiss.inkMuted,
                        fontSizeSp = 10f,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))

                MetadataRow(label = "Category", value = document.categoryName)
                HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = swiss.hairlineSubtle)
                MetadataRow(label = "Pages", value = document.pageCount.toString())
                HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = swiss.hairlineSubtle)
                MetadataRow(label = "Added Date", value = dateFormat.format(Date(document.createdAt)))
                HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = swiss.hairlineSubtle)
                MetadataRow(label = "Last Modified", value = dateFormat.format(Date(document.modifiedAt)))

                if (document.issueDate != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = swiss.hairlineSubtle)
                    MetadataRow(label = "Issue Date", value = dateFormat.format(Date(document.issueDate)))
                }

                if (document.expiryDate != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = swiss.hairlineSubtle)
                    MetadataRow(label = "Expiry / Due Date", value = dateFormat.format(Date(document.expiryDate)))
                }
            }
        }

        // TAGS & TOPICS CARD
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TAGS & TOPICS",
                        style = SwissArchival.monoLabel(
                            color = swiss.inkMuted,
                            fontSizeSp = 10f,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Surface(
                        onClick = onAddTagClick,
                        shape = SwissArchival.PillShape,
                        color = swiss.paper,
                        border = BorderStroke(0.75.dp, swiss.hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp), tint = swiss.ink)
                            Text("Add Tag", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = swiss.ink))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (document.tags.isEmpty()) {
                    Text(
                        text = "No tags added yet. Tap 'Add Tag' to organize.",
                        style = MaterialTheme.typography.bodySmall,
                        color = swiss.inkSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        document.tags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveTag(tag) },
                                label = {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = swiss.ink)
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Remove tag",
                                        tint = swiss.inkMuted,
                                        modifier = Modifier.size(13.dp)
                                    )
                                },
                                shape = SwissArchival.PillShape,
                                border = BorderStroke(0.75.dp, swiss.hairline),
                                colors = InputChipDefaults.inputChipColors(
                                    containerColor = swiss.paper
                                )
                            )
                        }
                    }
                }
            }
        }

        // DOCUMENT HEALTH & INDEX CARD
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("document_health_card"),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "DOCUMENT HEALTH & INDEX",
                        style = SwissArchival.monoLabel(
                            color = swiss.inkMuted,
                            fontSizeSp = 10f,
                            fontWeight = FontWeight.Bold
                        )
                    )

                    if (isReindexing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = swiss.accent)
                    } else {
                        Surface(
                            onClick = onRetryIndexing,
                            shape = SwissArchival.PillShape,
                            color = swiss.paper,
                            border = BorderStroke(0.75.dp, swiss.hairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp), tint = swiss.ink)
                                Text("Re-Index", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = swiss.ink))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                HealthStatusRow(
                    label = "File Storage",
                    statusText = if (health?.fileReadable != false) "Readable on disk" else "File missing or unreadable",
                    isSuccess = health?.fileReadable != false
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = swiss.hairlineSubtle)

                HealthStatusRow(
                    label = "Extracted Text",
                    statusText = if (document.extractedText.isNotBlank()) "${document.extractedText.length} chars" else "No text extracted",
                    isSuccess = document.extractedText.isNotBlank()
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = swiss.hairlineSubtle)

                HealthStatusRow(
                    label = "OCR Status",
                    statusText = if (health?.ocrCompleted != false) "On-device ML Kit" else document.processingStatus,
                    isSuccess = health?.ocrCompleted != false
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = swiss.hairlineSubtle)

                val chunkCount = health?.totalChunks ?: if (document.extractedText.isNotBlank()) 1 else 0
                HealthStatusRow(
                    label = "Lexical Search (FTS4)",
                    statusText = "$chunkCount chunks",
                    isSuccess = chunkCount > 0
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = swiss.hairlineSubtle)

                val indexedChunks = health?.indexedChunks ?: chunkCount
                HealthStatusRow(
                    label = "Vector Embeddings",
                    statusText = "$indexedChunks/$chunkCount vectorized",
                    isSuccess = chunkCount > 0
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    val swiss = SwissArchival.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = swiss.inkSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = swiss.ink
        )
    }
}

@Composable
private fun HealthStatusRow(label: String, statusText: String, isSuccess: Boolean) {
    val swiss = SwissArchival.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (isSuccess) swiss.emerald else swiss.danger,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = swiss.ink
            )
        }
        Text(
            text = statusText,
            style = SwissArchival.monoLabel(
                color = if (isSuccess) swiss.inkSecondary else swiss.danger,
                fontSizeSp = 10f
            )
        )
    }
}

@Composable
fun DocumentExtractedTextTab(
    text: String,
    onCopy: () -> Unit
) {
    val swiss = SwissArchival.palette
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${text.length} CHARS EXTRACTED",
                style = SwissArchival.monoLabel(swiss.inkMuted, fontSizeSp = 10f)
            )
            Surface(
                onClick = onCopy,
                shape = SwissArchival.PillShape,
                color = swiss.paperSubtle,
                border = BorderStroke(0.75.dp, swiss.hairline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = swiss.ink,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = swiss.ink)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            SelectionContainer {
                Text(
                    text = text.ifBlank { "No text could be extracted from this document." },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 20.sp,
                        color = swiss.ink
                    ),
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
fun DocumentAiInsightsTab(
    insightText: String?,
    summary: String,
    onAskQuestion: () -> Unit
) {
    val swiss = SwissArchival.palette
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!insightText.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SwissArchival.CardShape,
                color = swiss.paperSubtle,
                border = BorderStroke(SwissArchival.HairlineWidth, swiss.accentBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "AI GENERATED INSIGHT",
                        style = SwissArchival.monoLabel(
                            color = swiss.accent,
                            fontSizeSp = 10f,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = insightText,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 21.sp,
                        color = swiss.ink
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SwissArchival.CardShape,
            color = swiss.paperSubtle,
            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "EXECUTIVE SUMMARY",
                    style = SwissArchival.monoLabel(
                        color = swiss.inkMuted,
                        fontSizeSp = 10f,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = summary.ifBlank { "No summary available." },
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp,
                    color = swiss.inkSecondary
                )
            }
        }

        Button(
            onClick = onAskQuestion,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = SwissArchival.PillShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = swiss.ink,
                contentColor = swiss.canvas
            )
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = swiss.accent,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open AI Assistant with this Document", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DocumentThumbnailPreview(
    fileUri: String,
    mimeType: String,
    modifier: Modifier = Modifier
) {
    var previewBitmap by remember(fileUri) { mutableStateOf<Bitmap?>(null) }
    var hasAttempted by remember(fileUri) { mutableStateOf(false) }

    LaunchedEffect(fileUri, mimeType) {
        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(fileUri)
                val file = if (uri.scheme == "file") uri.path?.let { File(it) } else null
                if (file != null && file.exists()) {
                    if (mimeType.contains("pdf", ignoreCase = true)) {
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                if (renderer.pageCount > 0) {
                                    renderer.openPage(0).use { page ->
                                        val width = page.width
                                        val height = page.height
                                        val maxDim = 600
                                        val scale = if (width > maxDim || height > maxDim) {
                                            maxDim.toFloat() / maxOf(width, height)
                                        } else 1f
                                        val bmp = Bitmap.createBitmap(
                                            (width * scale).toInt().coerceAtLeast(1),
                                            (height * scale).toInt().coerceAtLeast(1),
                                            Bitmap.Config.ARGB_8888
                                        )
                                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        previewBitmap = bmp
                                    }
                                }
                            }
                        }
                    } else if (mimeType.startsWith("image/", ignoreCase = true)) {
                        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                        previewBitmap = BitmapFactory.decodeFile(file.absolutePath, options)
                    }
                }
            } catch (_: Throwable) {
                // Ignore preview errors and fall back gracefully
            } finally {
                hasAttempted = true
            }
        }
    }

    if (previewBitmap != null) {
        Image(
            bitmap = previewBitmap!!.asImageBitmap(),
            contentDescription = "Document visual preview",
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        val swiss = SwissArchival.palette
        Box(
            modifier = modifier.background(swiss.paperSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = swiss.inkMuted,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

fun openDocumentFile(context: Context, fileUri: String, mimeType: String, docName: String = "Document") {
    try {
        val contentUri = DocumentFileUtils.prepareShareableUri(context, fileUri, docName, mimeType)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Open $docName with...")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Cannot open document: ${e.localizedMessage ?: "No compatible app found"}",
            Toast.LENGTH_SHORT
        ).show()
    }
}

fun shareDocumentFile(context: Context, fileUri: String, mimeType: String, docName: String = "Document") {
    try {
        val contentUri = DocumentFileUtils.prepareShareableUri(context, fileUri, docName, mimeType)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_TITLE, docName)
            putExtra(Intent.EXTRA_SUBJECT, docName)
            putExtra(Intent.EXTRA_TEXT, "Sharing '$docName' from DocMind AI")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share $docName via...")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Cannot share document: ${e.localizedMessage ?: "No compatible app found"}",
            Toast.LENGTH_SHORT
        ).show()
    }
}

fun shareMultipleDocumentFiles(context: Context, documents: List<DocumentItem>) {
    if (documents.isEmpty()) return
    if (documents.size == 1) {
        val doc = documents.first()
        shareDocumentFile(context, doc.fileUri, doc.mimeType, doc.name)
        return
    }
    try {
        val uris = ArrayList<Uri>()
        documents.forEach { doc ->
            val contentUri = DocumentFileUtils.prepareShareableUri(context, doc.fileUri, doc.name, doc.mimeType)
            uris.add(contentUri)
        }

        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, "Sharing ${documents.size} documents")
            putExtra(Intent.EXTRA_TEXT, "Sharing ${documents.size} documents from DocMind AI")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${documents.size} documents via...")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Cannot share documents: ${e.localizedMessage ?: "No compatible app found"}",
            Toast.LENGTH_SHORT
        ).show()
    }
}

