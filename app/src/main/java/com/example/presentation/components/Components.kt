package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.StarBorder
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.presentation.documents.DocumentGroupingUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.launch
import com.example.domain.model.CategoryItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.domain.model.DocumentItem
import com.example.domain.model.RagChunkMatch
import com.example.ui.theme.SwissArchival
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DocumentTypeIcon(
    mimeType: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val (icon: ImageVector, defaultBg: Color, defaultTint: Color) = when {
        mimeType.contains("pdf", ignoreCase = true) ->
            Triple(Icons.Default.PictureAsPdf, MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f), MaterialTheme.colorScheme.onErrorContainer)
        mimeType.contains("word", ignoreCase = true) || mimeType.contains("docx", ignoreCase = true) || mimeType.contains("msword", ignoreCase = true) ->
            Triple(Icons.AutoMirrored.Filled.Article, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        mimeType.contains("presentation", ignoreCase = true) || mimeType.contains("pptx", ignoreCase = true) || mimeType.contains("powerpoint", ignoreCase = true) ->
            Triple(Icons.Default.Slideshow, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        mimeType.contains("spreadsheet", ignoreCase = true) || mimeType.contains("xlsx", ignoreCase = true) || mimeType.contains("excel", ignoreCase = true) ->
            Triple(Icons.Default.TableChart, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        mimeType.contains("text", ignoreCase = true) || mimeType.contains("markdown", ignoreCase = true) ->
            Triple(Icons.AutoMirrored.Filled.Notes, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        mimeType.contains("image", ignoreCase = true) ->
            Triple(Icons.Default.Image, MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f), MaterialTheme.colorScheme.onTertiaryContainer)
        else ->
            Triple(Icons.Default.Description, containerColor, iconTint)
    }

    val resolvedBg = if (containerColor == MaterialTheme.colorScheme.primaryContainer) defaultBg else containerColor
    val resolvedTint = if (iconTint == MaterialTheme.colorScheme.onPrimaryContainer) defaultTint else iconTint

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(resolvedBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Document type",
            tint = resolvedTint,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun CategoryIcon(
    iconName: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val vector = when (iconName.lowercase(Locale.getDefault())) {
        "school" -> Icons.Default.School
        "work" -> Icons.Default.Work
        "account_balance_wallet" -> Icons.Default.AccountBalanceWallet
        "verified" -> Icons.Default.Verified
        "receipt_long" -> Icons.AutoMirrored.Filled.ReceiptLong
        "terminal" -> Icons.Default.Terminal
        else -> Icons.Default.Folder
    }
    Icon(
        imageVector = vector,
        contentDescription = iconName,
        tint = tint,
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentListItem(
    document: DocumentItem,
    onClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null,
    onShareClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val swiss = SwissArchival.palette
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val dateStr = remember(document.modifiedAt) {
        dateFormat.format(Date(document.modifiedAt)).uppercase(Locale.getDefault())
    }

    val backgroundColor = if (isSelected) swiss.accentSubtle else swiss.paper
    val borderStroke = BorderStroke(
        if (isSelected) 1.3.dp else SwissArchival.HairlineWidth,
        if (isSelected) swiss.accent else swiss.hairline
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(SwissArchival.SmallCardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("document_list_item_${document.id}"),
        shape = SwissArchival.SmallCardShape,
        color = backgroundColor,
        border = borderStroke
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (isSelectionMode) 8.dp else 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("selection_checkbox_${document.id}"),
                    colors = CheckboxDefaults.colors(
                        checkedColor = swiss.accent,
                        uncheckedColor = swiss.inkMuted
                    )
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 46.dp)
                    .clip(SwissArchival.MiniCoverShape)
                    .background(swiss.paperSubtle)
                    .border(0.75.dp, swiss.hairline, SwissArchival.MiniCoverShape)
                    .padding(2.dp)
            ) {
                DocumentThumbnailView(
                    fileUri = document.fileUri,
                    mimeType = document.mimeType,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 3.dp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = swiss.ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${document.categoryName.uppercase(Locale.getDefault())} · ${document.formattedSize} · $dateStr",
                        style = SwissArchival.monoLabel(
                            color = swiss.inkMuted,
                            fontSizeSp = 10f,
                            letterSpacingSp = 0.2f
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (document.isExpiringSoon || document.isExpired) {
                        Surface(
                            color = if (document.isExpired) swiss.dangerSubtle else swiss.accentSubtle,
                            border = BorderStroke(0.75.dp, if (document.isExpired) swiss.danger else swiss.accentBorder),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = if (document.isExpired) "EXPIRED" else "EXPIRING",
                                style = SwissArchival.monoLabel(
                                    color = if (document.isExpired) swiss.danger else swiss.accent,
                                    fontSizeSp = 8.5f,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                if (document.tags.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = document.tags.take(3).joinToString("  ") { "#$it" },
                        style = SwissArchival.monoLabel(
                            color = swiss.accent,
                            fontSizeSp = 10f,
                            letterSpacingSp = 0.1f
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isSelectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onShareClick != null) {
                        IconButton(
                            onClick = onShareClick,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("share_button_${document.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share document",
                                tint = swiss.inkSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onFavoriteToggle,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("favorite_button_${document.id}")
                    ) {
                        Icon(
                            imageVector = if (document.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (document.isFavorite) "Remove from favorites" else "Add to favorites",
                            tint = if (document.isFavorite) swiss.accent else swiss.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (onMoreClick != null) {
                        IconButton(
                            onClick = onMoreClick,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("more_button_${document.id}")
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
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentGridCard(
    document: DocumentItem,
    onClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val swiss = SwissArchival.palette
    val backgroundColor = if (isSelected) swiss.accentSubtle else swiss.paper
    val borderStroke = BorderStroke(
        if (isSelected) 1.3.dp else SwissArchival.HairlineWidth,
        if (isSelected) swiss.accent else swiss.hairline
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(SwissArchival.CardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("document_grid_item_${document.id}"),
        shape = SwissArchival.CardShape,
        color = backgroundColor,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 64.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(swiss.paperSubtle)
                        .border(0.75.dp, swiss.hairline, RoundedCornerShape(6.dp))
                        .padding(3.dp)
                ) {
                    DocumentThumbnailView(
                        fileUri = document.fileUri,
                        mimeType = document.mimeType,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 4.dp
                    )
                }

                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onClick() },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("selection_checkbox_grid_${document.id}"),
                        colors = CheckboxDefaults.colors(
                            checkedColor = swiss.accent,
                            uncheckedColor = swiss.inkMuted
                        )
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onFavoriteToggle,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (document.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Favorite",
                                tint = if (document.isFavorite) swiss.accent else swiss.inkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (onMoreClick != null) {
                            IconButton(
                                onClick = onMoreClick,
                                modifier = Modifier.size(32.dp)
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
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = document.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = swiss.ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "${document.categoryName.uppercase(Locale.getDefault())} · ${document.formattedSize}",
                style = SwissArchival.monoLabel(
                    color = swiss.inkMuted,
                    fontSizeSp = 9.5f,
                    letterSpacingSp = 0.2f
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (document.isExpiringSoon || document.isExpired) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = if (document.isExpired) swiss.dangerSubtle else swiss.accentSubtle,
                    border = BorderStroke(0.75.dp, if (document.isExpired) swiss.danger else swiss.accentBorder),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = if (document.isExpired) "EXPIRED" else "EXPIRING",
                        style = SwissArchival.monoLabel(
                            color = if (document.isExpired) swiss.danger else swiss.accent,
                            fontSizeSp = 8.5f,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentCard(
    document: DocumentItem,
    onClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("document_card_${document.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DocumentTypeIcon(mimeType = document.mimeType)
                IconButton(
                    onClick = onFavoriteToggle,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (document.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (document.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = document.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = document.summary.ifBlank { "No summary available" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = document.categoryName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Text(
                    text = document.formattedSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
fun AiActionChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.AutoAwesome
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        },
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    )
}

@Composable
fun SourceReferenceCard(
    source: RagChunkMatch,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("source_card_${source.documentId}"),
        shape = SwissArchival.SmallCardShape,
        color = swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = swiss.accentSubtle,
                    border = BorderStroke(0.75.dp, swiss.accentBorder),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "SOURCE: ${source.documentTitle} · P.${source.pageNumber}",
                        style = SwissArchival.monoLabel(
                            color = swiss.accent,
                            fontSizeSp = 9.5f,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = swiss.inkMuted
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = source.chunkText,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = swiss.inkSecondary,
                    lineHeight = 17.sp
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CitationReferenceCard(
    citation: ChatMessageCitationEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("citation_reference_${citation.id}"),
        shape = SwissArchival.SmallCardShape,
        color = swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = swiss.accentSubtle,
                    border = BorderStroke(0.75.dp, swiss.accentBorder),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "SOURCE ${citation.sourceIndex}: ${citation.documentName} · P.${citation.pageNumber}",
                        style = SwissArchival.monoLabel(
                            color = swiss.accent,
                            fontSizeSp = 9.5f,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = swiss.inkMuted
                )
            }

            if (citation.snippetText.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = swiss.paperSubtle,
                    border = BorderStroke(0.75.dp, swiss.hairlineSubtle),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = citation.snippetText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = swiss.inkSecondary,
                            lineHeight = 17.sp
                        ),
                        modifier = Modifier.padding(9.dp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AiMessageBubble(
    role: String,
    content: String,
    sources: List<RagChunkMatch> = emptyList(),
    citations: List<ChatMessageCitationEntity> = emptyList(),
    onSourceClick: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    val isUser = role.equals("user", ignoreCase = true)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (isUser) {
            Surface(
                modifier = Modifier.widthIn(max = 310.dp),
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 4.dp
                ),
                color = swiss.ink
            ) {
                Text(
                    text = content,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = swiss.canvas,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
                )
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SwissArchival.CardShape,
                color = swiss.paper,
                border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(swiss.accent)
                        )
                        Text(
                            text = "VAULT ANSWER",
                            style = SwissArchival.monoLabel(
                                color = swiss.inkMuted,
                                fontSizeSp = 9.5f,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = swiss.ink,
                            lineHeight = 20.sp
                        )
                    )

                    if (citations.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        citations.forEach { citation ->
                            CitationReferenceCard(
                                citation = citation,
                                onClick = { onSourceClick(citation.documentId) },
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    } else if (sources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        sources.forEach { source ->
                            SourceReferenceCard(
                                source = source,
                                onClick = { onSourceClick(source.documentId) },
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

enum class EmptyStateIllustration {
    DOCUMENTS,
    CATEGORY,
    SEARCH,
    FAVORITES,
    EXPIRING,
    ARCHIVED,
    CUSTOM
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionButtonText: String? = null,
    onActionClick: (() -> Unit)? = null,
    icon: ImageVector = Icons.Default.Folder,
    illustration: EmptyStateIllustration? = null
) {
    val effectiveIllustration = illustration ?: when (icon) {
        Icons.Default.Folder -> EmptyStateIllustration.CATEGORY
        Icons.Default.Description -> EmptyStateIllustration.DOCUMENTS
        Icons.Default.Star, Icons.Outlined.StarBorder -> EmptyStateIllustration.FAVORITES
        Icons.Default.Warning, Icons.Default.Event -> EmptyStateIllustration.EXPIRING
        Icons.Default.Archive -> EmptyStateIllustration.ARCHIVED
        Icons.Default.Search -> EmptyStateIllustration.SEARCH
        else -> if (title.contains("search", ignoreCase = true) || message.contains("search", ignoreCase = true)) {
            EmptyStateIllustration.SEARCH
        } else if (title.contains("archive", ignoreCase = true) || message.contains("archive", ignoreCase = true)) {
            EmptyStateIllustration.ARCHIVED
        } else if (title.contains("favorite", ignoreCase = true) || message.contains("favorite", ignoreCase = true)) {
            EmptyStateIllustration.FAVORITES
        } else if (title.contains("expir", ignoreCase = true) || message.contains("expir", ignoreCase = true)) {
            EmptyStateIllustration.EXPIRING
        } else if (title.contains("categor", ignoreCase = true) || message.contains("categor", ignoreCase = true)) {
            EmptyStateIllustration.CATEGORY
        } else {
            EmptyStateIllustration.DOCUMENTS
        }
    }

    val (illustrationTint, heroIcon, badgeIcon) = when (effectiveIllustration) {
        EmptyStateIllustration.DOCUMENTS -> Triple(
            MaterialTheme.colorScheme.primary,
            Icons.Default.Description,
            Icons.Default.Add
        )
        EmptyStateIllustration.CATEGORY -> Triple(
            MaterialTheme.colorScheme.tertiary,
            Icons.Default.Folder,
            Icons.AutoMirrored.Filled.Article
        )
        EmptyStateIllustration.SEARCH -> Triple(
            MaterialTheme.colorScheme.secondary,
            Icons.Default.Search,
            Icons.Default.AutoAwesome
        )
        EmptyStateIllustration.FAVORITES -> Triple(
            Color(0xFFFFB300),
            Icons.Default.Star,
            Icons.Default.AutoAwesome
        )
        EmptyStateIllustration.EXPIRING -> Triple(
            Color(0xFF10B981),
            Icons.Default.CheckCircle,
            Icons.Default.Event
        )
        EmptyStateIllustration.ARCHIVED -> Triple(
            Color(0xFF64748B),
            Icons.Default.Archive,
            Icons.Default.Lock
        )
        EmptyStateIllustration.CUSTOM -> Triple(
            MaterialTheme.colorScheme.primary,
            icon,
            Icons.Default.AutoAwesome
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Modern Layered Compose Illustration
        Box(
            modifier = Modifier.size(108.dp),
            contentAlignment = Alignment.Center
        ) {
            // Ambient Aura
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(illustrationTint.copy(alpha = 0.08f))
            )

            // Elevated Container Squircle
            Surface(
                modifier = Modifier.size(76.dp),
                shape = RoundedCornerShape(22.dp),
                color = illustrationTint.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, illustrationTint.copy(alpha = 0.28f)),
                shadowElevation = 2.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = heroIcon,
                        contentDescription = null,
                        tint = illustrationTint,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            // Floating Mini Accent Badge
            Surface(
                modifier = Modifier
                    .size(30.dp)
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                shadowElevation = 4.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = illustrationTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        if (actionButtonText != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(24.dp))
            FilledTonalButton(
                onClick = onActionClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_state_action_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = actionButtonText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun ProcessingIndicator(
    statusText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val ThumbnailDispatcher = Dispatchers.IO.limitedParallelism(2)

private object DocumentThumbnailCache {
    private val cache = android.util.LruCache<String, Bitmap>(40)
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

private fun calculateInSampleSize(width: Int, height: Int, reqSize: Int): Int {
    var inSampleSize = 1
    if (height > reqSize || width > reqSize) {
        val halfHeight = height / 2
        val halfWidth = width / 2
        while ((halfHeight / inSampleSize) >= reqSize && (halfWidth / inSampleSize) >= reqSize) {
            inSampleSize *= 2
        }
    }
    return inSampleSize.coerceAtLeast(1)
}

@Composable
fun DocumentThumbnailView(
    fileUri: String,
    mimeType: String,
    modifier: Modifier = Modifier,
    cornerRadius: androidx.compose.ui.unit.Dp = 12.dp
) {
    val cacheKey = remember(fileUri, mimeType) { "$fileUri|$mimeType" }
    var previewBitmap by remember(cacheKey) { mutableStateOf<Bitmap?>(DocumentThumbnailCache.get(cacheKey)) }
    val cachedImageBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
    val isPdf = mimeType.contains("pdf", ignoreCase = true)
    val isImage = mimeType.startsWith("image/", ignoreCase = true)

    LaunchedEffect(cacheKey) {
        if (previewBitmap != null) return@LaunchedEffect
        if (!isPdf && !isImage) return@LaunchedEffect
        withContext(ThumbnailDispatcher) {
            try {
                val uri = Uri.parse(fileUri)
                val file = if (uri.scheme == "file") uri.path?.let { File(it) } else null
                if (file != null && file.exists()) {
                    var decoded: Bitmap? = null
                    if (isPdf) {
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                if (renderer.pageCount > 0) {
                                    renderer.openPage(0).use { page ->
                                        val width = page.width
                                        val height = page.height
                                        val maxDim = 256
                                        val scale = if (width > maxDim || height > maxDim) {
                                            maxDim.toFloat() / maxOf(width, height)
                                        } else 1f
                                        val bmp = Bitmap.createBitmap(
                                            (width * scale).toInt().coerceAtLeast(1),
                                            (height * scale).toInt().coerceAtLeast(1),
                                            Bitmap.Config.ARGB_8888
                                        )
                                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        decoded = bmp
                                    }
                                }
                            }
                        }
                    } else if (isImage) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, bounds)
                        val options = BitmapFactory.Options().apply {
                            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 256)
                        }
                        decoded = BitmapFactory.decodeFile(file.absolutePath, options)
                    }
                    if (decoded != null) {
                        DocumentThumbnailCache.put(cacheKey, decoded!!)
                        previewBitmap = decoded
                    }
                }
            } catch (_: Throwable) {
                // Graceful fallback to file icon
            }
        }
    }

    Surface(
        modifier = modifier.clip(RoundedCornerShape(cornerRadius)),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        if (cachedImageBitmap != null) {
            Image(
                bitmap = cachedImageBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DocumentTypeIcon(
                    mimeType = mimeType,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesDocumentRow(
    document: DocumentItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    val relativeTime = remember(document.createdAt, document.modifiedAt) {
        val ts = if (document.createdAt > 0) document.createdAt else document.modifiedAt
        DocumentGroupingUtils.formatRelativeTime(ts)
    }
    val fileSize = remember(document.size) {
        DocumentGroupingUtils.formatFileSize(document.size)
    }

    val backgroundColor = if (isSelected) swiss.accentSubtle else swiss.paper

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(SwissArchival.SmallCardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("document_list_item_${document.id}"),
        shape = SwissArchival.SmallCardShape,
        color = backgroundColor,
        border = BorderStroke(
            if (isSelected) 1.3.dp else SwissArchival.HairlineWidth,
            if (isSelected) swiss.accent else swiss.hairline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("selection_checkbox_${document.id}"),
                    colors = CheckboxDefaults.colors(
                        checkedColor = swiss.accent,
                        uncheckedColor = swiss.inkMuted
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 50.dp)
                    .clip(SwissArchival.MiniCoverShape)
                    .background(swiss.paperSubtle)
                    .border(0.75.dp, swiss.hairline, SwissArchival.MiniCoverShape)
                    .padding(2.dp)
            ) {
                DocumentThumbnailView(
                    fileUri = document.fileUri,
                    mimeType = document.mimeType,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 3.dp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = swiss.ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$fileSize · $relativeTime".uppercase(Locale.getDefault()),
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
                onClick = onMoreClick,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("more_button_${document.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Actions for ${document.name}",
                    tint = swiss.inkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun FilesDateHeader(
    title: String,
    monthYearLabel: String? = null,
    isAllSelected: Boolean = false,
    onToggleGroupSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title.uppercase(Locale.getDefault()),
                style = SwissArchival.monoLabel(
                    color = swiss.ink,
                    fontSizeSp = 11f,
                    fontWeight = FontWeight.Bold,
                    letterSpacingSp = 0.9f
                )
            )

            if (monthYearLabel != null) {
                Surface(
                    shape = SwissArchival.PillShape,
                    color = swiss.paper,
                    border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                ) {
                    Text(
                        text = monthYearLabel,
                        style = SwissArchival.monoLabel(
                            color = swiss.inkSecondary,
                            fontSizeSp = 9.5f,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleGroupSelection,
            modifier = Modifier
                .size(34.dp)
                .testTag("date_group_select_${title.replace(" ", "_")}")
        ) {
            Icon(
                imageVector = if (isAllSelected) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                contentDescription = if (isAllSelected) "Deselect $title documents" else "Select all $title documents",
                tint = if (isAllSelected) swiss.accent else swiss.inkMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesDocumentGridTile(
    document: DocumentItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    val relativeTime = remember(document.createdAt, document.modifiedAt) {
        val ts = if (document.createdAt > 0) document.createdAt else document.modifiedAt
        DocumentGroupingUtils.formatRelativeTime(ts)
    }
    val fileSize = remember(document.size) {
        DocumentGroupingUtils.formatFileSize(document.size)
    }

    val backgroundColor = if (isSelected) swiss.accentSubtle else swiss.paper

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(SwissArchival.CardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("document_grid_item_${document.id}"),
        shape = SwissArchival.CardShape,
        color = backgroundColor,
        border = BorderStroke(
            if (isSelected) 1.3.dp else SwissArchival.HairlineWidth,
            if (isSelected) swiss.accent else swiss.hairline
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(swiss.paperSubtle)
                    .border(0.75.dp, swiss.hairlineSubtle, RoundedCornerShape(8.dp))
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                DocumentThumbnailView(
                    fileUri = document.fileUri,
                    mimeType = document.mimeType,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 6.dp
                )

                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onClick() },
                            modifier = Modifier.size(28.dp),
                            colors = CheckboxDefaults.colors(
                                checkedColor = swiss.accent,
                                uncheckedColor = swiss.inkMuted
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = swiss.ink
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$fileSize · $relativeTime".uppercase(Locale.getDefault()),
                        style = SwissArchival.monoLabel(
                            color = swiss.inkMuted,
                            fontSizeSp = 9.5f,
                            letterSpacingSp = 0.1f
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Actions for ${document.name}",
                        tint = swiss.inkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Prompts the user to pick or create a category before ingesting picked files/photos,
 * avoiding silent fallback to "General" when no category was pre-selected.
 */
@Composable
fun ImportCategoryPickerDialog(
    fileCount: Int,
    categories: List<CategoryItem>,
    onSelectCategory: (Long?) -> Unit,
    onCreateCategory: suspend (String) -> Result<Long>,
    onDismiss: () -> Unit
) {
    val swiss = SwissArchival.palette
    val scope = rememberCoroutineScope()
    var newCategoryName by remember { mutableStateOf("") }
    var isCreating by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = swiss.paper,
        title = {
            Text(
                text = "Save ${if (fileCount == 1) "file" else "$fileCount files"} to category",
                color = swiss.ink,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = if (categories.isEmpty()) {
                        "Create a category for this upload, or save to Default."
                    } else {
                        "Choose an existing folder or create a new one:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = swiss.inkSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                categories.forEach { category ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isCreating) { onSelectCategory(category.id) }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIcon(
                            iconName = category.iconName,
                            tint = swiss.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = swiss.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = {
                        newCategoryName = it
                        errorMsg = null
                    },
                    label = { Text("New category name") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_new_category_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val trimmed = newCategoryName.trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = "Enter a category name"
                            return@Button
                        }
                        isCreating = true
                        scope.launch {
                            val res = onCreateCategory(trimmed)
                            isCreating = false
                            res.onSuccess { catId ->
                                onSelectCategory(catId)
                            }.onFailure { err ->
                                errorMsg = err.localizedMessage ?: "Failed to create category"
                            }
                        }
                    },
                    enabled = !isCreating && newCategoryName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = swiss.accent,
                        contentColor = swiss.onAccent
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isCreating) "Creating..." else "Create & Save Here")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSelectCategory(null) },
                enabled = !isCreating
            ) {
                Text("Auto / General", color = swiss.inkSecondary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Lightweight Move-to-Category dialog rendered after closing the bottom sheet so there is
 * zero dual-window scrim contention.
 */
@Composable
fun MoveCategoryDialog(
    title: String,
    subtitle: String,
    currentCategoryId: Long?,
    categories: List<CategoryItem>,
    onSelectCategory: (Long) -> Unit,
    onCreateCategory: (suspend (String) -> Result<Long>)? = null,
    onDismiss: () -> Unit
) {
    val swiss = SwissArchival.palette
    val scope = rememberCoroutineScope()
    var newCategoryName by remember { mutableStateOf("") }
    var isCreating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = swiss.paper,
        title = { Text(title, color = swiss.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = swiss.inkSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                categories.forEach { category ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isCreating) { onSelectCategory(category.id) }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentCategoryId == category.id,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (currentCategoryId == category.id) FontWeight.Bold else FontWeight.Normal,
                            color = swiss.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onCreateCategory != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            placeholder = { Text("New category") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val trimmed = newCategoryName.trim()
                                if (trimmed.isEmpty()) return@FilledTonalButton
                                isCreating = true
                                scope.launch {
                                    val res = onCreateCategory(trimmed)
                                    isCreating = false
                                    res.onSuccess { newId -> onSelectCategory(newId) }
                                }
                            },
                            enabled = !isCreating && newCategoryName.isNotBlank()
                        ) {
                            Text("Add")
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
