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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import com.example.domain.model.DocumentHealth
import com.example.domain.model.RelatedDocumentMatch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.data.ingestion.DocumentFileUtils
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.domain.model.DocumentItem
import com.example.presentation.components.AiActionChip
import com.example.presentation.components.DocumentTypeIcon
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

    val dateFormat = remember { SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()) }

    Scaffold(
        modifier = modifier.testTag("document_viewer_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = doc?.name ?: "Document",
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (doc != null) {
                        IconButton(
                            onClick = { openDocumentFile(context, doc.fileUri, doc.mimeType) },
                            modifier = Modifier.testTag("open_external_document_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open Original Document",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { shareDocumentFile(context, doc.fileUri, doc.mimeType, doc.name) },
                            modifier = Modifier.testTag("share_document_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Document",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { viewModel.toggleFavorite() }) {
                            Icon(
                                imageVector = if (doc.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Favorite",
                                tint = if (doc.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline
                            )
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete document",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (doc == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Document not found", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // AI Action Chips Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiActionChip(
                        label = "Summarize",
                        onClick = { viewModel.runAiSummarize() },
                        modifier = Modifier.testTag("ai_summarize_chip")
                    )
                    AiActionChip(
                        label = "Extract Info",
                        onClick = { viewModel.runAiExtractEntities() },
                        modifier = Modifier.testTag("ai_extract_info_chip")
                    )
                    AiActionChip(
                        label = "Find Dates",
                        onClick = { viewModel.runAiFindDates() },
                        icon = Icons.Default.CalendarToday,
                        modifier = Modifier.testTag("ai_find_dates_chip")
                    )
                }

                if (uiState.isAiProcessing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // Tab Navigation
                TabRow(
                    selectedTabIndex = uiState.selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = uiState.selectedTab == 0,
                        onClick = { viewModel.selectTab(0) },
                        text = { Text("Overview") }
                    )
                    Tab(
                        selected = uiState.selectedTab == 1,
                        onClick = { viewModel.selectTab(1) },
                        text = { Text("Extracted Text") }
                    )
                    Tab(
                        selected = uiState.selectedTab == 2,
                        onClick = { viewModel.selectTab(2) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("AI Insights")
                            }
                        }
                    )
                }

                // Tab Contents
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    when (uiState.selectedTab) {
                        0 -> DocumentOverviewTab(
                            document = doc,
                            dateFormat = dateFormat,
                            health = uiState.health,
                            relatedDocuments = uiState.relatedDocuments,
                            isReindexing = uiState.isReindexing,
                            onRetryIndexing = { viewModel.retryIndexing() },
                            onNavigateToDocument = onNavigateToDocument,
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

    // Delete confirmation dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Document?") },
            text = { Text("This will permanently remove '${doc?.name}' and its search index from your vault.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteDocument(onNavigateBack)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add Tag Dialog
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
                        val clean = newTagInput.trim().replace("#", "")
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentOverviewTab(
    document: DocumentItem,
    dateFormat: SimpleDateFormat,
    health: DocumentHealth? = null,
    relatedDocuments: List<RelatedDocumentMatch> = emptyList(),
    isReindexing: Boolean = false,
    onRetryIndexing: () -> Unit = {},
    onNavigateToDocument: (Long) -> Unit = {},
    onAddTagClick: () -> Unit,
    onRemoveTag: (String) -> Unit,
    onAskAiClick: () -> Unit = {}
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Document Preview & Open File Action
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            tonalElevation = 1.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DocumentThumbnailPreview(
                    fileUri = document.fileUri,
                    mimeType = document.mimeType
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { openDocumentFile(context, document.fileUri, document.mimeType) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_document_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open")
                    }

                    OutlinedButton(
                        onClick = { shareDocumentFile(context, document.fileUri, document.mimeType, document.name) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_document_overview_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                }

                FilledTonalButton(
                    onClick = onAskAiClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_ai_about_document_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ask AI about this document")
                }
            }
        }

        // Document Header Surface
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DocumentTypeIcon(mimeType = document.mimeType, modifier = Modifier.size(52.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = document.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = document.categoryName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = document.formattedSize,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (document.isExpiringSoon || document.isExpired) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = if (document.isExpired) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (document.isExpired) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = if (document.isExpired) "Document is expired!"
                                else "Expiring soon: ${document.expiryDate?.let { dateFormat.format(Date(it)) }}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (document.isExpired) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Summary Surface
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Document Summary",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = document.summary.ifBlank { "No summary available for this document." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Metadata Table Surface
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Document Properties",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))

                MetadataRow(label = "Category", value = document.categoryName)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                MetadataRow(label = "Pages", value = document.pageCount.toString())
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                MetadataRow(label = "Added Date", value = dateFormat.format(Date(document.createdAt)))

                if (document.issueDate != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MetadataRow(label = "Issue Date", value = dateFormat.format(Date(document.issueDate)))
                }

                if (document.expiryDate != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MetadataRow(label = "Expiry / Due Date", value = dateFormat.format(Date(document.expiryDate)))
                }
            }
        }

        // Tags Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tags & Topics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onAddTagClick) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Tag")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    document.tags.forEach { tag ->
                        InputChip(
                            selected = false,
                            onClick = { onRemoveTag(tag) },
                            label = { Text("#$tag") },
                            trailingIcon = {
                                Icon(Icons.Default.Close, contentDescription = "Remove tag", modifier = Modifier.size(14.dp))
                            }
                        )
                    }
                }
            }
        }

        // Document Health & Index Status
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("document_health_card"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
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
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Document Health & Index",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isReindexing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = onRetryIndexing) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Re-Index")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (health != null) {
                    HealthStatusRow(
                        label = "File Storage",
                        statusText = if (health.fileReadable) "Readable on disk" else "File missing or inaccessible",
                        isSuccess = health.fileReadable
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    HealthStatusRow(
                        label = "Extracted Text",
                        statusText = if (health.textExtracted) "${document.extractedText.length} characters" else "No text extracted",
                        isSuccess = health.textExtracted
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    HealthStatusRow(
                        label = "OCR Status",
                        statusText = document.processingStatus,
                        isSuccess = health.ocrCompleted
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    HealthStatusRow(
                        label = "Lexical Search (FTS4)",
                        statusText = if (health.searchIndexed) "${health.totalChunks} chunks indexed" else "Not indexed",
                        isSuccess = health.searchIndexed
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    HealthStatusRow(
                        label = "Vector Embeddings",
                        statusText = if (health.semanticReady) "${health.indexedChunks}/${health.totalChunks} vectorized" else "${health.indexedChunks}/${health.totalChunks} vectorized (pending)",
                        isSuccess = health.semanticReady
                    )
                } else {
                    Text(
                        text = "Evaluating vault index...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        // Related Documents
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("related_documents_card"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FindInPage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Related Documents",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (relatedDocuments.isEmpty()) {
                    Text(
                        text = "No related documents discovered in vault yet. Relatedness is computed using on-device semantic embedding similarity (≥ 50%).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        relatedDocuments.forEach { match ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToDocument(match.document.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DocumentTypeIcon(mimeType = match.document.mimeType, modifier = Modifier.size(36.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = match.document.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = when (match.confidenceLabel) {
                                                    "Very similar" -> MaterialTheme.colorScheme.primaryContainer
                                                    "Related" -> MaterialTheme.colorScheme.secondaryContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                },
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = match.confidenceLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when (match.confidenceLabel) {
                                                        "Very similar" -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        "Related" -> MaterialTheme.colorScheme.onSecondaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "${(match.similarityScore * 100).toInt()}% match",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthStatusRow(label: String, statusText: String, isSuccess: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Cancel,
                contentDescription = null,
                tint = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (isSuccess) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun DocumentExtractedTextTab(
    text: String,
    onCopy: () -> Unit
) {
    var isMonospace by remember { mutableStateOf(false) }

    // Parse distinct pages if formatted with [Page X]
    val pages = remember(text) {
        val pattern = Regex("""\[Page\s+(\d+)\]\s*\n""")
        val matches = pattern.findAll(text).toList()
        if (matches.size > 1) {
            val list = mutableListOf<Pair<String, String>>()
            for (i in matches.indices) {
                val currentMatch = matches[i]
                val pageNum = currentMatch.groupValues[1]
                val startIndex = currentMatch.range.last + 1
                val endIndex = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
                val pageContent = text.substring(startIndex, endIndex).trim()
                list.add("Page $pageNum" to pageContent)
            }
            list
        } else {
            emptyList()
        }
    }

    var selectedPageIndex by remember { mutableStateOf(-1) } // -1 for "All Pages"
    val displayText = remember(selectedPageIndex, text, pages) {
        if (selectedPageIndex in pages.indices) {
            pages[selectedPageIndex].second
        } else {
            text
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Extracted Text",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "%,d characters".format(displayText.length),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = { isMonospace = !isMonospace },
                    modifier = Modifier.size(38.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isMonospace) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = if (isMonospace) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = if (isMonospace) Icons.Default.FontDownload else Icons.AutoMirrored.Filled.FormatAlignLeft,
                        contentDescription = "Toggle monospace table view",
                        modifier = Modifier.size(18.dp)
                    )
                }

                FilledTonalButton(
                    onClick = onCopy,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy text",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        if (pages.isNotEmpty()) {
            ScrollableTabRow(
                selectedTabIndex = if (selectedPageIndex == -1) 0 else selectedPageIndex + 1,
                edgePadding = 0.dp,
                divider = {}
            ) {
                Tab(
                    selected = selectedPageIndex == -1,
                    onClick = { selectedPageIndex = -1 },
                    text = { Text("All (${pages.size} Pages)") }
                )
                pages.forEachIndexed { idx, pair ->
                    Tab(
                        selected = selectedPageIndex == idx,
                        onClick = { selectedPageIndex = idx },
                        text = { Text(pair.first) }
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SelectionContainer {
                Text(
                    text = displayText.ifBlank { "No text extracted from this document." },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (isMonospace) FontFamily.Monospace else FontFamily.Default,
                        lineHeight = 20.sp,
                        letterSpacing = 0.2.sp
                    ),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurface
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
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "AI Document Insights",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = insightText ?: summary.ifBlank { "Run an AI action above to analyze this document." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = onAskQuestion,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ask DocMind Assistant About This File")
                }
            }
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
                                        val maxDim = 800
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
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = previewBitmap!!.asImageBitmap(),
                contentDescription = "Document visual preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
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

fun shareMultipleDocumentFiles(context: Context, documents: List<com.example.domain.model.DocumentItem>) {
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


