package com.example.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DocumentItem
import com.example.ui.theme.SwissArchival

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentActionBottomSheet(
    document: DocumentItem,
    onDismiss: () -> Unit,
    onOpen: (DocumentItem) -> Unit,
    onOpenWith: (DocumentItem) -> Unit,
    onShare: (DocumentItem) -> Unit,
    onRename: (DocumentItem) -> Unit,
    onMove: (DocumentItem) -> Unit,
    onCopy: (DocumentItem) -> Unit,
    onToggleFavorite: (DocumentItem) -> Unit,
    onArchiveToggle: (DocumentItem) -> Unit,
    onShowFileInfo: (DocumentItem) -> Unit,
    onDelete: (DocumentItem) -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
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
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Document Summary Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DocumentTypeIcon(
                    mimeType = document.mimeType,
                    modifier = Modifier.size(46.dp)
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = parseCategoryColor(document.categoryColor).copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = document.categoryName,
                                style = MaterialTheme.typography.labelSmall,
                                color = parseCategoryColor(document.categoryColor),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Text(
                            text = "${document.formattedSize} • ${if (document.pageCount > 1) "${document.pageCount} pages" else "1 page"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            // Primary Actions
            DocumentActionRow(
                icon = Icons.Default.Visibility,
                title = "Open document",
                onClick = {
                    onDismiss()
                    onOpen(document)
                }
            )

            DocumentActionRow(
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                title = "Open with...",
                onClick = {
                    onDismiss()
                    onOpenWith(document)
                }
            )

            DocumentActionRow(
                icon = Icons.Default.Share,
                title = "Share",
                onClick = {
                    onDismiss()
                    onShare(document)
                }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )

            // Management Actions
            DocumentActionRow(
                icon = Icons.Default.Edit,
                title = "Rename",
                onClick = {
                    onDismiss()
                    onRename(document)
                }
            )

            DocumentActionRow(
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                title = "Move to category",
                onClick = {
                    onDismiss()
                    onMove(document)
                }
            )

            DocumentActionRow(
                icon = Icons.Default.ContentCopy,
                title = "Make a copy",
                onClick = {
                    onDismiss()
                    onCopy(document)
                }
            )

            DocumentActionRow(
                icon = if (document.isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                title = if (document.isFavorite) "Remove from favorites" else "Add to favorites",
                iconTint = if (document.isFavorite) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = {
                    onDismiss()
                    onToggleFavorite(document)
                }
            )

            DocumentActionRow(
                icon = if (document.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                title = if (document.isArchived) "Restore to vault" else "Archive document",
                onClick = {
                    onDismiss()
                    onArchiveToggle(document)
                }
            )

            DocumentActionRow(
                icon = Icons.Default.Info,
                title = "File information",
                onClick = {
                    onDismiss()
                    onShowFileInfo(document)
                }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )

            // Destructive Action
            DocumentActionRow(
                icon = Icons.Default.Delete,
                title = "Delete document",
                tint = MaterialTheme.colorScheme.error,
                iconTint = MaterialTheme.colorScheme.error,
                onClick = {
                    onDismiss()
                    onDelete(document)
                }
            )
        }
    }
}

@Composable
private fun DocumentActionRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
            fontWeight = FontWeight.Normal
        )
    }
}

private fun parseCategoryColor(hex: String): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(Color(0xFF1B6EF3))
}
