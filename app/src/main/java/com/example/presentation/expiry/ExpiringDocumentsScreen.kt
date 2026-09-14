package com.example.presentation.expiry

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DocumentItem
import com.example.presentation.components.DocumentTypeIcon
import com.example.presentation.components.EmptyState
import com.example.presentation.home.HomeViewModel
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

    val now = System.currentTimeMillis()
    val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000

    val filteredList = expiringDocs.filter { doc ->
        val exp = doc.expiryDate ?: return@filter false
        when (filterType) {
            1 -> exp > now && (exp - now) <= thirtyDaysMs // Urgent
            2 -> exp <= now // Expired
            else -> true
        }
    }

    val dateFormat = remember { SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()) }

    Scaffold(
        modifier = modifier.testTag("expiring_documents_screen"),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                TopAppBar(
                    title = { Text("Expiring Documents", fontWeight = FontWeight.Bold) },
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
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val filterOptions = listOf(
                    "All (${expiringDocs.size})",
                    "Within 30 Days",
                    "Expired"
                )
                filterOptions.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = filterType == index,
                        onClick = { filterType = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = filterOptions.size),
                        icon = { SegmentedButtonDefaults.Icon(active = filterType == index) }
                    ) {
                        Text(label, maxLines = 1)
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
                    contentPadding = PaddingValues(16.dp),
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
    val expiry = document.expiryDate ?: return
    val now = System.currentTimeMillis()
    val diffDays = ((expiry - now) / (1000 * 60 * 60 * 24)).toInt()

    val badgeColor = when {
        diffDays < 0 -> MaterialTheme.colorScheme.errorContainer
        diffDays <= 7 -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
        diffDays <= 30 -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val textColor = when {
        diffDays < 0 -> MaterialTheme.colorScheme.onErrorContainer
        diffDays <= 7 -> MaterialTheme.colorScheme.onErrorContainer
        diffDays <= 30 -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val badgeText = when {
        diffDays < 0 -> "Expired ${-diffDays} days ago"
        diffDays == 0 -> "Expires today!"
        diffDays == 1 -> "Expires tomorrow"
        diffDays <= 30 -> "Expires in $diffDays days"
        else -> "Expires in ${diffDays / 30} months"
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .testTag("expiring_doc_card_${document.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        tonalElevation = 1.dp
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
                    DocumentTypeIcon(mimeType = document.mimeType, modifier = Modifier.size(38.dp))
                    Column {
                        Text(
                            text = document.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = document.categoryName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    color = badgeColor,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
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
                    text = "Expiry Date: ${dateFormat.format(Date(expiry))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = document.formattedSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}
