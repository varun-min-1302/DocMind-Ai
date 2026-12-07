package com.example.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DocumentItem
import com.example.ui.theme.SwissArchival
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FileInfoBottomSheet(
    document: DocumentItem,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val dateFormat = SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault())

    val swiss = SwissArchival.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = swiss.paper,
        contentColor = swiss.ink,
        shape = SwissArchival.SheetShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DocumentTypeIcon(
                    mimeType = document.mimeType,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "File Information",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = document.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 1: File Details Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "DOCUMENT DETAILS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    InfoRow(label = "File Name", value = document.name)
                    InfoRow(label = "Readable Type", value = getReadableFileType(document.mimeType))
                    InfoRow(label = "MIME Type", value = document.mimeType)
                    InfoRow(label = "Category", value = document.categoryName)
                    InfoRow(
                        label = "File Size",
                        value = "${document.formattedSize} (${formatBytes(document.size)})"
                    )
                    InfoRow(
                        label = "Page Count",
                        value = if (document.pageCount > 0 && document.mimeType.contains("pdf", ignoreCase = true)) {
                            "${document.pageCount} page${if (document.pageCount > 1) "s" else ""}"
                        } else if (document.pageCount > 1) {
                            "${document.pageCount} sections"
                        } else {
                            "—"
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 2: Timestamps Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "TIMESTAMPS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    InfoRow(
                        label = "Created",
                        value = dateFormat.format(Date(document.createdAt))
                    )
                    InfoRow(
                        label = "Last Modified",
                        value = dateFormat.format(Date(document.modifiedAt))
                    )

                    if (document.issueDate != null && document.issueDate > 0) {
                        InfoRow(
                            label = "Document Date",
                            value = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(document.issueDate))
                        )
                    }

                    if (document.expiryDate != null && document.expiryDate > 0) {
                        InfoRow(
                            label = "Expiry Date",
                            value = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(document.expiryDate))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 3: Vault Security & Storage Location
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "VAULT & INDEXING STATUS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    InfoRow(
                        label = "Storage Location",
                        value = "App Private Vault (Internal Storage)"
                    )
                    InfoRow(
                        label = "OCR Status",
                        value = when (document.processingStatus.uppercase(Locale.ROOT)) {
                            "COMPLETED" -> "Completed & Extracted"
                            "PROCESSING" -> "Processing in Background..."
                            "FAILED" -> "Failed (Can retry)"
                            else -> document.processingStatus
                        }
                    )
                    InfoRow(
                        label = "Search Index",
                        value = "Full-Text FTS4 & Vector Indexed"
                    )

                    if (!document.contentHash.isNullOrBlank()) {
                        Column {
                            Text(
                                text = "Content SHA-256",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = document.contentHash,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2
                            )
                        }
                    }

                    if (document.tags.isNotEmpty()) {
                        Column {
                            Text(
                                text = "Tags",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                document.tags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
}

@Composable
private fun InfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f)
        )
    }
}

private fun getReadableFileType(mimeType: String): String {
    val lower = mimeType.lowercase(Locale.ROOT)
    return when {
        lower.contains("pdf") -> "PDF Document"
        lower.contains("wordprocessingml") || lower.contains("docx") -> "Word Document (DOCX)"
        lower.contains("msword") || lower.contains("doc") -> "Word Document (DOC)"
        lower.contains("presentationml") || lower.contains("pptx") -> "PowerPoint Presentation (PPTX)"
        lower.contains("powerpoint") || lower.contains("ppt") -> "PowerPoint Presentation (PPT)"
        lower.contains("spreadsheetml") || lower.contains("xlsx") -> "Excel Spreadsheet (XLSX)"
        lower.contains("excel") || lower.contains("xls") -> "Excel Spreadsheet (XLS)"
        lower.contains("text/plain") || lower.contains("txt") -> "Plain Text Document"
        lower.contains("text/markdown") || lower.contains("md") -> "Markdown Document"
        lower.contains("csv") -> "Comma-Separated Values (CSV)"
        lower.contains("jpeg") || lower.contains("jpg") -> "JPEG Image"
        lower.contains("png") -> "PNG Image"
        lower.contains("webp") -> "WebP Image"
        lower.contains("image/") -> "Image File"
        else -> "Binary Document"
    }
}

private fun formatBytes(bytes: Long): String {
    return if (bytes < 1000) "$bytes B" else "%,d bytes".format(bytes)
}
