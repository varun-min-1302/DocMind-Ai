package com.example.presentation.expiry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DocumentItem
import com.example.presentation.components.DocumentThumbnailView
import com.example.presentation.components.EmptyState
import com.example.presentation.home.HomeViewModel
import com.example.ui.theme.SwissArchival
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpiringDocumentsScreen(
    homeViewModel: HomeViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDocument: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val expiringDocs by homeViewModel.expiringDocuments.collectAsState()
    var filterType by remember { mutableStateOf(0) } // 0: All, 1: Urgent (<= 30d), 2: Expired
    val swiss = SwissArchival.palette

    val now = System.currentTimeMillis()
    val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000

    val filteredList = expiringDocs.filter { doc ->
        val exp = doc.expiryDate ?: return@filter false
        when (filterType) {
            1 -> exp > now && (exp - now) <= thirtyDaysMs
            2 -> exp <= now
            else -> true
        }
    }

    val dateFormat = remember { SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()) }

    Scaffold(
        modifier = modifier.testTag("expiring_documents_screen"),
        containerColor = swiss.canvas,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(swiss.canvas)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = onNavigateBack,
                        shape = CircleShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = swiss.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = "Expiring Documents",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = swiss.ink
                            )
                        )
                        Text(
                            text = "${expiringDocs.size} TRACKED DEADLINES",
                            style = SwissArchival.monoLabel(swiss.inkMuted, fontSizeSp = 9.5f)
                        )
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = swiss.hairline)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filterOptions = listOf(
                    "All (${expiringDocs.size})",
                    "Within 30 Days",
                    "Expired"
                )
                filterOptions.forEachIndexed { index, label ->
                    val selected = filterType == index
                    Surface(
                        onClick = { filterType = index },
                        modifier = Modifier.weight(1f),
                        shape = SwissArchival.PillShape,
                        color = if (selected) swiss.ink else swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, if (selected) swiss.ink else swiss.hairline)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) swiss.canvas else swiss.inkSecondary,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (filteredList.isEmpty()) {
                EmptyState(
                    title = "No expiring documents",
                    message = "None of your stored documents are currently marked as expiring in this category.",
                    icon = Icons.Default.Event,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredList) { doc ->
                        ExpiringDocCard(
                            document = doc,
                            dateFormat = dateFormat,
                            onClick = { onNavigateToDocument(doc.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpiringDocCard(
    document: DocumentItem,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    val expiry = document.expiryDate ?: return
    val now = System.currentTimeMillis()
    val diffDays = ((expiry - now) / (1000 * 60 * 60 * 24)).toInt()

    val isCritical = diffDays <= 7
    val badgeColor = when {
        isCritical -> swiss.dangerSubtle
        diffDays <= 30 -> swiss.accentSubtle
        else -> swiss.paperSubtle
    }
    val badgeBorder = when {
        isCritical -> swiss.danger.copy(alpha = 0.4f)
        diffDays <= 30 -> swiss.accentBorder
        else -> swiss.hairline
    }
    val textColor = when {
        isCritical -> swiss.danger
        diffDays <= 30 -> swiss.accent
        else -> swiss.inkSecondary
    }

    val badgeText = when {
        diffDays < 0 -> "EXPIRED ${-diffDays}D AGO"
        diffDays == 0 -> "EXPIRES TODAY"
        diffDays == 1 -> "EXPIRES TOMORROW"
        diffDays <= 30 -> "EXPIRES IN ${diffDays}D"
        else -> "IN ${diffDays / 30} MONTHS"
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("expiring_doc_card_${document.id}"),
        shape = SwissArchival.CardShape,
        color = swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false)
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
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 3.dp
                        )
                    }
                    Column {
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
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = document.categoryName.uppercase(Locale.getDefault()),
                            style = SwissArchival.monoLabel(
                                color = swiss.inkMuted,
                                fontSizeSp = 9.5f
                            )
                        )
                    }
                }

                Surface(
                    color = badgeColor,
                    border = BorderStroke(0.75.dp, badgeBorder),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = SwissArchival.monoLabel(
                            color = textColor,
                            fontSizeSp = 9f,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "DUE ${dateFormat.format(Date(expiry)).uppercase(Locale.getDefault())}",
                    style = SwissArchival.monoLabel(swiss.inkSecondary, fontSizeSp = 9.5f)
                )

                Text(
                    text = document.formattedSize,
                    style = SwissArchival.monoLabel(swiss.inkMuted, fontSizeSp = 9.5f)
                )
            }
        }
    }
}
